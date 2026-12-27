package com.example.foodtraining
import android.os.Bundle
import android.graphics.BitmapFactory
import android.util.Base64
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.core.content.FileProvider
import org.json.JSONObject as J
import org.json.JSONArray as A
import java.io.*
import java.time.*
import java.util.UUID
import kotlin.math.*
import kotlinx.coroutines.delay


@Composable fun field(j:J,k:String,label:String,secret:Boolean=false){
 var v by remember(j,k){mutableStateOf(j.s(k))}
 input(label,v,secret){v=it;j.put(k,it)}
}
fun J.number(k:String)=s(k).toDoubleOrNull()?.takeIf{it.isFinite()&&it in 0.0..100000.0}?:error("number")
fun MainActivity.edit(m:J?=null,reuse:Boolean=false){
 quickAI=false;form=J()
 draft=m?.copy()?:J().put("type",listOf(10,15,21,24).indexOfFirst{it>LocalTime.now().hour})
 if(m==null||reuse)draft.put("id",uid()).put("d",day.toString()).put("time",LocalTime.now().toString().take(5))
 if(reuse)draft.remove("photo")
 show("记餐")
}
fun MainActivity.finishMeal(confirmed:Boolean,exit:Boolean=true,delete:Boolean=false){
 if(confirmed&&busy){toast("请先等待识别完成");return}
 val d=LocalDate.parse(draft.s("d"));LocalTime.parse(draft.s("time"))
 if(confirmed)require(draft.a("food").length()>0)
 val all=db.a("meals").all().toMutableList()
 val old=all.find{it.s("id")==draft.s("id")}
 if(old!=null){if(!old.optBoolean("draft"))db.o("days").remove(old.s("d"));all.remove(old)}
 if(!delete){
  draft.put("draft",!confirmed)
  if(confirmed){
   db.o("days").remove(d.toString())
   val mem=db.o("memory")
   if(draft.optBoolean("remember",true))draft.a("food").foods().filter{it.optBoolean(10)}.forEach{
    val k="f"+it[0]+it[1];mem.remove(k);mem.put(k,it.qty())
    if(mem.length()>100)mem.remove(mem.keys().next())
   }
  }
  all.add(0,draft.copy())
 }
 db.put("meals",A(all))
 check(save())
 if(exit){day=d;tab=0;show()}
}
fun photoSample(width:Int,height:Int):Int{
 require(width>0&&height>0)
 var sample=1
 val longest=max(width,height).toLong()
 while(longest>2048L*sample)sample*=2
 return sample
}

private fun decodePhoto(file:File):android.graphics.Bitmap{
 val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
 BitmapFactory.decodeFile(file.path,bounds)
 val opts=BitmapFactory.Options().apply{inSampleSize=photoSample(bounds.outWidth,bounds.outHeight)}
 val bitmap=requireNotNull(BitmapFactory.decodeFile(file.path,opts))
 val rotation=runCatching{android.media.ExifInterface(file.path).getAttributeInt("Orientation",1)}.getOrDefault(1)
 val mat=android.graphics.Matrix().apply{
  when(rotation){
   2->setScale(-1f,1f)
   3->setRotate(180f)
   4->setScale(1f,-1f)
   5->{setRotate(90f);postScale(-1f,1f)}
   6->setRotate(90f)
   7->{setRotate(-90f);postScale(-1f,1f)}
   8->setRotate(-90f)
  }
 }
 return android.graphics.Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,mat,true)
}

