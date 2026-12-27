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


import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable fun MainActivity.intake(preview:Boolean=false){
 val d=day.toString();val meals=todayMeals(d);val goals=db.a("goals")
 val n=if(preview)1420.0 else sum(d)
 val goal=if(preview)2100.0 else dayBudget()
 val gap=goal-n
 val tone=if(goal>0&&gap<0)apricot else lime
 val per=if(goal>0)n/goal else 0.0
 Column(Modifier.fillMaxWidth().round(26).background(palette.brush).padding(horizontal=18.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Text(if(goal<=0)"已确认摄入 · 千卡" else if(gap<0)"超出目标 · 千卡" else "剩余热量 · 千卡",color=tone,fontSize=15.sp,fontWeight=regular)
    Text((if(goal>0)abs(gap)else n).pretty(),color=Color.White,fontSize=if(preview)34.sp else 42.sp,lineHeight=if(preview)40.sp else 48.sp,fontWeight=semi,maxLines=1)
    when{
     preview->Text("配色预览 · 示例数据",color=Color.White.copy(.9f),fontSize=13.sp)
     goal>0->Text("已摄入 ${n.pretty()}  ·  目标 ${goal.pretty()} 千卡",color=Color.White.copy(.93f),fontSize=13.sp,fontWeight=regular)
     else->action("设置每日目标","arrow",lime){openForm("热量与减重目标","")}
    }
   }
   Box(Modifier.size(if(preview)76.dp else 82.dp),contentAlignment=Alignment.Center){
    Canvas(Modifier.fillMaxSize().padding(5.dp)){
     val pen=Stroke(8.dp.toPx(),cap=StrokeCap.Round)
     drawCircle(Color.White.copy(.16f),style=pen)
     if(per>0)drawArc(tone,-90f,min(1f,per.toFloat())*360,false,style=pen)
    }
    Column(horizontalAlignment=Alignment.CenterHorizontally){symbol("meal",Color.White,21);if(!preview)Text("${meals.size} 餐",fontSize=12.sp,fontWeight=semi,color=Color.White)}
   }
  }
  if(!preview){
   val fs=meals.flatMap{it.a("food").foods()}
   fun totalBound(k:String)=fs.sumOf{f->val m=f.optJSONObject(9);val q=if(m!=null&&m.optDouble("orig")==f.qty())m.optDouble(k,f.qty())else f.qty();f.num(2)*q/f.base()}
   val l=totalBound("lo").roundToInt();val h=totalBound("hi").roundToInt()
   if(l<h)Text("按份量估算约 $l–$h 千卡",color=Color.White,fontSize=12.sp)
   Row(Modifier.fillMaxWidth().heightIn(min=26.dp).clickable{detail=!detail},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Box(Modifier.height(1.dp).weight(1f).background(Color.White.copy(.22f)))
    Text(if(detail)"收起详情" else "营养详情",fontSize=12.sp,color=Color.White)
    symbol(if(detail)"up" else "down",Color.White,14)
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
   for(i in 1..3){
    val c=listOf(lime,apricot,palette.colors[3])[i-1]
    val amount=sum(d,i);val t=goals.num(i)
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
      if(!preview)Box(Modifier.size(6.dp).background(c,CircleShape))
      Text(metrics[i],fontSize=if(preview)13.sp else 15.sp,color=Color.White,fontWeight=regular)
     }
     if(!preview)Text("${amount.f()} 克",color=Color.White,fontWeight=semi,fontSize=17.sp)
     Box(Modifier.padding(vertical=2.dp)){bar(if(preview)listOf(.75,.6,.5)[i-1] else if(t>0)amount/t else 0.0,c,if(preview)5 else 6)}
     if(detail&&!preview){
      Text(if(t>0)"目标 ${t.f()} 克" else "未设目标",fontSize=12.sp,color=Color.White.copy(.85f))
      if(t>0)Text((if(t>=amount)"还差 " else "超出 ")+abs(t-amount).f()+" 克",fontSize=12.sp,color=c,fontWeight=regular)
     }
    }
   }
  }
  if(detail&&!preview)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text(if(db.optBoolean("autoMacro"))"碳水和脂肪为估算目标" else "每日营养目标",fontSize=12.sp,color=Color.White)
   action("调整目标","sliders",lime){openForm("热量与减重目标","")}
  }
 }
}
@Composable fun MainActivity.home(){
 val d=day.toString()
 Row(Modifier.fillMaxWidth().heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically){
  Row(Modifier.weight(1f).clickable{chooseDate()},horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
   symbol("calendar",ink,16);Text(day.cn()+" 星期"+"一二三四五六日"[day.dayOfWeek.value-1],fontSize=15.sp,fontWeight=regular);symbol("down",ink,13)
  }
  for(step in listOf(-1L,1L))Box(Modifier.size(40.dp).round().clickable{day=day.plusDays(step)},contentAlignment=Alignment.Center){symbol(if(step<0)"prev" else "next",green,20,if(step<0)"前一天" else "后一天")}
 }
 intake()
 if(prefs().getBoolean("dynamic",false)&&day==LocalDate.now()){val diff=dayBudget()-db.a("goals").num(0);hint(if(diff==0.0)"动态预算 · 暂用基础目标" else "动态调整  +"+diff.f()+" 千卡")}
 Column(Modifier.panel(21).padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
   listOf("拍照记餐","AI 文字","常用食物","手动记录").forEachIndexed{i,t->
    val c=listOf(green,palette.colors[if(night)9 else 6],Color(0xffff9024),Color(0xff078af2))[i]
    Column(Modifier.weight(1f).round(14).clickable{
     edit();quickAI=i<=1
     when(i){0->camera();2->openFood();3->portion(A().put("").put("克"))}
    }.padding(top=2.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
     Box(Modifier.size(39.dp).background(c.copy(.12f),CircleShape),contentAlignment=Alignment.Center){symbol(listOf("camera","text","star","write")[i],c,23)}
     Text(t,fontSize=13.sp,fontWeight=regular)
    }
   }
  }
  divider()
  Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),horizontalArrangement=Arrangement.SpaceBetween){
   action("复用餐食","copy"){group="全部";show("复用餐食")}
   action("扫描标签","scan"){edit();form=J();show("识别标签");camera()}
  }
 }
 Text("餐食记录",fontSize=21.sp,fontWeight=FontWeight.Bold)
 val list=db.a("meals").all().filter{it.s("d")==d}.sortedByDescending{it.s("time")}
 if(list.isEmpty())surface(14,5,r=16){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){symbol("meal",green,26);Column{Text("这一天还没有餐食",fontWeight=semi);hint("拍照、选常用食物，或手动记录。")}}}
 list.forEach{m->
  val k=m.optInt("type")
  Row(Modifier.fillMaxWidth().panel(16).clickable{edit(m)}.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
   Box(Modifier.size(34.dp).background(soft,CircleShape),contentAlignment=Alignment.Center){symbol(listOf("dawn","sun","moon","meal")[k],ink,19)}
   Column(Modifier.weight(1f)){
    Text(names[k]+" · "+m.s("time"),fontWeight=semi,fontSize=15.sp)
    Text(m.a("food").foods().joinToString("、"){it.getString(0)}.ifEmpty{"待核对"},color=muted,fontSize=13.sp,lineHeight=17.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
   }
   Text(if(m.optBoolean("draft"))"草稿" else m.a("food").total().pretty()+" 千卡",fontSize=13.sp,fontWeight=regular)
   Box(Modifier.width(27.dp).height(40.dp).clickable{
    android.app.AlertDialog.Builder(this@home).setItems(arrayOf("编辑","复制并编辑","删除")){_,i->when(i){
     0->edit(m);1->edit(m,true);2->confirm("删除这餐及其照片？"){draft=m.copy();finishMeal(false,true,true)}
    }}.show()
   },contentAlignment=Alignment.Center){symbol("dots",green,21,"更多操作")}
  }
 }
 if(todayMeals(d).isNotEmpty())Row(Modifier.fillMaxWidth().panel(17).padding(14.dp),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f)){Text("这一天已记完整",fontSize=15.sp,fontWeight=semi);hint("只用完整日计算周报均值。修改已确认餐食后需重新标记。")}
  Switch(db.o("days").optBoolean(d),{db.o("days").put(d,it);save()})
 }
 title("饮食建议")
 surface(0,0){
  if(!db.o("days").optBoolean(d)){item("下一餐吃什么","meal"){form=J().put("pref",db.o("profile").s("pref"));show("下一餐")};divider(54)}
  item("AI 饮食建议","spark"){ai("按已记录饮食与目标给出简短建议，说明记录可能不完整。"+summary(d)+healthSummary())}
 }
}
fun MainActivity.openFood(){basket.clear();group="全部";search="";show("食物库")}

