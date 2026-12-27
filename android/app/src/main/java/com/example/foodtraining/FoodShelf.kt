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

fun MainActivity.selectedFoods():List<A> = basket.map{(key,count)->
 val f=A(key)
 f.put(8,(if(f.qty()>0)f.qty() else f.base())*count)
}
@Composable fun MainActivity.foodShelf(){
 val reviewing=page=="已选食物"
 if(!reviewing){
  input("搜索名称或简称",search){search=it}
  strip{listOf("全部","最近","收藏","我的","日常","麦当劳","肯德基").forEach{btn(it,group==it){group=it}}}
 }
 val fav=db.a("fav")
 val recent=db.a("meals").all().filterNot{it.optBoolean("draft")}.sortedByDescending{it.s("d")+it.s("time")}.flatMap{it.a("food").foods()}.map{it.getString(0)}.distinct().take(12)
 val all=if(reviewing)basket.keys.map{A(it)}else (db.a("mine").foods()+menu.foods()).sortedBy{f->
  val rank=recent.indexOf(f.getString(0));if(rank>=0)rank else if(f[0] in fav.strings())20 else 30
 }.filter{f->(group=="全部"||f.getString(6).contains(group)||group=="收藏"&&f[0] in fav.strings()||group=="最近"&&f[0] in recent)&&search.split(" ").all{f.toString().contains(it,true)}}
 if(all.isEmpty())surface{hint(if(reviewing)"尚未选择食物" else "没有找到食物，试试其他关键词。")}
 else surface(0,0){
  all.forEachIndexed{index,f->
   val id=f.toString()
   val count=basket[id]?:0
   val mark=fav.strings().indexOf(f[0])
   val qty=if(f.qty()>0)f.qty()else f.base()
   fun add(){basket[id]=count+1}
   Row(Modifier.fillMaxWidth().padding(11.dp,8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
    Box(Modifier.size(28.dp).clickable{if(mark<0)fav.put(f[0])else fav.remove(mark);save()},contentAlignment=Alignment.Center){symbol("star",if(mark<0)muted.copy(.32f)else Color(0xffff9024),18,"切换收藏")}
    Column(Modifier.weight(1f).clickable{add()}.padding(vertical=4.dp)){
     Text(f.getString(0),fontSize=16.sp,fontWeight=regular)
     hint("${(qty*f.num(2)/f.base()).pretty()} 千卡 / ${qty.f()} ${f[1]}")
     hint("蛋白质 ${(qty*f.num(3)/f.base()).f()} 克 · ${f[6]}")
     if(f[6]=="我的")Text("删除自定义食物",Modifier.clickable{confirm("移除自定义食物？"){
      val a=db.a("mine");val i=a.foods().indexOfFirst{it.toString()==id};if(i>=0)a.remove(i);basket.remove(id);save()
     }},color=green,fontSize=12.sp)
    }
    if(count>0){
     Box(Modifier.size(31.dp).round().background(soft).clickable{if(count==1)basket.remove(id)else basket[id]=count-1},contentAlignment=Alignment.Center){Text("−",color=accent,fontSize=20.sp)}
     Text(count.toString(),fontWeight=semi)
    }
    Box(Modifier.size(32.dp).round().background(green.copy(.12f)).clickable{add()},contentAlignment=Alignment.Center){symbol("plus",green,18,"增加"+f.getString(0))}
   }
   if(index<all.lastIndex)divider(45)
  }
 }
}
@Composable fun MainActivity.cartFooter(){
 val total=A(selectedFoods()).total()
 Row(Modifier.fillMaxWidth().background(panel).padding(16.dp,10.dp),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f).clickable{show(if(page=="已选食物")"食物库" else "已选食物")}){
   Text(if(page=="已选食物")"继续选择" else "已选 ${basket.values.sum()} 份  ›",color=accent,fontWeight=semi)
   hint("共 ${total.pretty()} 千卡")
  }
  btn("加入这餐",true){if(basket.isEmpty())toast("请先选择食物")else{selectedFoods().forEach{draft.a("food").put(it)};basket.clear();show("记餐")}}
 }
}
