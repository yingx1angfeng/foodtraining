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
data class Swatch(val name:String,val colors:List<Color>){
 val brush get()=Brush.linearGradient(colors.take(2))
}
// Keep the order stable for theme indices stored by earlier Android builds.
private fun journalSwatch(
 name: String, header: Long, headerEnd: Long, primary: Long, warm: Long,
 background: Long, darkPrimary: Long, darkBackground: Long,
) = Swatch(name, listOf(
 Color(header), Color(headerEnd), Color(0xffE6F6D6), Color(0xffFFE0AC),
 Color(primary), Color(primary), Color(warm), Color(background),
 Color(darkPrimary), Color(0xffFFD69B), Color(darkBackground),
))

val swatches = listOf(
 journalSwatch("青瓷", 0xff163B42, 0xff23565A, 0xff146064, 0xff934722, 0xffF0F5F2, 0xff85D6CE, 0xff101918),
 journalSwatch("靛青", 0xff252E57, 0xff37447E, 0xff405493, 0xff834A2B, 0xffF1F2F9, 0xffBEC9FF, 0xff151722),
 journalSwatch("桑葚", 0xff3D254A, 0xff563768, 0xff684786, 0xff854225, 0xffF7F2F8, 0xffE0BDF7, 0xff1C1520),
 journalSwatch("陶红", 0xff512825, 0xff733D35, 0xff883A30, 0xff73551B, 0xffFBF3EE, 0xffFFB6A9, 0xff221613),
 journalSwatch("麦芽", 0xff49371F, 0xff634C2C, 0xff795321, 0xff46613D, 0xffFAF5EA, 0xffECC38C, 0xff201A12),
 journalSwatch("岩灰", 0xff26313B, 0xff394957, 0xff465D6F, 0xff854A26, 0xffF1F4F5, 0xffB3CFDE, 0xff161B20),
)

