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


fun MainActivity.checkImport(src:J):J{
 val b=if(src.optInt("version")==1)fromApple(src) else src
 require(b.s("v")=="ft1"&&b.s("provider") in listOf("智谱","OpenAI"))
 require(b.a("goals").length()==4)
 fun food(f:A){
  require(f.getString(1) in listOf("份","克","毫升")&&f.getString(0).isNotBlank())
  for(i in 2..5)require(f.getDouble(i) in 0.0..100000.0)
  require(f.length()>=8)
 }
 b.a("mine").foods().forEach{food(it)}
 b.a("meals").all().forEach{m->
  LocalDate.parse(m.getString("d"));LocalTime.parse(m.getString("time"))
  require(m.getInt("type") in 0..3&&m.s("id").isNotBlank())
  m.a("food").foods().forEach{food(it);require(it.getDouble(8) in 0.0..100000.0)}
 }
 b.a("plans").all().forEach{it.a("moves").strings()}
 (b.a("sessions").all()+listOfNotNull(b.optJSONObject("live"))).forEach{it.a("moves").all().forEach{m->m.a("sets").foods().forEach{r->require(r.length()==2)}}}
 b.optJSONObject("live")?.getLong("start")
 return b
}
fun MainActivity.fromApple(b:J):J{
 val x=db.copy()
 fun date(j:J,k:String)=Instant.ofEpochSecond(j.getDouble(k).toLong()+978307200L).atZone(ZoneId.systemDefault())
 val full=b.a("completeDays").strings()
 for(m in b.getJSONArray("meals").all()){
  if(x.a("meals").all().any{it.s("id")==m.s("id")})continue
  val dt=date(m,"date");val d=dt.toLocalDate().toString()
  val foods=m.getJSONArray("portions").all().map{p->
   val v=p.getJSONObject("values");val unit=mapOf("每 100 克" to "克","每 100 毫升" to "毫升","每份" to "份").getValue(p.s("basis"))
   A().put(p.s("name")).put(unit).put(v.getDouble("energyKcal")).put(v.getDouble("protein")).put(v.getDouble("carbs")).put(v.getDouble("fat")).put("iOS").put("").put(p.getDouble("amount"))
  }
  val item=J().put("id",m.s("id")).put("d",d).put("time",dt.toLocalTime().toString().take(5)).put("type",names.indexOf(m.s("slot"))).put("draft",!m.optBoolean("confirmed")).put("note",m.s("note")).put("food",A(foods))
  if(!m.isNull("photo"))item.put("photo","data:image/jpeg;base64,"+m.s("photo"))
  x.a("meals").put(item)
  if(m.optBoolean("confirmed"))x.o("days").put(d,d in full&&todayMeals(d).isEmpty())
 }
 for(p in b.a("plans").all())for(d in p.o("program").a("days").all()){
  if(x.a("plans").all().any{it.s("id")==d.s("id")})continue
  val ex=d.a("moves").all()
  x.a("plans").put(J().put("id",d.s("id")).put("title",p.o("program").s("title")+" · "+d.s("name")).put("moves",A(ex.map{moves.optString(it.s("exerciseID"),it.s("exerciseID"))})).put("goals",A(ex.map{prescription(it)})))
 }
 for(s in b.a("sessions").all()){
  if(s.isNull("end")||x.a("sessions").all().any{it.s("id")==s.s("id")})continue
  val ms=s.a("blocks").all().map{m->val id=m.o("goal").s("exerciseID");J().put("n",moves.optString(id,id)).put("sets",A(m.a("entries").all().map{A().put(it.getDouble("weight")).put(it.getInt("reps"))}))}
  x.a("sessions").put(J().put("title",s.s("title")).put("id",s.s("id")).put("d",date(s,"start").toLocalDate().toString()).put("minutes",s.optLong("seconds")/60).put("moves",A(ms)))
 }
 return x.put("iosImport",true)
}
fun MainActivity.merge(b:J,profile:Boolean){
 val merged=db.copy()
 for(k in listOf("meals","plans","sessions")){
  val a=merged.a(k);for(x in b.a(k).all()){
   if(a.all().any{if(x.s("id").isBlank())it.toString()==x.toString() else it.s("id")==x.s("id")})continue
   if(k=="meals"&&!x.optBoolean("draft"))merged.o("days").put(x.s("d"),todayMeals(x.s("d")).isEmpty()&&b.o("days").optBoolean(x.s("d")))
   a.put(x)
  }
 }
 for(k in listOf("weights","m5","m6","m7","m8","m9"))b.o(k).keys().forEach{if(!merged.o(k).has(it))merged.o(k).put(it,b.o(k)[it])}
 for(k in listOf("fav","mine"))b.a(k).strings().forEachIndexed{i,s->if(s !in merged.a(k).strings())merged.a(k).put(b.a(k)[i])}
 if(!merged.has("live")&&b.has("live"))merged.put("live",b["live"])
 if(profile)for(k in listOf("goals","target","profile","provider","models"))if(b.has(k))merged.put(k,b[k])
 db=merged;if(save()){incoming=J();show();toast("合并完成")}
}
fun MainActivity.dump(csv:Boolean,pics:Boolean=false){
 output=if(csv)buildString{
  append("\uFEFF日期,时间,餐别,食物,数量,单位,千卡,蛋白质,碳水,脂肪,来源,完整日\r\n")
  db.a("meals").all().filterNot{it.optBoolean("draft")}.forEach{m->m.a("food").foods().forEach{f->
   val cells=listOf(m.s("d"),m.s("time"),names[m.getInt("type")],f[0],f[8],f[1])+(2..5).map{(f.num(it)*f.qty()/f.base()).f()}+listOf(f[6],db.o("days").optBoolean(m.s("d")))
   append(cells.joinToString(","){val s=it.toString().trim().replace("\"","\"\"");"\""+(if(s.firstOrNull() in listOf('=','+','-','@'))"'" else "")+s+"\""}+"\r\n")
  }}
 }else db.copy().apply{remove("memory");remove("share");if(!pics)a("meals").all().forEach{it.remove("photo")}}.toString()
 export.launch("食练手记-$day."+(if(csv)"csv" else "json"))
}
