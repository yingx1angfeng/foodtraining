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


fun now()=System.currentTimeMillis()
fun J.elapsed()=((optLong("pause").takeIf{it>0}?:now())-getLong("start")-optLong("paused")).coerceAtLeast(0)/1000
fun J.summary():String{
 val sets=a("moves").all().flatMap{it.a("sets").foods()}
 return "${sets.size} 组 · ${sets.sumOf{it.num(0)*it.num(1)}.f()} kg"
}
fun MainActivity.startWorkout(p:J){
 val blocks=p.a("moves").strings().mapIndexed{i,n->J().put("n",n).put("sets",A()).put("goal",p.a("goals").optJSONObject(i)?:p.optJSONObject("goal")?:J())}
 db.put("live",J().put("id",uid()).put("title",p.s("title")).put("d",day.toString()).put("start",now()).put("moves",A(blocks)))
 session=true;save();show()
}
@Composable fun MainActivity.gym(){
 val live=db.optJSONObject("live")
 val sessions=db.a("sessions")
 val plans=db.a("plans")
 val library=moves.keys().asSequence().map{moves.getString(it)}.toList()
 when(page){
 "计划"->{
  field(form,"title","计划名称")
  field(form,"list","动作，以顿号或逗号分隔")
  strip{library.forEach{n->btn(n){form.put("list",listOf(form.s("list"),n).filter{it.isNotBlank()}.joinToString("、"));stamp++}}}
  field(form,"sets","默认组数");field(form,"reps","目标次数");field(form,"rest","组间休息秒数")
  btn("保存计划",true){safe{
   val list=form.s("list").split("、",",","，","\n").map{it.trim()}.filter{it.isNotBlank()}
   require(form.s("title").isNotBlank()&&list.size in 1..12)
   val g=prescription(form)
   val p=J().put("id",form.s("id").ifBlank{uid()}).put("title",form.s("title")).put("moves",A(list)).put("goal",g)
   plans.put(if(planIndex<0)plans.length() else planIndex,p);save();show()
  }}
  if(planIndex>=0)btn("删除计划"){confirm("删除这份计划？"){plans.remove(planIndex);save();show()}}
 }
 "生成计划"->{
  field(form,"days","每周训练天数 1–7");field(form,"pref","目标、可用器械和偏好")
  btn("生成并预览",true){safe{
   val n=form.getInt("days");require(n in 1..7)
   ai("按要求输出 $n 天训练计划，仅 JSON 数组，每项为 {\"title\":\"名称\",\"exercises\":[{\"name\":\"动作\",\"sets\":3,\"reps\":10,\"rest\":90}]}。只可选 $library 。"+form.s("pref")){s->
    val days=parseArray(s).all();require(days.size==n)
    val ps=days.map{d->val ex=d.a("exercises").all();require(ex.size in 1..12&&ex.all{it.s("name") in library})
     J().put("title",d.getString("title")).put("moves",A(ex.map{it.s("name")})).put("goals",A(ex.map{prescription(it)})).put("id",uid())}
    form.put("ps",A(ps));stamp++
   }
  }}
  form.a("ps").all().forEach{p->tile{title(p.s("title"));p.a("moves").strings().forEachIndexed{i,n->val g=p.a("goals").getJSONObject(i);Text("$n · ${g.s("sets")} × ${g.s("reps")} · ${g.s("rest")} 秒")}}}
  if(form.a("ps").length()>0)btn("加入计划"){form.a("ps").all().forEach{plans.put(it)};save();show()}
 }
 "添加动作"->{
  fun add(n:String){if(n.isNotBlank()&&live!=null){live.a("moves").put(J().put("n",n).put("sets",A()));save();show()}}
  field(form,"n","自定义名称");btn("添加"){add(form.s("n"))};library.forEach{btn(it){add(it)}}
 }
 "记录组"->{
  val sets=live!!.a("moves").getJSONObject(moveIndex).a("sets")
  field(form,"kg","负重 kg，自重填 0");field(form,"reps","次数");field(form,"rest","组间休息秒数")
  btn("保存这一组",true){safe{
   val w=form.number("kg");val r=form.s("reps").toInt();val rest=form.s("rest").toInt()
   require(w<=2000&&r in 1..1000&&rest in 0..600)
   sets.put(if(setIndex<0)sets.length() else setIndex,A().put(w).put(r))
   if(setIndex<0)live.put("restUntil",now()+rest*1000L)
   save();show()
  }}
  if(setIndex>=0)btn("删除组"){sets.remove(setIndex);save();show()}
 }
 else->plansHome()
 }
}
fun prescription(j:J):J{
 val n=j.s("sets").toInt();val r=j.s("reps").toInt();val t=j.s("rest").toInt()
 require(n in 1..12&&r in 1..100&&t in 0..600)
 return J().put("sets",n).put("reps",r).put("rest",t)
}
