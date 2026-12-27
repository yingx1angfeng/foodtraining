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

fun clockText(sec:Long)="%d:%02d".format(Locale.US,sec/60,sec%60)
@Composable fun MainActivity.liveHeader(l:J){
 val paused=l.optLong("pause")>0
 val ms=l.a("moves").all()
 val total=ms.sumOf{it.o("goal").optInt("sets",3)}
 val count=ms.sumOf{it.a("sets").length()}
 var t by remember{mutableLongStateOf(now())}
 LaunchedEffect(Unit){while(true){delay(500);t=now()}}
 val rest=((l.optLong("restUntil")-if(paused)l.optLong("pause")else t)+999)/1000
 Column(Modifier.padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
  Box(Modifier.fillMaxWidth()){
   Row(Modifier.align(Alignment.CenterStart),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
    symbol("clock",ink,18);Text(clockText(l.elapsed()),fontWeight=semi)
   }
   Text("$count / $total 组",Modifier.align(Alignment.Center),fontWeight=semi)
   Row(Modifier.align(Alignment.CenterEnd).round().background(green.copy(.14f)).clickable{
    if(paused){val diff=now()-l.optLong("pause");l.put("paused",l.optLong("paused")+diff).put("restUntil",l.optLong("restUntil")+diff);l.remove("pause")}else l.put("pause",now())
    save()
   }.padding(12.dp,10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
    symbol(if(paused)"play" else "pause",green,16);Text(if(paused)"继续" else "暂停",color=green,fontWeight=semi)
   }
  }
  if(rest>0)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Text("组间休息  ${clockText(rest)}",color=accent,fontWeight=semi)
   Text("跳过",Modifier.clickable{l.remove("restUntil");save()},color=accent,fontWeight=semi)
  }
  Box(Modifier.fillMaxWidth().height(4.dp).round().background(rule)){Box(Modifier.fillMaxHeight().fillMaxWidth((count.toFloat()/max(1,total)).coerceIn(0f,1f)).background(green))}
 }
}
@Composable fun MainActivity.exercises(){
 var q by remember{mutableStateOf("")}
 var muscle by remember{mutableStateOf("")}
 var equipment by remember{mutableStateOf("")}
 input("搜索动作",q){q=it}
 strip{btn("全部肌群",muscle.isEmpty()){muscle=""};library.map{it.getString(3)}.distinct().forEach{v->btn(v,muscle==v){muscle=v}}}
 strip{btn("全部器械",equipment.isEmpty()){equipment=""};library.map{it.getString(2)}.distinct().forEach{v->btn(v,equipment==v){equipment=v}}}
 fun choose(n:String){
  val live=db.getJSONObject("live");val a=live.a("moves")
  if(replacement>=0){
   val m=a.getJSONObject(replacement)
   if(m.a("sets").length()>0)return toast("已完成组数的动作不能替换")
   m.put("n",n)
  }else a.put(J().put("n",n).put("sets",A()))
  save();show()
 }
 if(replacement==-1&&q.isNotBlank())btn("添加自定义动作 · $q"){choose(q)}
 val matches=library.filter{it.toString().contains(q,true)&&it.getString(3).contains(muscle)&&it.getString(2).contains(equipment)}
 if(matches.isEmpty())hint("没有匹配的动作")
 matches.forEach{x->surface{
  title(x.getString(0));hint("${x[3]} · ${x[2]} · ${x[1]}");Text(x.getString(4),fontSize=14.sp)
  if(replacement>=-1)action(if(replacement<0)"添加动作" else "替换动作","plus"){choose(x.getString(0))}
 }}
}
@Composable fun MainActivity.sessionPage(l:J){
 val paused=l.optLong("pause")>0
 val sessions=db.a("sessions")
 l.a("moves").all().forEachIndexed{i,m->
  val meta=library.find{it[0]==m.s("n")}
  val g=m.o("goal")
  val sets=m.a("sets")
  section(if(meta==null)"自定义动作" else "${meta[3]} · ${meta[2]}")
  surface(19,10){
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){
     Text(m.s("n"),fontSize=17.sp,fontWeight=semi);hint("${g.optInt("sets",3)} 组 × ${g.optInt("reps",10)} 次 · 休息 ${g.optInt("rest",90)} 秒")
    }
    Box(Modifier.size(34.dp).clickable{replacement=i;show("动作库")},contentAlignment=Alignment.Center){symbol("refresh",green,22,"替换动作")}
   }
   var more by remember{mutableStateOf(false)}
   Row(Modifier.fillMaxWidth().clickable{more=!more},horizontalArrangement=Arrangement.SpaceBetween){
    hint("动作提示");symbol(if(more)"down" else "next",ink,16)
   }
   if(more){if(meta!=null)Text(meta.getString(4),fontSize=14.sp);action("移除动作",color=Color(0xffdd4444)){confirm("删除该动作和组数？"){l.a("moves").remove(i);save()}}}
   sets.foods().forEachIndexed{j,x->action("第 ${j+1} 组   ${x[0]} kg × ${x[1]} 次","check"){
    moveIndex=i;setIndex=j;form=J().put("kg",x[0]).put("reps",x[1]).put("rest",g.optInt("rest",90));show("记录组")
   }}
   val old=sessions.all().asReversed().flatMap{it.a("moves").all()}.firstOrNull{it.s("n")==m.s("n")}?.a("sets")?.optJSONArray(sets.length())?:sets.optJSONArray(sets.length()-1)
   var kg by remember{mutableStateOf(old?.get(0)?.toString()?:"0")}
   var reps by remember{mutableStateOf(old?.get(1)?.toString()?:g.optInt("reps",10).toString())}
   Text("第 ${sets.length()+1} 组",fontWeight=semi,fontSize=15.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
    for(k in 0..1){
     androidx.compose.foundation.text.BasicTextField(if(k==0)kg else reps,{v:String->if(k==0)kg=v else reps=v},modifier=Modifier.weight(1f).border(.7.dp,rule,RoundedCornerShape(6.dp)).padding(7.dp),textStyle=androidx.compose.ui.text.TextStyle(color=ink,fontSize=17.sp),singleLine=true,keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal))
     Text(if(k==0)"kg" else "次",color=muted)
    }
    Box(Modifier.width(52.dp).height(40.dp).round().background(palette.colors[5]).clickable{
     if(paused)toast("请先继续训练")else safe{
      val w=kg.toDouble();val r=reps.toInt();require(w in 0.0..2000.0&&r in 1..1000)
      sets.put(A().put(w).put(r));l.put("restUntil",now()+g.optInt("rest",90)*1000L);save()
     }
    },contentAlignment=Alignment.Center){symbol("check",Color.White,22,"完成一组")}
   }
  }
 }
 surface(0,0){item("结束并保存训练",arrow=false){
  if(l.a("moves").all().none{it.a("sets").length()>0})toast("请先记录一组")else confirm("保存本次训练？"){
   l.put("minutes",max(1,l.elapsed()/60));sessions.put(l);db.remove("live");session=false;save()
  }
 }}
 surface(0,0){item("添加动作","plus",arrow=false){replacement=-1;show("动作库")};divider(54);item("放弃训练","clock",Color(0xffdf4740),arrow=false){confirm("丢弃进行中的训练？"){db.remove("live");session=false;save()}}}
}
@Composable fun MainActivity.plansHome(){
 val live=db.optJSONObject("live")
 if(session&&live!=null){sessionPage(live);return}
 val plans=db.a("plans")
 val starter=J().put("title","全身力量").put("moves",A(listOf("徒手深蹲","上斜俯卧撑","臀桥"))).put("goals",A(listOf(10,8,12).map{J().put("sets",3).put("reps",it).put("rest",90)}))
 val entries=plans.all().ifEmpty{listOf(starter)}
 val first=entries.first()
 fun plan(i:Int=-1){
  planIndex=i;val p=plans.optJSONObject(i)?:J();form=(p.optJSONObject("goal")?.copy()?:J().put("sets",3).put("reps",10).put("rest",90)).put("list",p.a("moves").strings().joinToString("、")).put("title",p.s("title")).put("id",p.s("id"));show("计划")
 }
 surface(21,10,true,26){
  Text(if(live!=null)if(live.optLong("pause")>0)"训练已暂停" else "训练进行中" else if(first===starter)"徒手全身训练" else "我的计划",color=lime)
  Text((live?:first).s("title"),fontSize=26.sp,fontWeight=semi)
  Text(if(live!=null)live.summary() else "${first.a("moves").length()} 个动作  ·  ${first.a("moves").strings().indices.sumOf{first.a("goals").optJSONObject(it)?.optInt("sets")?:first.o("goal").optInt("sets",3)}} 组")
  Row(Modifier.round().background(lime).clickable{if(live==null)startWorkout(first)else session=true}.padding(16.dp,10.dp),verticalAlignment=Alignment.CenterVertically){
   symbol("play",palette.colors[5],16);Text(if(live==null)" 开始"+first.s("title") else " 回到训练",color=palette.colors[5],fontWeight=semi)
  }
 }
 section("我的计划")
 surface(0,0){
  entries.forEachIndexed{i,p->
   Row(Modifier.padding(17.dp),verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){Text(if(p===starter)"徒手全身训练" else p.s("title"),fontWeight=semi);hint(p.a("moves").strings().joinToString(" · "))}
    if(p!==starter)Box(Modifier.size(38.dp).clickable{plan(i)},contentAlignment=Alignment.Center){symbol("write",green,20,"编辑计划")}
    if(live==null)Box(Modifier.size(38.dp).clickable{startWorkout(p)},contentAlignment=Alignment.Center){symbol("play",green,20,"开始训练")}
   };divider(18)
  }
  item("手动创建计划","plus",arrow=false){plan()};divider(54)
  item("AI 编排计划","spark",arrow=false){form=J().put("days",3);show("生成计划")}
  if(live==null){divider(54);item("自由训练","gym",arrow=false){startWorkout(J().put("title","自由训练"))}}
 }
 val sessions=db.a("sessions")
 if(sessions.length()>0)section("训练历史")
 sessions.all().sortedByDescending{it.s("d")}.forEach{s->surface{
  Text(s.s("title"),fontWeight=semi);hint(s.s("d")+" · "+s.s("minutes")+" 分钟 · "+s.summary())
  var open by remember{mutableStateOf(false)}
  action(if(open)"收起" else "查看详情"){open=!open}
  if(open){s.a("moves").all().forEach{m->Text(m.s("n")+"　"+m.a("sets").foods().joinToString{"${it[0]} × ${it[1]}"})};btn("删除"){confirm("删除该训练？"){sessions.remove(sessions.all().indexOf(s));save()}}}
 }}
}
