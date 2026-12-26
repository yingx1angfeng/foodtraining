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


import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke

// Only the values column, ordered as energy, protein, fat, carbohydrate.
object LabelDigits {
 data class Mask(val w:Int,val h:Int,val ink:BooleanArray){
  operator fun get(x:Int,y:Int)=ink[y*w+x]
  fun runs(vertical:Boolean,tol:Int=0):List<IntRange>{
   val out=mutableListOf<IntRange>();var start=-1
   for(i in 0..(if(vertical)w else h)){
    val filled=if(vertical)i<w&&(0 until h).count{this[i,it]}>tol else i<h&&(0 until w).count{this[it,i]}>tol
    if(filled&&start<0)start=i
    if(!filled&&start>=0){out+=start until i;start=-1}
   };return out
  }
  fun cut(x:IntRange,y:IntRange):Mask{
   val width=x.last-x.first+1;val height=y.last-y.first+1
   return Mask(width,height,BooleanArray(width*height){this[x.first+it%width,y.first+it/width]})
  }
  fun trim():Mask{
   val xs=runs(true);val ys=runs(false)
   return cut(xs.first().first..xs.last().last,ys.first().first..ys.last().last)
  }
  fun vector()=BooleanArray(16*24){this[(it%16+.5).times(w/16.0).toInt(),(it/16+.5).times(h/24.0).toInt()]}
 }
 fun mask(b:Bitmap):Mask{
  val pixels=IntArray(b.width*b.height);b.getPixels(pixels,0,b.width,0,0,b.width,b.height)
  val light=pixels.map{((it shr 16 and 255)+2*(it shr 8 and 255)+(it and 255))/4}
  val threshold=light.average()*.72+light.min()*.28
  return Mask(b.width,b.height,BooleanArray(pixels.size){light[it]<threshold})
 }
 val templates by lazy{
  listOf("sans-serif","sans-serif-condensed","serif","monospace").flatMap{face->(0..1).flatMap{style->(0..9).map{digit->
   val b=Bitmap.createBitmap(68,80,Bitmap.Config.ARGB_8888);b.eraseColor(-1)
   android.graphics.Canvas(b).drawText(digit.toString(),4f,64f,Paint(1).apply{textSize=60f;typeface=Typeface.create(face,style)})
   digit to mask(b).trim().vector()
  }}}
 }
 fun read(b:Bitmap):List<String>{
  val src=mask(b)
  val rows=src.runs(false,max(0,b.width/100)).filter{it.count()>=max(6,b.height/18)}
  require(rows.size==4)
  return rows.map{r->
   val row=src.cut(0 until b.width,r)
   val value=buildString{
    for(x in row.runs(true)){
     val m=row.cut(x,0 until row.h).trim()
     if(m.h<row.h*.4){if(m.w>=2)append('.');continue}
     require(m.w<=row.h)
     if(m.w<row.h*.24){append('1');continue}
     val v=m.vector()
     val (digit,err)=templates.map{(d,t)->d to t.indices.count{t[it]!=v[it]}}.minBy{it.second}
     require(err<98);append(digit)
    }
   }
   require(value.toDouble() in 0.0..5000.0);value
  }
 }
}
@Composable fun MainActivity.labelCrop(){
 val b=labelBitmap?:return
 var first by remember{mutableStateOf<Offset?>(null)}
 var second by remember{mutableStateOf<Offset?>(null)}
 hint("依次点数字列左上角和右下角，只框住能量、蛋白质、脂肪、碳水四行数字。不要框入单位、表格线或百分比。")
 Box(Modifier.fillMaxWidth().aspectRatio(b.width.toFloat()/b.height).pointerInput(b){detectTapGestures{
  val p=Offset(it.x/size.width,it.y/size.height)
  if(first==null||second!=null){first=p;second=null}else second=p
 }}){
  Image(b.asImageBitmap(),"标签",Modifier.fillMaxSize())
  Canvas(Modifier.matchParentSize()){
   val a=first;val c=second
   if(a!=null)drawCircle(Color.Red,8f,Offset(a.x*size.width,a.y*size.height))
   if(a!=null&&c!=null)drawRect(Color.Red,Offset(min(a.x,c.x)*size.width,min(a.y,c.y)*size.height),Size(abs(c.x-a.x)*size.width,abs(c.y-a.y)*size.height),style=Stroke(width=4f))
  }
 }
 if(second!=null)strip{listOf("千焦","千卡").forEach{unit->btn("读取 · $unit",true){
  try{
   val a=first!!;val c=second!!
   val x=(min(a.x,c.x)*b.width).toInt();val y=(min(a.y,c.y)*b.height).toInt()
   val area=Bitmap.createBitmap(b,x,y,(abs(a.x-c.x)*b.width).toInt(),(abs(a.y-c.y)*b.height).toInt())
   val v=LabelDigits.read(area)
   form.put("label","每100克 能量 ${v[0]} $unit 蛋白质 ${v[1]} g 脂肪 ${v[2]} g 碳水 ${v[3]} g")
   labelBitmap=null;stamp++;toast("请逐项核对数字、单位和计量基准")
  }catch(e:Exception){toast("未能分离四行数值，请重新框选或粘贴标签文字")}
 }}}
}
