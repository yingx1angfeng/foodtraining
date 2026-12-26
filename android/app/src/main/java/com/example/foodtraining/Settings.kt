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

fun MainActivity.openForm(name:String,from:String="设置"){
 origin=from
 form=when(name){
  "AI 服务"->J().put("model",db.o("models").s(db.s("provider")))
  "个人资料","饮食偏好与忌口"->db.o("profile").copy()
  "热量预算"->J().put("dynamic",prefs().getBoolean("dynamic",false))
  else->J().apply{for(i in 0..3)put("$i",db.a("goals").num(i).f());put("target",db.s("target"));put("auto",db.optBoolean("autoMacro"))}
 }
 savedForm=form.toString();show(name)
}
@Composable fun MainActivity.settings(){
 val g=db.a("goals")
 Spacer(Modifier.height(4.dp))
 Box(Modifier.round(27).clickable{openForm("热量与减重目标")}){
  surface(21,7,true,27){
   Row(verticalAlignment=Alignment.CenterVertically){
    symbol("target",lime,21);Spacer(Modifier.width(15.dp));Text("每日基础目标",Modifier.weight(1f),color=lime,fontWeight=regular)
    if(g.num(0)>0)Text(if(db.o("profile").optInt("goal")==1)"减脂" else "维持",color=lime)
   }
   Row(verticalAlignment=Alignment.CenterVertically){Text(if(g.num(0)>0)g.num(0).pretty() else "未设置",fontSize=34.sp,fontWeight=semi);if(g.num(0)>0)Text(" 千卡 / 天")}
   Text(if(g.num(1)>0)"蛋白质 ${g.num(1).f()} 克" else "点此设置热量与营养目标",fontSize=15.sp)
  }
 }
 surface(0,0){item("主题配色","palette",value=palette.name){show("主题配色")}}
 section("身体与饮食")
 surface(0,0){
  item("个人资料","person"){openForm("个人资料")};divider(60)
  item("热量与减重目标","target"){openForm("热量与减重目标")};divider(60)
  item("热量预算","fire",Color(0xffff9124),if(prefs().getBoolean("dynamic",false))"动态" else "固定"){openForm("热量预算")};divider(60)
  item("营养素目标","pie",palette.colors[if(night)9 else 6],if(db.optBoolean("autoMacro"))"自动分配" else "自定义"){openForm("营养素目标")};divider(60)
  item("饮食偏好与忌口","meal",Color(0xffb08e6f)){openForm("饮食偏好与忌口")}
 }
 section("AI 与健康")
 surface(0,0){
  item("AI 服务","spark",Color(0xffbd45d4),db.s("provider")){openForm("AI 服务")};divider(60)
  item("份量纠错记录","sliders",Color(0xff008eff),"${db.o("memory").length()} 项"){show("份量记忆")};divider(60)
  item("Health Connect","heart",Color(0xffff385a)){settingsParent="设置";show("健康数据")}
 }
 section("数据与隐私")
 surface(0,0){item("备份、恢复与导出","copy"){show("数据管理")}}
}
@Composable fun MainActivity.themes(){
 intake(true)
 Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("选择配色",fontSize=17.sp,fontWeight=semi);hint("点选即保存")}
 for(r in 0..2)Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
  for(i in 2*r..2*r+1){
   val x=swatches[i]
   val chosen=scheme==i
   Column(Modifier.weight(1f).border(2.dp,if(chosen)green else Color.Transparent,RoundedCornerShape(23.dp)).padding(4.dp).heightIn(min=96.dp).round(19).background(x.brush).clickable{scheme=i;prefs().edit().putInt("theme",i).apply()}.padding(15.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
     symbol(listOf("tree","wave","moon","flower","sun","mountain")[i],x.colors[2],27)
     Box(Modifier.size(20.dp).border(1.8.dp,Color.White.copy(.45f),CircleShape).background(if(chosen)Color.White else Color.Transparent,CircleShape),contentAlignment=Alignment.Center){if(chosen)symbol("check",x.colors[5],15)}
    }
    Text(x.name,fontSize=17.sp,fontWeight=semi,color=Color.White)
   }
  }
 }
 hint("配色随系统自动适应浅色和深色模式。")
}
@Composable fun MainActivity.editSettings(){
 fun done(){if(save()){toast("已保存");show(origin)}}
 fun numeric(i:Int)=if(form.s("$i").isBlank())0.0 else form.number("$i")
 fun macro(g:A){
  val kcal=g.num(0);val protein=g.num(1)
  g.put(2,round(max(0.0,kcal*.75-4*protein)*2.5)/10).put(3,round(kcal*.25/9*10)/10)
 }
 val p=db.s("provider")
 when(page){
 "AI 服务"->{
  segment(listOf("智谱","OpenAI"),if(p=="智谱")0 else 1){i->
   fun change(){db.put("provider",listOf("智谱","OpenAI")[i]);save();openForm("AI 服务")}
   if(form.toString()!=savedForm)confirm("放弃本次修改并切换服务？"){change()}else change()
  }
  surface{
   field(form,"model","模型名称")
   field(form,"key",if(ready(p))"API Key 已保存 · 留空沿用" else "API Key",true)
   strip{btn("保存",true){
    if(form.s("model").isBlank()||form.s("key").isNotBlank()&&!key(p,form.s("key").trim()))toast("请检查配置")
    else{db.o("models").put(p,form.s("model").trim());form.remove("key");done()}
   };btn("测试连接"){ai("连接测试，仅回复 OK")};btn("清除"){confirm("删除 $p 密钥？"){key(p,"");stamp++}}}
   val share=db.o("share").optBoolean(p)
   Row(verticalAlignment=Alignment.CenterVertically){Text("允许附加七天健康摘要",Modifier.weight(1f));Switch(share,{db.o("share").put(p,it);save()})}
   hint("仅对 $p 生效。摘要包含平均体重、训练次数和完整日饮食统计。")
   if(response.isNotEmpty())action("查看上次返回"){show("AI 返回")}
  }
 }
 "热量与减重目标"->{
  surface{field(form,"0","每日热量 · 千卡");field(form,"target","目标体重 · kg")
   btn("保存目标",true){safe{
    val cal=numeric(0);require(cal>0)
    val target=if(form.s("target").isBlank())0.0 else form.number("target")
    db.put("target",target);db.a("goals").put(0,cal)
    if(db.optBoolean("autoMacro"))macro(db.a("goals"));done()
   }}
  }
  surface(0,0){
   item("按个人资料估算","target"){settingsParent=origin;form=db.o("profile").copy();show("目标估算")};divider(58)
   item("停用每日目标","clock",Color(0xffe24545),arrow=false){confirm("停用每日目标？已有餐食仍然保留。"){db.put("goals",A(listOf(0,0,0,0)));done()}}
  }
 }
 "营养素目标"->{
  val auto=form.optBoolean("auto")
  segment(listOf("自定义","自动分配"),if(auto)1 else 0){form.put("auto",it==1);stamp++}
  surface{field(form,"1","蛋白质 · 克")
   if(!auto){field(form,"2","碳水 · 克");field(form,"3","脂肪 · 克")}else hint("脂肪按热量目标的 25% 估算，扣除蛋白质后余量分配给碳水。")
   btn("保存营养素目标",true){safe{val a=A((0..3).map{numeric(it)});if(auto)macro(a);db.put("goals",a).put("autoMacro",auto);done()}}
  }
 }
 "饮食偏好与忌口"->surface{field(form,"pref","饮食偏好、忌口和过敏原");btn("保存",true){db.o("profile").put("pref",form.s("pref"));done()}}
 "个人资料"->surface{
  field(form,"age","年龄");field(form,"h","身高 cm");field(form,"w","体重 kg")
  segment(listOf("男","女"),listOf("男","女").indexOf(form.s("sex"))){form.put("sex",listOf("男","女")[it]);stamp++}
  segment(listOf("久坐","轻量","中等","高活动"),form.optInt("activity")){form.put("activity",it);stamp++}
  hint("更新资料不改变已确认的目标。")
  btn("保存资料",true){db.put("profile",form.copy());done()}
 }
 "热量预算"->{
  segment(listOf("固定","动态"),if(form.optBoolean("dynamic"))1 else 0){form.put("dynamic",it==1);stamp++}
  surface{title("每日基础目标　${db.a("goals").num(0).pretty()} 千卡")
   Text("动态预算仅计算今日活动消耗与过去 14 天同一时段平均值的差额。")
   hint("需在健康数据中读取活动能量。少于 5 个可比较日或数据过期时使用基础目标。")
   action("健康数据","heart"){settingsParent="设置";show("健康数据")}
   btn("保存",true){prefs().edit().putBoolean("dynamic",form.optBoolean("dynamic")).apply();show(origin)}
  }
 }
 "数据管理"->{
  surface(0,0){
   item("导出 JSON 备份","copy"){dump(false)};divider(58)
   item("备份并包含餐照","camera"){dump(false,true)};divider(58)
   item("导出饮食 CSV","trend"){dump(true)};divider(58)
   item("导入安卓或 iOS v1 备份","refresh"){safe{restore.launch(arrayOf("*/*"))}}
  }
  hint("备份未加密，密钥、系统健康数据和纠错记忆不导出。")
  hint("食练手记 · 1.5.16.1 个人版\n营养数据来自 USDA、中国食物成分表、麦当劳中国及 FatSecret 中国。动作参考 Free Exercise DB。")
 }
 }
}

fun MainActivity.summary(d:String)="摄入热量、蛋白质、碳水、脂肪 "+(0..3).map{sum(d,it).f()}+" 目标 "+db.a("goals")
