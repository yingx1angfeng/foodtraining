package com.example.foodtraining
import android.content.pm.PackageManager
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

@Composable fun bubble(text:String="",ic:String="",label:String="",click:()->Unit){
 Box(Modifier.heightIn(min=44.dp).widthIn(min=44.dp).shadow(1.dp,CircleShape).background(panel.copy(.88f),CircleShape).border(.6.dp,rule,CircleShape).round().clickable(onClick=click).padding(horizontal=if(ic=="")15.dp else 9.dp),contentAlignment=Alignment.Center){
  if(ic=="")Text(text,color=green,fontWeight=semi,fontSize=16.sp) else symbol(ic,if(ic=="prev")ink else green,24,label)
 }
}
@Composable fun MainActivity.JournalShell(){
 val update=stamp
 val darkIcons=!night
 SideEffect {
  androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
   isAppearanceLightStatusBars=darkIcons
   isAppearanceLightNavigationBars=darkIcons
  }
 }
 val active=tab==1&&session&&db.has("live")&&page.isEmpty()
 val modal=page.isNotEmpty()
 val heading=when(page){
  ""->when(tab){0->if(day==LocalDate.now())"今日饮食" else "饮食日记";1->if(active)"训练中" else "训练";else->"趋势"}
  "记餐"->if(db.a("meals").all().any{it.s("id")==draft.s("id")})"编辑餐食" else "记录餐食"
  "食物库"->"常用食物"
  "份量记忆"->"份量纠错记录"
  else->page
 }
 BackHandler(modal||tab!=0||busy||loadingPhoto){leave()}
 Box(Modifier.fillMaxSize().background(paper).systemBarsPadding().imePadding()){
  Column(Modifier.fillMaxSize()){
   Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal=16.dp)){
    Box(Modifier.align(Alignment.CenterStart)){
     when{
      page=="记餐"->bubble("取消"){leave()}
      active||modal->bubble(ic="prev",label="返回"){leave()}
      tab==2->bubble("健康数据"){settingsParent="";show("健康数据")}
     }
    }
    Text(heading,Modifier.align(Alignment.Center),fontWeight=semi,fontSize=21.sp,color=ink)
    Box(Modifier.align(Alignment.CenterEnd)){
     when{
      page=="食物库"->bubble("新建"){portion(A().put("").put("克"))}
      page=="设置"->bubble("完成"){show()}
      !modal&&tab==0->bubble(ic="gear",label="设置"){show("设置")}
      !modal&&tab==1&&!active->bubble("动作库"){replacement=-2;form=J();show("动作库")}
      !modal&&tab==2->bubble(ic="refresh",label="刷新健康数据"){
       if(android.os.Build.VERSION.SDK_INT>=34)permissions.forEach{(i,k)->if(checkSelfPermission("android.permission.health.READ_$k") == PackageManager.PERMISSION_GRANTED)safe{SystemHealth.read(this@JournalShell,i)}}
       day=LocalDate.now();stamp++
      }
     }
    }
   }
   if(busy||loadingPhoto)LinearProgressIndicator(Modifier.fillMaxWidth())
   if(loadingPhoto)hint("正在读取照片…")
   if(active)key(update){liveHeader(db.getJSONObject("live"))}
   if(!modal&&tab==2)Box(Modifier.padding(horizontal=16.dp,vertical=10.dp)){segment(listOf("总览","饮食","身体","活动"),trendsTab){trendsTab=it;metric=if(it==2)4 else 0}}
   key(tab,page,active,trendsTab){
    val scroll=rememberScrollState()
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=if(!modal&&tab==0)20.dp else 16.dp,vertical=if(!modal&&tab==0)4.dp else if(page=="设置"||page=="记餐")14.dp else 16.dp),verticalArrangement=Arrangement.spacedBy(if(page=="记餐")14.dp else 12.dp)){
     key(update){content()}
     if(busy)hint("正在处理 AI 请求…")
     Spacer(Modifier.height(if(!modal)3.dp else 14.dp))
    }
   }
   if(page=="记餐")key(update){mealFooter()}
   if(page=="食物库"||page=="已选食物")cartFooter()
   if(!modal){
    NavigationBar(containerColor = panel, contentColor = ink, tonalElevation = 0.dp) {
     listOf("饮食", "训练", "趋势").forEachIndexed { index, label ->
      val selected = tab == index
      NavigationBarItem(
       selected = selected,
       onClick = { tab = index },
       icon = { symbol(listOf("meal", "gym", "trend")[index], if (selected) accent else muted, 24) },
       label = { Text(label) },
       colors = NavigationBarItemDefaults.colors(
        selectedTextColor = accent,
        unselectedTextColor = muted,
        indicatorColor = accent.copy(alpha = .14f),
       ),
      )
     }
    }
   }
  }
 }
}
