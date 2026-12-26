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


class Privacy:android.app.Activity(){
 override fun onCreate(b:Bundle?){super.onCreate(b);setContentView(android.widget.TextView(this).apply{
  textSize=18f;setPadding(48,120,48,40);text="食练手记 · 健康数据说明\n\n按你的选择读取体重、体脂率、身高或去脂体重，用于本机趋势展示。系统测量值仅在当前会话保留，不进入备份。仅在你开启对应 AI 服务的分享并确认请求时，才会附加近七天体重均值与统计摘要。可通过系统健康数据设置撤销权限。"
 })}
}
@Composable fun MainActivity.content(){
 if(page.isEmpty()){
  when(tab){0->home();1->gym();2->trends();else->settings()}
 }else when(page){
  "设置"->settings()
  "主题配色"->themes()
  "个人资料","热量与减重目标","营养素目标","饮食偏好与忌口","热量预算","AI 服务","数据管理"->editSettings()
  "减脂周报"->weekly()
  "动作库"->exercises()
  "记餐"->editor()
  "食物库","已选食物"->foodShelf()
  "填写食物","核对 AI","下一餐","复用餐食","识别标签"->foodPages()
  "计划","记录组","生成计划","添加动作"->gym()
  "测量"->trends()
  "AI 返回"->{
   var full by remember{mutableStateOf(false)}
   strip{btn("模型原文",!full){full=false};btn("响应 JSON",full){full=true}}
   val t=if(full)raw else response
   androidx.compose.foundation.text.selection.SelectionContainer{Text(t)}
   btn("复制本页"){getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("AI",t));toast("已复制")}
  }
  "目标估算"->estimate()
  "恢复预览"->{
   var replace by remember{mutableStateOf(false)}
   tile{
    if(incoming.optBoolean("iosImport"))hint("iOS v1 转换后总量，含现有数据。仅导入餐食、计划和已结束的训练。")
    Text("${incoming.a("meals").length()} 餐 · ${incoming.a("plans").length()} 个计划 · ${incoming.a("sessions").length()} 次训练")
    hint("相同编号优先保留本机记录，已有进行中的训练不会被覆盖。")
    if(!incoming.optBoolean("iosImport"))btn(if(replace)"✓ 同时覆盖资料、目标与模型" else "保留本机资料与模型"){replace=!replace}
    btn("确认合并",true){safe{merge(incoming,replace)}}
   }
  }
  "份量记忆"->{
   val mem=db.o("memory")
   mem.keys().asSequence().toList().reversed().forEach{n->tile{Text(n.drop(1)+" · "+mem.s(n));btn("移除"){mem.remove(n);save()}}}
   btn("清空"){confirm("删除所有份量记忆？"){db.put("memory",J());save()}}
  }
  "健康数据"->{
   hint("Android 14 及以上可从 Health Connect 逐项读取。测量只保留在本次会话，系统可能限制历史范围。")
   permissions.forEach{(i,k)->tile{
    title(metrics[i]);val map=health.o("$i")
    strip{btn("授权并读取",true){if(android.os.Build.VERSION.SDK_INT>=34)safe{requested=i;requestHealth.launch("android.permission.health.READ_$k")}else toast("系统版本不支持，可手动记录")}
     btn("清除显示"){health.remove("$i");stamp++}}
    map.keys().asSequence().sortedDescending().take(30).forEach{Text(it+"　"+map.getDouble(it).f()+units[i])}
   }}
  }
 }
}
@Composable fun MainActivity.estimate(){
 tile{
  field(form,"age","年龄 19–78");field(form,"h","身高 cm");field(form,"w","体重 kg")
  strip{listOf("男","女").forEach{n->btn(n,n==form.s("sex")){form.put("sex",n);stamp++}}}
  strip{listOf("久坐","轻量","中等","高活动").forEachIndexed{i,n->btn(n,form.optInt("activity")==i){form.put("activity",i);stamp++}}}
  strip{listOf("维持","温和减脂").forEachIndexed{i,n->btn(n,form.optInt("goal")==i){form.put("goal",i);stamp++}}}
  field(form,"pref","饮食偏好、忌口")
  btn("计算并预览",true){safe{
   val age=form.s("age").toInt();val h=form.number("h");val w=form.number("w");val sex=form.s("sex")
   require(age in 19..78&&h in 100.0..240.0&&w in 30.0..300.0&&sex in listOf("男","女"))
   val bmi=w/(h/100).pow(2);val cut=form.optInt("goal")==1
   require(!cut||bmi>=18.5)
   val base=10*w+6.25*h-5*age+(if(sex=="男")5 else -161)
   val factor=listOf(1.2,1.375,1.55,1.725)[form.optInt("activity")]
   val cal=round(base*factor*(if(cut)0.9 else 1.0)/10)*10
   val protein=round(w*1.4)
   val goals=A(listOf(cal,protein,round((cal*.75-protein*4)*2.5)/10,round(cal*.25/9*10)/10))
   require(goals.num(2)>0)
   confirm("BMI ${bmi.f()} · 静息 ${base.f()} × $factor = 维持 ${(base*factor).f()} kcal\n估算目标 $cal kcal，蛋白质 $protein g，碳水 ${goals[2]} g，脂肪 ${goals[3]} g。确认后保存，可手动调整。"){
    db.put("profile",form.copy()).put("goals",goals).put("autoMacro",true);save();show()
   }
  }}
 }
}