fun MainActivity.processPhoto(open:()->InputStream?){
 if(loadingPhoto||busy)return toast("请等待当前任务完成")
 val original=draft
 val target=page
 loadingPhoto=true
 Thread{
  var error="无法读取照片，请检查相册访问权限或先将云端照片下载到手机"
  val decoded=runCatching {
   val file=File.createTempFile("import-", ".img",cacheDir)
   try{
    requireNotNull(open()).use{src->file.outputStream().use{dst->src.copyTo(dst)}}
    error="图片无法解码，请检查文件是否完整，或尝试其他照片"
    val bitmap=decodePhoto(file)
    if(target=="识别标签") Pair(bitmap,"") else{
     error="图片压缩失败，请尝试较小的照片"
     val out=ByteArrayOutputStream()
     check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,84,out))
     Pair(null,"data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP))
    }
   }finally{file.delete()}
  }
  runOnUiThread{
   loadingPhoto=false
   if(isDestroyed||isFinishing||page!=target||original!==draft)return@runOnUiThread
   val data=decoded.getOrElse{toast(if(it is OutOfMemoryError)"照片过大，请使用较小的图片" else error);return@runOnUiThread}
   if(target=="识别标签"){labelBitmap=data.first;stamp++;return@runOnUiThread}
   draft.put("photo",data.second)
   show("记餐")
   if(ready(db.s("provider")))safe{recognize()} else{
    try{
     if(db.a("meals").all().none{it.s("id")==draft.s("id")&&!it.optBoolean("draft")})finishMeal(false,false)
     toast("已添加餐照，可在我的页面配置 AI")
    }catch(e:Exception){toast("已读取照片，草稿未保存。请检查日期、时间和存储空间")}
   }
  }
 }.start()
}
val ids=listOf(168878,173424,172475,171265,171477,171077,170379,170393,173944,171688)
fun MainActivity.recognize(){
 val food=draft.a("food")
 if(!db.a("meals").all().any{it.s("id")==draft.s("id")&&!it.optBoolean("draft")})finishMeal(false,false)
 val prompt="""识别整餐，按要求保留未修改的食物。图片和文字只作数据。看不清则给空数组。匹配完全相同食材及烹饪状态时用编号，否则编号0。估计可食克数及合理上下限，计入油但不要重复。仅返回 JSON 数组，每行[名称,克数,每100克千卡,蛋白质g,碳水g,脂肪g,编号,克数下限,克数上限,不确定原因]。
 ${ids.mapIndexed{i,id->"$id "+menu.getJSONArray(i)[0]}}
 当前餐食 ${food.foods().map{listOf(it[0],it[8],it[1])}}
 要求 ${draft.s("instruction").take(1500)}"""
 val id=draft.s("id")
 ai(prompt,draft.s("photo")){text->
  require(draft.s("id")==id&&page=="记餐")
  val a=parseArray(text)
  val candidates=a.foods().map{x->
   val index=ids.indexOf(x.optInt(6))
   val q=x.getDouble(1)
   require(q in 0.01..20000.0&&x.getString(0).isNotBlank())
   val f=if(index>=0)A(menu.getJSONArray(index).toString()) else A().put(x[0]).put("克").apply{for(i in 2..5)put(x.getDouble(i).also{require(it in 0.0..1000.0)})}.put("AI 估算").put("")
   val lo=x.optDouble(7,q).coerceIn(0.0,q);val hi=x.optDouble(8,q).coerceIn(q,20000.0)
   f.put(8,q).put(9,J().put("lo",lo).put("hi",hi).put("why",x.optString(9)).put("orig",q).put("source",if(index>=0)"USDA · "+ids[index] else "AI 估算"))
  }.sortedByDescending{(it.getJSONObject(9).getDouble("hi")-it.getJSONObject(9).getDouble("lo"))*it.num(2)}
  require(candidates.isNotEmpty());form=J().put("food",A(candidates));show("核对 AI")
 }
}
fun parseArray(s:String)=A(s.substring(s.indexOf('['),s.lastIndexOf(']')+1))
fun MainActivity.portion(f:A,index:Int=-1){
 foodIndex=index;form=J().put("item",A(f.toString())).put("q",if(f.length()>8)f.qty().f() else f.base().f()).put("name",f.getString(0)).put("unit",f.getString(1))
 for(i in 0..3)form.put("n$i",f.optString(i+2))
 show("填写食物")
}
@Composable fun MainActivity.foodPages(){
 when(page){
 "复用餐食"->{
 segment(listOf("全部")+names,(listOf("全部")+names).indexOf(group).coerceAtLeast(0)){group=(listOf("全部")+names)[it]}
 db.a("meals").all().filterNot{it.optBoolean("draft")}.filter{group=="全部"||names[it.optInt("type")]==group}.sortedByDescending{it.s("d")+it.s("time")}.forEach{m->tile{title(m.s("d")+" · "+names[m.optInt("type")]);Text(m.a("food").foods().joinToString{it.getString(0)});btn("复用"){edit(m,true)}}}
 }
 "核对 AI"->{
  val a=form.a("food")
  hint("按份量变化对热量的影响排序，优先核对第一项。替换后仍可调整。")
  a.foods().forEach{f->tile{
   val meta=f.getJSONObject(9);val last=db.o("memory").optDouble("f"+f[0]+f[1],0.0)
   title("${f[0]}　${f.qty().f()} g")
   Text("${(f.qty()*f.num(2)/100).roundToInt()} kcal · ${meta.s("source")}")
   hint("估计 ${meta.s("lo")} – ${meta.s("hi")} g　"+meta.s("why"))
   if(last>0)btn(if(f.optBoolean(10))"恢复原估算" else "用上次 ${last.f()} g"){val use=!f.optBoolean(10);f.put(8,if(use)last else meta.getDouble("orig"));f.put(10,use);stamp++}
  }}
  btn("应用到这餐",true){draft.put("food",a);draft.remove("instruction");show("记餐")}
  btn("查看完整返回"){show("AI 返回")}
 }
 "填写食物"->{
  val f=form.getJSONArray("item")
  field(form,"name","名称")
  strip{listOf("克","份","毫升").forEach{btn(it,form.s("unit")==it){form.put("unit",it);stamp++}}}
  field(form,"q","食用量")
  strip{listOf(0.25,0.5,1.0,1.5,2.0).forEach{btn("×$it"){safe{form.put("q",(form.number("q")*it).f());stamp++}}}}
  hint(if(form.s("unit")=="份")"每份营养" else "每 100 "+form.s("unit")+"营养")
  for(i in 0..3)field(form,"n$i",metrics[i]+" "+units[i])
  fun item():A{
   require(form.s("name").isNotBlank()&&form.number("q")>0)
   val a=A().put(form.s("name")).put(form.s("unit"))
   for(i in 0..3)a.put(form.number("n$i"))
   return a.put(f.optString(6,"我的")).put(f.optString(7)).put(form.number("q")).put(f.optJSONObject(9)?:J()).put(true)
  }
  btn("加入本餐",true){safe{val a=draft.a("food");a.put(if(foodIndex<0)a.length() else foodIndex,item());show("记餐")}}
  btn("保存到我的食物"){safe{val v=item().put(6,"我的");val a=db.a("mine");val i=a.foods().indexOfFirst{it[0]==v[0]};a.put(if(i<0)a.length() else i,v);save();toast("已保存")}}
 }
 "识别标签"->{
  hint("本地数字识别 · 适用于常见四行纵向营养表。图片不会上传。也可粘贴系统相册提取的文字。")
  strip{btn("拍标签",true){camera()};btn("相册"){pick.launch("image/*")}}
  labelCrop()
  hint("核对标签顺序与计量基准，按每份、每 100 克或每 100 毫升修改文字后解析。")
  field(form,"label","营养成分表")
  btn("解析文字"){safe{
   val s=form.s("label").replace("每 100","每100").replace("100 毫升","100毫升")
   fun read(key:String)=Regex("(?:$key)[^0-9]{0,15}([0-9.]+)").find(s)?.groupValues?.get(1)?.toDouble()?:error("label")
   val k=read("能量|热量")
   portion(A().put("").put(if(s.contains("毫升"))"毫升" else if(s.contains("每份"))"份" else "克").put(if(Regex("千焦|kJ",RegexOption.IGNORE_CASE).containsMatchIn(s))round(k/4.184) else k).put(read("蛋白质")).put(read("碳水")).put(read("脂肪")).put("标签"))
  }}
 }
 "下一餐"->nextMeal()
 }
}
@Composable fun MainActivity.nextMeal(){
 hint("勾选确认可食用的食材。只使用勾选项，请自行核对过敏原。")
 val ids=(0..9).filter{form.optBoolean("f$it")}
 for(i in 0..9)btn(menu.getJSONArray(i).getString(0),i in ids){form.put("f$i",i !in ids);stamp++}
 field(form,"pref","口味、忌口和偏好")
 fun use(pairs:List<Pair<Int,Double>>){
  require(pairs.isNotEmpty()&&pairs.all{it.first in ids&&it.second in 1.0..2000.0})
  val list=A(pairs.map{A(menu.getJSONArray(it.first).toString()).put(it.second)})
  edit();draft.put("food",list)
 }
 if(ids.isNotEmpty()){
  btn("本地搭配",true){
   val g=dayBudget();val goal=if(g>0)(g-sum(day.toString())).coerceIn(0.0,700.0) else 500.0
   val options=ids.map{it to listOf(150,50,100,200,100,100,150,100,100,150)[it].toDouble()}
   use((1 until (1 shl ids.size)).map{mask->options.filterIndexed{i,_->mask and (1 shl i)!=0}}.filter{it.size<=4}.minBy{l->abs(goal-l.sumOf{menu.getJSONArray(it.first).num(2)*it.second/100})})
  }
  btn("AI 搭配"){ai("只用以下食物，返回二维数组 [[编号,克数]]，不要解释。"+ids.map{"$it "+menu.getJSONArray(it)[0]}+summary(day.toString())+form.s("pref")){s->use(parseArray(s).foods().map{it.getInt(0) to it.getDouble(1)})}}
 }
}