@Composable fun MainActivity.mealFooter(){
 val food=draft.a("food")
 divider()
 Row(Modifier.fillMaxWidth().background(panel).padding(horizontal=16.dp,vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f)){
   Text("合计 ${food.total().pretty()} 千卡",fontWeight=semi,fontSize=17.sp)
   Text("蛋白质 "+food.total(1).f()+" g",color=muted,fontSize=13.sp,lineHeight=18.sp)
   Text("碳水 "+food.total(2).f()+" g   脂肪 "+food.total(3).f()+" g",color=muted,fontSize=13.sp,lineHeight=18.sp)
  }
  Button(onClick={if(food.length()==0)toast("请先添加食物")else safe{finishMeal(true)}},colors=ButtonDefaults.buttonColors(containerColor=palette.colors[5]),modifier=Modifier.heightIn(min=48.dp)){Text("确认记餐",color=Color.White,fontSize=16.sp,fontWeight=semi)}
 }
}
@Composable fun MainActivity.editor(){
 val food=draft.a("food")
 val date=LocalDate.parse(draft.s("d"));val time=LocalTime.parse(draft.s("time"))
 surface(18,14){
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
   Text("用餐时间",Modifier.weight(1f),fontSize=16.sp)
   Text(date.cn(),Modifier.round().background(soft).clickable{
    android.app.DatePickerDialog(this@editor,{_,y,m,d->draft.put("d",LocalDate.of(y,m+1,d).toString());stamp++},date.year,date.monthValue-1,date.dayOfMonth).show()
   }.padding(10.dp,6.dp),fontSize=16.sp)
   Text(draft.s("time"),Modifier.round().background(soft).clickable{
    android.app.TimePickerDialog(this@editor,{_,h,m->draft.put("time","%02d:%02d".format(Locale.US,h,m));stamp++},time.hour,time.minute,true).show()
   }.padding(10.dp,6.dp),fontSize=16.sp)
  }
  divider();segment(names,draft.optInt("type")){draft.put("type",it);stamp++}
 }
 if(quickAI||draft.has("photo"))photoBox()
 section("餐中食物")
 surface(0,0){
  food.foods().forEachIndexed{i,f->
   var dx by remember{mutableFloatStateOf(0f)}
   Row(Modifier.fillMaxWidth().offset{xOffset(dx)}.pointerInput(i){detectHorizontalDragGestures(onDragEnd={if(dx< -70.dp.toPx()){food.remove(i);stamp++};dx=0f},onDragCancel={dx=0f}){_,x->dx=(dx+x).coerceAtMost(0f)}}.clickable{portion(f,i)}.padding(19.dp,13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Column(Modifier.weight(1f)){Text(f.getString(0),fontSize=17.sp);hint("${f.qty().f()} ${f[1]} · "+if(f[6]=="日常"&&menu.foods().take(10).any{it[0]==f[0]})"USDA 食材库" else f[6].toString())}
    Text((f.num(2)*f.qty()/f.base()).pretty()+" 千卡",fontSize=14.sp,color=accent)
    symbol("next",muted.copy(.45f),13)
   }
   divider(20)
  }
  item("从常用食物添加","meal",accent,arrow=false){openFood()};divider(20)
  item("扫描包装营养标签","scan",accent,arrow=false){form=J();show("识别标签")};divider(20)
  item("手动添加食物","write",accent,arrow=false){portion(A().put("").put("克"))}
 }
 Text("点击食物可调整份量，左滑可删除。标签照片仅在本机识别。",Modifier.padding(horizontal=18.dp),fontSize=12.sp,color=muted)
 if(!quickAI&&!draft.has("photo"))photoBox()
 surface{
  field(draft,"note","备注 · 不发送")
  val keep=draft.optBoolean("remember",true)
  Row(verticalAlignment=Alignment.CenterVertically){Text("确认后在本机记住份量修正",Modifier.weight(1f));Switch(keep,{draft.put("remember",it);stamp++})}
  action("保存草稿","copy"){safe{finishMeal(false)}}
  if(db.a("meals").all().any{it.s("id")==draft.s("id")})action("删除餐食",color=Color(0xffed5540)){confirm("删除这餐？"){finishMeal(false,true,true)}}
 }
}
fun xOffset(x:Float)=IntOffset(x.roundToInt(),0)
@Composable fun MainActivity.photoBox(){
 val pic=draft.s("photo")
 var expanded by remember(draft,pic){ mutableStateOf(quickAI||pic.isEmpty()||draft.a("food").length()==0) }
 surface(14,9){
  val bmp=remember(pic){if(pic.isEmpty())null else runCatching{val bytes=Base64.decode(pic.substringAfter(','),0);BitmapFactory.decodeByteArray(bytes,0,bytes.size).asImageBitmap()}.getOrNull()}
  if(pic.isNotEmpty()){
   Row(Modifier.fillMaxWidth().clickable{expanded=!expanded},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    if(!expanded&&bmp!=null)Image(bmp,"已保存餐照",Modifier.size(56.dp).round(12),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
    Column(Modifier.weight(1f)){Text("餐照与 AI 识别",fontSize=16.sp,fontWeight=semi);if(!expanded)hint("查看原图或修正识别结果")}
    symbol(if(expanded)"up" else "down",green,18)
   }
  }
  if(expanded){
  strip{btn("拍照",true){camera()};btn("相册"){pick.launch("image/*")};btn("营养标签"){form=J();show("识别标签")}}
  if(pic.isNotEmpty()){
   if(bmp!=null)Image(bmp,"餐照",Modifier.fillMaxWidth().height(156.dp).round(14))
   btn("移除餐照"){draft.remove("photo");stamp++;toast("保存这餐后生效")}
  }
  field(draft,"instruction","描述或纠正这餐，如米饭只吃一半")
  btn("识别并核对",true){if(pic.isBlank()&&draft.s("instruction").isBlank())toast("请先拍照或输入描述") else safe{recognize()}}
  }
 }
}
