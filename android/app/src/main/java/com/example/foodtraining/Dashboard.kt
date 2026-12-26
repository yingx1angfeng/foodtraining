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

@Composable fun MainActivity.overview(){
 val week=daysOfWeek(0).reversed()
 val complete=week.filter{db.o("days").optBoolean(it)&&todayMeals(it).isNotEmpty()}
 val partial=week.filter{it !in complete&&todayMeals(it).isNotEmpty()}
 val weights=week.mapNotNull{point(it,4)}
 val target=db.optDouble("target",0.0)
 val start=(89L downTo 0L).firstNotNullOfOrNull{point(day.minusDays(it).toString(),4)}
 Box(Modifier.round(26).clickable{show("减脂周报")}){
  surface(20,11,true,26){
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("减脂周报",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=21.sp)
    symbol("arrow",Color.White,20);Text("  查看",fontSize=15.sp)
   }
   Text("近 7 天 · ${complete.size} 天完整 · ${partial.size} 天部分记录",fontSize=15.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
    week.forEach{d->Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
     bar(if(d in complete||d in partial)1.0 else 0.0,if(d in complete)lime else apricot,7)
     Text("${LocalDate.parse(d).dayOfMonth}日",fontSize=12.sp)
    }}
   }
   Box(Modifier.fillMaxWidth().height(.6.dp).background(Color.White.copy(.22f)))
   if(start!=null&&target>0&&weights.isNotEmpty()){
    val gap=weights.average()-target
    val ratio=if(start==target)1.0 else ((weights.average()-start)/(target-start)).coerceIn(0.0,1.0)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("起点 ${start.f()} 千克",fontSize=13.sp);Text("进度 ${(ratio*100).roundToInt()}%",fontSize=13.sp)}
    bar(ratio,lime,5)
    Text("以近 90 天最早的测量日为起点，按近七天均重计算。",fontSize=12.sp)
    Text("目标 ${target.f()} 千克 · 周均重比目标"+if(gap>0)"高 ${gap.f()} 千克" else "低 ${abs(gap).f()} 千克",fontSize=14.sp)
   }else Text(if(target<=0)"在设置中添加目标体重，查看减重进度。" else "记录体重后查看进度。",fontSize=14.sp)
  }
 }
 section("近七天")
 surface(20,13){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("完整日均摄入",fontSize=17.sp);Text(if(complete.isEmpty())"—" else complete.map{sum(it)}.average().pretty()+" 千卡",color=muted)}
  divider()
  if(complete.isNotEmpty()||partial.isNotEmpty()){
   val values=week.map{sum(it)}
   val step=max(100,ceil(values.max()/400).toInt()*100)
   var index by remember{mutableIntStateOf(-1)}
   Box(Modifier.fillMaxWidth().height(164.dp)){
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.SpaceBetween){
     for(y in 4 downTo 0)Row(verticalAlignment=Alignment.CenterVertically){
      Box(Modifier.weight(1f).height(.6.dp).background(rule))
      Text((step*y).toDouble().pretty(),Modifier.width(42.dp),fontSize=11.sp,color=muted,textAlign=TextAlign.End)
     }
    }
    Row(Modifier.fillMaxSize().padding(end=42.dp,top=8.dp,bottom=8.dp).pointerInput(week){
     awaitEachGesture{
      val first=awaitFirstDown(requireUnconsumed=false);index=(first.position.x*7/size.width).toInt().coerceIn(0,6)
      do{val e=awaitPointerEvent();val change=e.changes.first();index=(change.position.x*7/size.width).toInt().coerceIn(0,6)}while(e.changes.any{it.pressed})
     }
    },verticalAlignment=Alignment.Bottom){
     week.forEachIndexed{i,d->Box(Modifier.weight(1f).padding(horizontal=5.dp).fillMaxHeight((values[i]/(4*step)).coerceIn(0.0,1.0).toFloat()).round(3).background((if(d in complete)accent else Color(0xffff9024)).copy(if(index<0||index==i)1f else .45f)))}
    }
   }
   Row(Modifier.fillMaxWidth().padding(end=21.dp),horizontalArrangement=Arrangement.SpaceBetween){listOf(0,2,4,6).forEach{Text(LocalDate.parse(week[it]).format(DateTimeFormatter.ofPattern("M月d日")),fontSize=11.sp,color=muted)}}
   hint(if(index<0)"拖动图表查看数值" else week[index]+" · "+if(todayMeals(week[index]).isEmpty())"无记录" else values[index].pretty()+" 千卡")
   divider();hint("橙色为部分记录日，仅完整日计入均值。")
  }else hint("记录餐食后，在这里查看七天热量图。")
  divider();Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("平均体重");Text(if(weights.isEmpty())"—" else weights.average().f()+" 千克",color=muted)}
  action("记录身体测量","plus"){measure()}
 }
}
fun MainActivity.measure(){form=J();for(k in 4..9)form.put("$k",data(k).s(day.toString()));show("测量")}
@Composable fun MainActivity.activityPage(){
 section("今日活动")
 surface{
  for(i in 10..11)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Text(metrics[i]);val v=health.o("$i").optDouble(day.toString(),-1.0)
   Text(if(v<0)"暂无记录" else v.pretty()+" "+units[i],color=muted)
  }
  action("选择健康数据","heart"){settingsParent="";show("健康数据")}
 }
 section("近七天训练")
 val list=db.a("sessions").all().filter{it.s("d") in daysOfWeek(0)}
 surface{
  if(list.isEmpty())hint("近七天暂无训练记录")
  list.forEach{title(it.s("title"));hint(it.s("d")+" · "+it.s("minutes")+" 分钟 · "+it.summary())}
 }
}
fun MainActivity.dayBudget():Double{
 val g=db.a("goals").num(0)
 if(day!=LocalDate.now()||g<=0||!prefs().getBoolean("dynamic",false)||!health.has("10"))return g
 val delta=health.optDouble("delta",0.0)
 if(delta<0||now()-health.optLong("activityTime")>7200000)return g
 return (g+delta).roundToInt().toDouble()
}
