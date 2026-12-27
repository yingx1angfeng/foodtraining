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


fun J.s(k:String)=optString(k,"")
fun J.a(k:String)=optJSONArray(k)?:A().also{put(k,it)}
fun J.o(k:String)=optJSONObject(k)?:J().also{put(k,it)}
fun A.all()=(0 until length()).map{getJSONObject(it)}
fun A.foods()=(0 until length()).map{getJSONArray(it)}
fun A.strings()=(0 until length()).map{getString(it)}
fun J.copy()=J(toString())
fun uid()=UUID.randomUUID().toString()
fun Double.f()=if(this%1.0==0.0)toLong().toString() else (round(this*10)/10).toString()
fun A.num(i:Int)=optDouble(i,0.0)
fun A.qty()=num(8)
fun A.base() = portionBase(getString(1))
internal fun A.nutrient(index: Int) = portionNutrient(num(index), qty(), getString(1))
fun A.total(i: Int = 0) = foods().sumOf { it.nutrient(i + 2) }
val names=listOf("早餐","午餐","晚餐","加餐")
val metrics=listOf("热量","蛋白质","碳水","脂肪","体重","BMI","体脂率","腰围","身高","去脂体重","活动能量","步数")
val units=listOf("千卡","g","g","g","kg","","%","cm","cm","kg","千卡","步")
@Composable fun tile(dark:Boolean=false,body:@Composable ColumnScope.()->Unit)=surface(dark=dark,body=body)
@Composable fun title(s:String){Text(s,fontSize=19.sp,fontWeight=FontWeight.Bold)}
@Composable fun hint(s:String){Text(s,color=muted,fontSize=13.sp,lineHeight=19.sp)}
@Composable fun strip(body:@Composable RowScope.()->Unit){Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically,content=body)}
@Composable fun btn(s:String,on:Boolean=false,f:()->Unit){Button(onClick=f,shape=RoundedCornerShape(40.dp),contentPadding=PaddingValues(horizontal=14.dp,vertical=9.dp),colors=ButtonDefaults.buttonColors(containerColor=if(on)palette.colors[5] else green.copy(.1f),contentColor=if(on)Color.White else green)){Text(s)}}
@Composable fun input(label:String,v:String,secret:Boolean=false,f:(String)->Unit){OutlinedTextField(value=v,onValueChange=f,label={Text(label)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None)}
class MainActivity:Services(){
 lateinit var db:J
 lateinit var menu:A
 lateinit var moves:J
 var day by mutableStateOf(LocalDate.now())
 var tab by mutableIntStateOf(0)
 var page by mutableStateOf("")
 var stamp by mutableIntStateOf(0)
 var draft=J()
 var form=J()
 var search by mutableStateOf("")
 var group by mutableStateOf("全部")
 var response by mutableStateOf("")
 var raw by mutableStateOf("")
 var loadingPhoto by mutableStateOf(false)
 var busy by mutableStateOf(false)
 var result:((String)->Unit)?=null
 var period by mutableIntStateOf(7)
 var metric by mutableIntStateOf(0)
 var planIndex=-1
 var moveIndex=0
 var setIndex=-1
 var foodIndex=-1
 val health=J()
 var requested=4
 val requestHealth=registerForActivityResult(RequestPermission()){ok->if(ok&&android.os.Build.VERSION.SDK_INT>=34)safe{SystemHealth.read(this,requested)}else toast("未授权，可手动记录")}
 var labelBitmap:android.graphics.Bitmap?=null
 var rawOrigin=""
 var output=""
 var incoming=J()
 val file by lazy{android.util.AtomicFile(File(filesDir,"journal-v2.json"))}
 val tmp by lazy{File(File(cacheDir,"camera").apply{mkdirs()},"meal.jpg")}
 val take=registerForActivityResult(TakePicture()){ok->if(ok)processPhoto{tmp.inputStream()}}
 val pick=registerForActivityResult(GetContent()){uri->if(uri!=null)processPhoto{contentResolver.openInputStream(uri)}}
 val export=registerForActivityResult(CreateDocument("*/*")){uri->if(uri!=null&&output.isNotEmpty())safe{requireNotNull(contentResolver.openOutputStream(uri,"wt")).use{it.write(output.toByteArray())};output="";toast("导出成功")}}
 val restore=registerForActivityResult(OpenDocument()){uri->if(uri!=null)safe{val text=requireNotNull(contentResolver.openInputStream(uri)).bufferedReader().use{r->val buf=CharArray(8192);buildString{while(true){val n=r.read(buf);if(n<0)break;require(length+n<=100*1024*1024);append(buf,0,n)}}};incoming=checkImport(J(text));show("恢复预览")}}
 fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
 fun safe(f:()->Unit){try{f()}catch(e:Exception){toast("操作未完成，请检查输入、权限或文件格式")}}
 fun save():Boolean{
  val ok=runCatching{
   val data=db.toString().toByteArray()
   val out=file.startWrite()
   try{out.write(data);file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}
  }.isSuccess
  if(!ok){toast("写入失败，请检查存储空间");runCatching{db=J(String(file.readFully()))}}
  stamp++;return ok
 }
 fun show(p:String=""){if(p!="识别标签")labelBitmap=null;if(p=="AI 返回"&&page!=p)rawOrigin=page;page=p;stamp++}
 fun todayMeals(d:String)=db.a("meals").all().filter{it.s("d")==d&&!it.optBoolean("draft")}
 fun sum(d:String,i:Int=0)=todayMeals(d).sumOf{it.a("food").total(i)}
 fun camera(){safe{take.launch(FileProvider.getUriForFile(this,packageName+".files",tmp))}}
 fun confirm(text:String,f:()->Unit){android.app.AlertDialog.Builder(this).setMessage(text).setNegativeButton("取消",null).setPositiveButton("确定"){_,_->safe(f)}.show()}
 override fun answer(text:String,body:String){
  busy=false;response=text;raw=body
  val action=result;result=null
  if(body.isEmpty())toast(text) else try{action?.invoke(text)}catch(e:Exception){show("AI 返回");toast("格式不匹配，已保留原文")}
 }
 fun ai(prompt:String,image:String="",action:(String)->Unit={show("AI 返回")}){
  val p=db.s("provider")
  if(busy)return toast("请求进行中")
  if(!ready(p))return toast("请先在「我的」配置 $p 密钥")
  confirm("发送到 $p，可能计费。"+(if(image.isNotEmpty())"包含所选图片。" else "")+"\n"+prompt.takeLast(450)){
   busy=true;result=action;response="";raw="";ask(p,db.o("models").s(p),prompt,image)
  }
 }
 override fun onSaveInstanceState(out:Bundle){
  super.onSaveInstanceState(out)
  if(page=="记餐"||page=="识别标签"){
   val session=uid()
   val data=File(cacheDir,"edit-"+session)
   runCatching{data.writeText(draft.toString());out.putString("edit",session);out.putString("screen",page)}
  }
 }
 override fun onCreate(state:Bundle?){
  super.onCreate(state)
  state?.getString("edit")?.let{id->runCatching{
   val data=File(cacheDir,"edit-"+UUID.fromString(id))
   draft=J(data.readText());page=state.getString("screen")?:"记餐";data.delete()
  }}
  menu=A(assets.open("menu.json").bufferedReader().readText())
  moves=J(assets.open("moves.json").bufferedReader().readText())
  fun start(data:String){
   try{
    db=J(data);require(db.s("v")=="ft1")
    if(!file.baseFile.exists()&&!save())return
    scheme=prefs().getInt("theme",0).coerceIn(0,5)
    setContent{night=isSystemInDarkTheme();MaterialTheme(colorScheme=if(night)darkColorScheme(primary=green,background=paper,onSurface=ink) else lightColorScheme(primary=green,background=paper,onSurface=ink)){Root()}}
   }catch(e:Exception){toast("无法加载记录，已保留原文件")}
  }
  if(file.baseFile.exists()||File(file.baseFile.path+".bak").exists()){safe{start(String(file.readFully()))};return}
  val old=WebView(this)
  setContentView(old)
  old.settings.javaScriptEnabled=true;old.settings.domStorageEnabled=true
  old.webViewClient=object:WebViewClient(){
   override fun onPageFinished(v:WebView,url:String){
    v.evaluateJavascript("localStorage.getItem('journal')"){value->
     if(value=="null")start("""{"v":"ft1","goals":[0,0,0,0],"provider":"智谱","models":{"智谱":"glm-4.6v","OpenAI":"gpt-4.1-mini"}}""")
     else safe{start(A("[$value]").getString(0))}
     (v.parent as? android.view.ViewGroup)?.removeView(v);v.destroy()
    }
   }
  }
  old.loadUrl("file:///android_asset/index.html")
 }
 val basket=mutableStateMapOf<String,Int>()
 var detail by mutableStateOf(false)
 var trendsTab by mutableIntStateOf(0)
 var session by mutableStateOf(false)
 var origin=""
 var settingsParent=""
 var editingAI=false
 var savedForm=""
 var replacement=-1
 var quickAI=false
 val library by lazy{A(assets.open("library.json").bufferedReader().readText()).foods()}
 override fun onResume(){super.onResume();if(::db.isInitialized)stamp++}
 fun chooseDate(){android.app.DatePickerDialog(this,{_,y,m,d->day=LocalDate.of(y,m+1,d)},day.year,day.monthValue-1,day.dayOfMonth).show()}
 fun leave(){
  if(loadingPhoto||busy){toast("请等待当前任务完成");return}
  when(page){
   ""->if(tab==1&&session)session=false else if(tab!=0)tab=0
   "记餐"->confirm("离开编辑？未保存的修改将丢失。"){show()}
   "AI 返回"->show(rawOrigin)
   "已选食物"->show("食物库")
   "食物库","核对 AI","识别标签","填写食物"->show("记餐")
   "健康数据","目标估算"->show(settingsParent)
   "份量记忆","主题配色","数据管理"->show("设置")
   "恢复预览"->show("数据管理")
   "个人资料","热量与减重目标","营养素目标","饮食偏好与忌口","热量预算","AI 服务"->{
    if(form.toString()!=savedForm)android.app.AlertDialog.Builder(this).setMessage("有未保存的修改").setNegativeButton("继续编辑",null).setPositiveButton("放弃修改"){_,_->show(origin)}.show() else show(origin)
   }
   else->show()
  }
 }
 @Composable fun Root()=JournalShell()
}
