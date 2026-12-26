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


import android.health.connect.*
import android.health.connect.datatypes.*
import android.os.OutcomeReceiver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures

val permissions=mapOf(4 to "WEIGHT",6 to "BODY_FAT",8 to "HEIGHT",9 to "LEAN_BODY_MASS",10 to "ACTIVE_CALORIES_BURNED",11 to "STEPS")
@android.annotation.TargetApi(34)
object SystemHealth{
 fun read(a:MainActivity,i:Int){
  val manager=a.getSystemService(HealthConnectManager::class.java)?:return a.toast("系统未提供健康数据服务")
  if(i>=10){ActivityReader.fetch(a,i,manager);return}
  fun <T:InstantRecord> pull(type:Class<T>,value:(T)->Double){
   val request=ReadRecordsRequestUsingFilters.Builder(type).setTimeRangeFilter(TimeInstantRangeFilter.Builder().setStartTime(Instant.now().minusSeconds(90*86400L)).setEndTime(Instant.now()).build()).setAscending(true).setPageSize(1000).build()
   manager.readRecords(request,a.mainExecutor,object:OutcomeReceiver<ReadRecordsResponse<T>,HealthConnectException>{
    override fun onError(error:HealthConnectException){a.toast("请检查健康数据权限或系统可读时间范围")}
    override fun onResult(result:ReadRecordsResponse<T>){
     val map=J()
     result.records.forEach{map.put(it.time.atZone(ZoneId.systemDefault()).toLocalDate().toString(),value(it))}
     a.health.put(i.toString(),map);a.stamp++;a.toast("读取 ${map.length()} 个测量日，仅本次会话可用")
    }
   })
  }
  when(i){
   4->pull(WeightRecord::class.java){it.weight.inGrams/1000}
   6->pull(BodyFatRecord::class.java){it.percentage.value}
   8->pull(HeightRecord::class.java){it.height.inMeters*100}
   9->pull(LeanBodyMassRecord::class.java){it.mass.inGrams/1000}
  }
 }
}
fun MainActivity.data(i:Int)=if(i==4)db.o("weights")else db.o("m$i")
fun MainActivity.point(d:String,i:Int):Double?{
 if(i<4)return if(todayMeals(d).isEmpty())null else sum(d,i)
 if(data(i).has(d))return data(i).optDouble(d)
 if(health.o("$i").has(d))return health.o("$i").optDouble(d)
 if(i==5&&d>=day.minusDays(29).toString()){
  val h=(0L..89).firstNotNullOfOrNull{point(day.minusDays(it).toString(),8)}?:db.o("profile").optDouble("h",0.0)
  if(h>0)return point(d,4)?.div((h/100).pow(2))
 }
 return null
}
fun MainActivity.week(offset:Int):String{
 val ds=(offset..offset+6).map{day.minusDays(it.toLong()).toString()}
 val complete=ds.filter{db.o("days").optBoolean(it)&&todayMeals(it).isNotEmpty()}
 val weights=ds.mapNotNull{point(it,4)}
 fun avg(l:List<Double>)=if(l.isEmpty())"—" else l.average().f()
 return "完整 ${complete.size} 天 · 日均 ${avg(complete.map{sum(it)})} 千卡\n均重 ${avg(weights)} kg · 训练 ${db.a("sessions").all().count{it.s("d") in ds}} 次"
}
fun MainActivity.healthSummary()=if(db.o("share").optBoolean(db.s("provider")))" 近七天 "+week(0) else ""
@Composable fun MainActivity.trends(){
 val d=day.toString()
 if(page=="测量"){
  for(k in 4..9)field(form,"$k",metrics[k]+" "+units[k])
  btn("保存到 $d",true){safe{
   val values=(4..9).filter{form.s("$it").isNotBlank()}.associateWith{form.number("$it").also{require(it>0)}}
   for(k in 4..9)if(k in values)data(k).put(d,values[k])else data(k).remove(d)
   save();show()
  }}
  return
 }
 if(trendsTab==0){overview();return}
 if(trendsTab==3){activityPage();return}
 val ids=if(trendsTab==1)(0..3)else (4..9)
 val i=if(metric in ids)metric else ids.first
 strip{listOf(7,30,90).forEach{n->btn("$n 天",n==period){period=n}}}
 strip{ids.forEach{k->btn(metrics[k],i==k){metric=k}}}
 val days=(period-1 downTo 0).map{day.minusDays(it.toLong()).toString()}
 val vs=days.mapNotNull{date->point(date,i)?.let{date to it}}
 tile{
  title(metrics[i]+if(vs.isEmpty())" · 暂无记录" else " · 平均 "+vs.map{it.second}.average().f()+" "+units[i])
  if(vs.isNotEmpty()){
   val lo=vs.minOf{it.second};val hi=vs.maxOf{it.second}
   var index by remember(period,i,d){mutableIntStateOf(vs.lastIndex)}
   Canvas(Modifier.fillMaxWidth().height(145.dp).pointerInput(vs){detectTapGestures{pos->index=vs.indices.minBy{abs(days.indexOf(vs[it].first)*size.width/(period-1f)-pos.x)}}}){
    val points=vs.map{(date,y)->Offset(6+(size.width-12)*days.indexOf(date)/(period-1f),size.height-10-(size.height-20)*(if(hi==lo).5f else ((y-lo)/(hi-lo)).toFloat()))}
    points.zipWithNext().forEach{(a,b)->drawLine(green,a,b,4f)}
    points.forEachIndexed{j,p->drawCircle(if(j==index)Color(0xffda8235) else green,if(j==index)10f else 5f,p)}
   }
   val pair=vs[index.coerceIn(0,vs.lastIndex)]
   Text(pair.first+"　"+pair.second.f()+units[i]+"　变化 "+(vs.last().second-vs.first().second).f())
   hint("点图查看数值，缺测日不补零。"+if(i==5)"缺少 BMI 时用近 30 天体重与身高估算。" else "")
  }
  btn("记录身体测量"){form=J();for(k in 4..9)form.put("$k",data(k).s(d));show("测量")}
  if(i==4&&db.optDouble("target",0.0)>0)Text("目标体重 "+db.s("target")+" kg")
 }

}
@Composable fun MainActivity.weekly(){
 val days=(13 downTo 0).map{day.minusDays(it.toLong()).toString()}
 tile{title("七天回顾");Text(week(0));hint("此前七天");Text(week(7))
  btn("AI 周总结"){val include=db.o("share").optBoolean(db.s("provider"));ai("总结饮食趋势，不做诊断。近七天 "+week(0).substringBefore("\n")+(if(include)healthSummary() else "")+" 此前七天 "+week(7).substringBefore("\n"))}
  if(listOf(0,7).all{n->val ds=daysOfWeek(n);ds.count{db.o("days").optBoolean(it)&&todayMeals(it).isNotEmpty()}>=5&&ds.count{point(it,4)!=null}>=3})btn("复核目标"){settingsParent="减脂周报";form=db.o("profile").copy().put("w",daysOfWeek(0).mapNotNull{point(it,4)}.average().f());show("目标估算")}
 }
 var open by remember{mutableStateOf(false)}
 tile{action("核对完整日",if(open)"up" else "down"){open=!open};if(open)days.reversed().filter{point(it,0)!=null||todayMeals(it).isNotEmpty()}.forEach{date->
  strip{btn(date){day=LocalDate.parse(date);tab=0;show()};Text(point(date,0)?.f()?:"—");if(todayMeals(date).isNotEmpty())btn(if(db.o("days").optBoolean(date))"✓ 完整" else "补标"){db.o("days").put(date,!db.o("days").optBoolean(date));save()}}
 }}
}
fun MainActivity.daysOfWeek(n:Int)=(n..n+6).map{day.minusDays(it.toLong()).toString()}