var scheme by mutableIntStateOf(0)
var night by mutableStateOf(false)
val palette get()=swatches[scheme]
val green get()=palette.colors[if(night)8 else 4]
val accent get()=palette.colors[if(night)8 else 5]
val lime get()=palette.colors[2]
val apricot=Color(0xffffce99)
val paper get()=palette.colors[if(night)10 else 7]
val ink get()=if(night)Color(0xfff7f7f7) else Color(0xff080808)
val muted get()=if(night)Color(0xffbdbdc3) else Color(0xff62656b)
val panel get()=if(night)Color(0xff1c1c1e) else Color.White
val soft get()=if(night)Color(0xff323235) else Color(0xfff2f2f5)
val rule get()=ink.copy(.12f)
val regular=FontWeight.Medium
val semi=FontWeight.SemiBold
fun Double.pretty()=String.format(Locale.US,"%,d",roundToLong())
fun LocalDate.cn()=format(DateTimeFormatter.ofPattern("yyyy年M月d日",Locale.CHINA))
fun Modifier.round(n:Int=60)=clip(RoundedCornerShape(n.dp))
fun Modifier.panel(n:Int=22)=round(n).background(panel)
@Composable fun divider(left:Int=0){Box(Modifier.padding(start=left.dp).fillMaxWidth().height(.6.dp).background(rule))}
@Composable fun surface(pad:Int=18,gap:Int=10,dark:Boolean=false,r:Int=24,body:@Composable ColumnScope.()->Unit){
 val base=Modifier.fillMaxWidth().round(r)
 Column((if(dark)base.background(palette.brush)else base.background(panel)).padding(pad.dp),verticalArrangement=Arrangement.spacedBy(gap.dp)){
  CompositionLocalProvider(LocalContentColor provides if(dark)Color.White else ink){body()}
 }
}
@Composable fun segment(options:List<String>,idx:Int,change:(Int)->Unit){
 Row(Modifier.fillMaxWidth().round().background(ink.copy(.075f)).padding(2.dp)){
  options.forEachIndexed{i,n->Box(Modifier.weight(1f).heightIn(min=28.dp).round().background(if(i==idx)if(night)Color(0xff636366)else Color.White else Color.Transparent).clickable{change(i)},contentAlignment=Alignment.Center){Text(n,fontSize=13.sp,fontWeight=if(i==idx)semi else regular)}}
 }
}
@Composable fun action(s:String,sign:String="",color:Color=accent,click:()->Unit){
 Row(Modifier.round(12).clickable(onClick=click).padding(vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
 if(sign!="")symbol(sign,color,20)
 Text(s,color=color,fontSize=15.sp,fontWeight=regular)
 }
}
@Composable fun section(s:String){Text(s,Modifier.padding(start=18.dp,top=3.dp),color=muted,fontWeight=semi,fontSize=16.sp)}
@Composable fun item(s:String,icon:String="",c:Color=green,value:String="",arrow:Boolean=true,click:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=52.dp).padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  if(icon.isNotBlank())Box(Modifier.size(30.dp).round(9).background(c.copy(.13f)),contentAlignment=Alignment.Center){symbol(icon,c,20)}
  Text(s,Modifier.weight(1f),fontSize=16.sp,color=if(arrow)ink else c)
  if(value.isNotEmpty())Text(value,color=muted,fontSize=15.sp)
  if(arrow)symbol("next",muted.copy(.55f),16)
 }
}
@Composable fun bar(x:Double,c:Color,h:Int=6){
 Box(Modifier.fillMaxWidth().height(h.dp).round().background(Color.White.copy(.20f))){
  Box(Modifier.fillMaxHeight().fillMaxWidth(x.coerceIn(0.0,1.0).toFloat()).round().background(c))
 }
}
private val paths=mapOf(
 "meal" to "M3 2V9Q3 12 6 12V22H8V12Q11 12 11 9V2H9V9H8V2H6V9H5V2ZM16 2Q12 7 13 14H16V22H19V2Z",
 "gym" to "M2 5H6Q7 5 7 7V17Q7 19 6 19H2Q1 19 1 17V7Q1 5 2 5M17 7Q17 5 18 5H22Q23 5 23 7V17Q23 19 22 19H18Q17 19 17 17ZM8 10H16V14H8Z",
 "trend" to "M2 3V21H22M3 14L9 9L15 13L22 7",
 "next" to "M9 5L16 12L9 19","prev" to "M15 4L7 12L15 20","down" to "M4 8L12 16L20 8","up" to "M4 16L12 8L20 16",
 "check" to "M4 12L10 19L21 4","refresh" to "M16 5Q5 1 4 12Q5 24 17 20Q22 18 21 11M13 1L17 5L13 9",
 "camera" to "M3 6H6L8 3H16L18 6H21Q23 6 23 9V18Q23 21 20 21H4Q1 21 1 18V9Q1 6 3 6Z",
 "text" to "M5 2H19Q22 2 22 6V15Q22 18 19 18H11L5 22V18Q2 18 2 15V6Q2 2 5 2",
 "star" to "M12 1L15 9H24L17 14L19 23L12 18L5 23L7 14L0 9H9Z",
 "write" to "M13 4H6Q3 4 3 7V18Q3 21 6 21H17Q20 21 20 18V11M10 14L20 4M22 2L22 2.1",
 "copy" to "M5 7H11L15 11V22H4V7ZM9 7V2H16L20 6V17H15M10 7V12H15",
 "scan" to "M2 7V5Q2 2 5 2H8M16 2H19Q22 2 22 5V7M22 17V19Q22 22 19 22H16M8 22H5Q2 22 2 19V17M6 8H18M6 12H18M6 16H13",
 "calendar" to "M3 4H21Q23 4 23 6V19Q23 21 21 21H3Q1 21 1 19V6Q1 4 3 4ZM1 8H23M6 12H7M11 12H12M16 12H17M6 16H7M11 16H12M16 16H17",
 "gear" to "M10 1H14L15 4L17 5L20 4L22 7L20 10L20 11L23 13L22 16L19 16L17 18L17 21L14 23L12 20L10 20L8 22L5 20L6 17L4 15L1 15V11L4 10L5 8L3 5L6 3L9 5Z",
 "plus" to "M12 3V21M3 12H21","person" to "M2 22Q2 13 12 13Q22 13 22 22Z",
 "moon" to "M14 2Q0 1 2 15Q6 28 21 18Q8 18 14 2Z",
 "wave" to "M1 6Q4 2 8 5T16 5Q20 2 23 6M1 12Q4 8 8 11T16 11Q20 8 23 12M1 18Q4 14 8 17T16 17Q20 14 23 18",
 "tree" to "M12 21V13M8 17Q-2 16 3 8Q4 4 8 5Q12 -2 16 5Q23 4 22 12Q22 18 15 17L12 21Z",
 "mountain" to "M0 20L8 8L11 12L16 3L24 20ZM17 11L14 8L12 12L16 14Z",
 "heart" to "M12 22C-10 9 5 -4 12 6C19 -4 34 9 12 22",
 "fire" to "M9 1Q20 5 21 14C21 25 3 25 3 14L7 7L9 12Q12 8 9 1",
 "play" to "M5 2L22 12L5 22Z","pause" to "M4 3H10V21H4ZM14 3H20V21H14Z",
 "spark" to "M11 1L13 10L22 12L13 14L11 23L9 14L1 12L9 10ZM20 1L21 4L24 5L21 6L20 9L19 6L16 5L19 4Z",
 "clock" to "M12 6V12L16 15","arrow" to "M4 20L20 4M6 4H20V18",
 "pie" to "M12 2V12L21 8M12 12L20 19",
 "sliders" to "M2 6H22M2 12H22M2 18H22",
 "dawn" to "M1 19H23M5 16C6 6 18 6 19 16M12 3V6M3 7L6 9M18 9L21 7"
)
@Composable fun symbol(id:String,c:Color=ink,n:Int=22,label:String=""){
 val path=remember(id){paths[id]?.let{androidx.core.graphics.PathParser.createPathFromPathData(it)?.asComposePath()}}
 Canvas(Modifier.size(n.dp).then(if(label=="")Modifier else Modifier.semantics{contentDescription=label})){
  scale(size.width/24f,size.height/24f,Offset.Zero){
   val pen=Stroke(1.9f,cap=StrokeCap.Round,join=StrokeJoin.Round)
   if(path!=null)drawPath(path,c,style=if(id in listOf("meal","camera","gym","text","star","moon","heart","fire","person","play","pause","tree","mountain","spark"))Fill else pen)
   fun circle(x:Int,y:Int,r:Float,color:Color=c,line:Boolean=false)=drawCircle(color,r,Offset(x.toFloat(),y.toFloat()),style=if(line)pen else Fill)
   when(id){
    "trend"->{circle(9,9,2f);circle(15,13,2f);circle(22,7,2f)}
    "gear"->circle(12,12,4f,c,true)
    "clock","pie"->circle(12,12,10f,c,true)
    "target"->{circle(12,12,10f,c,true);circle(12,12,6f,c,true);circle(12,12,2.6f)}
    "camera"->{circle(12,13,5f,Color.White,true);circle(19,9,1f,Color.White)}
    "text"->{drawLine(Color.White,Offset(7f,8f),Offset(17f,8f),1.2f);drawLine(Color.White,Offset(7f,12f),Offset(14f,12f),1.2f)}
    "person"->circle(12,6,5f)
    "dots"->listOf(5,12,19).forEach{circle(it,12,1.8f)}
    "sun","flower"->{circle(12,12,5f,c,true);repeat(8){rotate(it*45f,Offset(12f,12f)){drawLine(c,Offset(12f,1f),Offset(12f,4f),if(id=="sun")1.8f else 5f,StrokeCap.Round)}}}
    "sliders"->{circle(8,6,2f);circle(16,12,2f);circle(10,18,2f)}
    "palette"->{circle(12,12,11f);for(i in 0..3)rotate(i*55f-90f,Offset(12f,12f)){circle(12,5,2f,Color.White)};circle(16,16,3f,Color.White)}
   }
  }
 }
}
