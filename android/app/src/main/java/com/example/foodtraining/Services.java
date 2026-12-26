package com.example.foodtraining;
import android.app.*;
import android.os.*;
import android.view.*;
import android.content.*;
import android.webkit.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

public abstract class Services extends androidx.activity.ComponentActivity {
 public abstract void answer(String text,String raw);
  SharedPreferences prefs(){return getSharedPreferences("journal",0);}
 Key secret() throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias("food")){
   KeyGenerator kg=KeyGenerator.getInstance("AES","AndroidKeyStore");
   kg.init(new KeyGenParameterSpec.Builder(
       "food", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
       .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
       .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
       .build());
   kg.generateKey();
  }
  return ks.getKey("food",null);
 }
  public boolean key(String service,String value){
   try{
    if(value.isEmpty())return prefs().edit().remove(service).commit();
    Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(1,secret());
    return prefs().edit().putString(service,Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(value.getBytes("UTF-8")),2)).commit();
   }catch(Exception e){return false;}
  }
  public boolean ready(String service){return prefs().contains(service);}
  public void ask(String service,String model,String prompt,String photo){
   new Thread(()->{
    String res; String raw="";
    try{
     String[] parts=prefs().getString(service,"").split("[.]");
     Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(2,secret(),new GCMParameterSpec(128,Base64.decode(parts[0],2)));
     String token=new String(c.doFinal(Base64.decode(parts[1],2)),"UTF-8");
     boolean open=service.equals("OpenAI");
     HttpURLConnection h=(HttpURLConnection)new URL(open?"https://api.openai.com/v1/responses":"https://open.bigmodel.cn/api/paas/v4/chat/completions").openConnection();
     h.setInstanceFollowRedirects(false);h.setConnectTimeout(15000);h.setReadTimeout(65000);h.setDoOutput(true);h.setRequestMethod("POST");
     h.setRequestProperty("Content-Type","application/json");h.setRequestProperty("Authorization","Bearer "+token);
     JSONArray content=new JSONArray().put(new JSONObject().put("type",open?"input_text":"text").put("text",prompt));
     if(!photo.isEmpty())content.put(new JSONObject().put("type",open?"input_image":"image_url").put("image_url",open?photo:new JSONObject().put("url",photo)));
     JSONObject req=new JSONObject().put("model",model).put(open?"input":"messages",new JSONArray().put(new JSONObject().put("role","user").put("content",content)));
     if(open)req.put("store",false);
     try(OutputStream out=h.getOutputStream()){out.write(req.toString().getBytes("UTF-8"));}
     if(h.getResponseCode()!=200)res="请求失败 · HTTP "+h.getResponseCode();
     else{
      StringBuilder buf=new StringBuilder();
      try(BufferedReader in=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){String l;while((l=in.readLine())!=null)buf.append(l);}
      raw=buf.toString();JSONObject obj=new JSONObject(buf.toString());
      if(!open)res=obj.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
      else{JSONArray a=obj.getJSONArray("output");res="未返回内容";for(int i=0;i<a.length();i++)if("message".equals(a.getJSONObject(i).optString("type")))res=a.getJSONObject(i).getJSONArray("content").getJSONObject(0).getString("text");}
     }
    }catch(Exception e){res="请求未完成，请检查网络、密钥与模型";}
    String result=res,body=raw;runOnUiThread(()->answer(result,body));
   }).start();
  }
 }