@android.annotation.TargetApi(34)
object ActivityReader{
 fun fetch(a:MainActivity,i:Int,manager:HealthConnectManager){
  val zone=ZoneId.systemDefault()
  val now=ZonedDateTime.now(zone)
  val start=now.minusDays(14).toLocalDate().atStartOfDay(zone)
  fun <T:IntervalRecord> load(type:Class<T>,value:(T)->Double){
   val totals=mutableMapOf<String,Double>();val comparable=mutableMapOf<String,Double>()
   var latest=0L
   fun read(token:Long?){
    val builder=ReadRecordsRequestUsingFilters.Builder(type).setTimeRangeFilter(TimeInstantRangeFilter.Builder().setStartTime(start.toInstant()).setEndTime(now.toInstant()).build()).setPageSize(1000)
    if(token!=null)builder.setPageToken(token)
    manager.readRecords(builder.build(),a.mainExecutor,object:OutcomeReceiver<ReadRecordsResponse<T>,HealthConnectException>{
     override fun onError(error:HealthConnectException){a.health.remove("$i");a.stamp++;a.toast("未能读取活动，请检查系统授权")}
     override fun onResult(result:ReadRecordsResponse<T>){
      result.records.forEach{r->
       val d=r.startTime.atZone(zone).toLocalDate()
       val key=d.toString()
       val cut=d.atTime(now.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
       val t=r.startTime.toEpochMilli()
       val end=r.endTime.toEpochMilli()
       totals[key]=(totals[key]?:0.0)+value(r)
       if(cut>t)comparable[key]=(comparable[key]?:0.0)+value(r)*((cut-t).toDouble()/max(1L,end-t)).coerceIn(0.0,1.0)
       latest=max(latest,end)
      }
      if(result.nextPageToken>=0){read(result.nextPageToken);return}
      a.health.put("$i",J(totals))
      if(i==10){
       val today=comparable[now.toLocalDate().toString()]
       val previous=(1L..14L).mapNotNull{comparable[now.minusDays(it).toLocalDate().toString()]}
       val usable=today!=null&&previous.size>=5&&System.currentTimeMillis()-latest<7200000
       a.health.put("activityTime",latest).put("delta",if(usable)today!!-previous.average() else 0.0)
      }
      a.stamp++
     }
    })
   }
   read(null)
  }
  if(i==10)load(ActiveCaloriesBurnedRecord::class.java){it.energy.inCalories/1000.0}
  else load(StepsRecord::class.java){it.count.toDouble()}
 }
}
