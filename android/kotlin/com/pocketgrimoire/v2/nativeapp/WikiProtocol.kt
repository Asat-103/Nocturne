package com.pocketgrimoire.v2.nativeapp

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import com.pocketgrimoire.v2.nativeapp.WikiClient.*
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.ORIGIN
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.API
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.MAX_RESULTS
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.MAX_BYTES

/** Exact public HTTPS endpoint policy, bounded read-only transport and search response. */
internal object WikiProtocol {
 @JvmStatic fun title(value:String?):String?{
  if(value==null)return null
  val s=value.replace('_',' ').trim{it<=' '}.replace(Regex(" +")," ")
  if(s.isEmpty()||s.length>160||s.any{it in ":/\\?#%<>"}||s=="."||s==".."||s.any{Character.isISOControl(it)})return null
  return s
 }
 @JvmStatic fun query(value:String?):String{if(value==null)return "";val s=value.trim{it<=' '}.take(160);return if(s.any{Character.isISOControl(it)})"" else s}
 @JvmStatic fun enc(value:String)=try{URLEncoder.encode(value,"UTF-8").replace("+","%20")}catch(e:Exception){throw IllegalStateException(e)}
 @JvmStatic fun original(value:String?):String=title(value)?.let{ORIGIN+"/"+enc(it.replace(' ','_'))}?:ORIGIN+"/Main_Page"
 @JvmStatic fun articleUrl(value:String?):String{val t=title(value)?:throw IllegalArgumentException("Invalid article title");return API+"?action=parse&page="+enc(t)+"&prop=text%7Csections%7Crevid%7Cdisplaytitle&redirects=1&format=json&formatversion=2"}
 @JvmStatic fun searchUrl(value:String?):String{val q=query(value);if(q.isEmpty())throw IllegalArgumentException("Empty search");return API+"?action=query&list=search&srsearch="+enc(q)+"&srnamespace=0&srlimit="+MAX_RESULTS+"&srprop=&format=json&formatversion=2"}
 @JvmStatic fun titleFromHref(href:String?):String?{
  if(href==null||href.trim{it<=' '}.isEmpty()||href.startsWith("#")||href.startsWith("//"))return null
  return try{
   val u=URI.create(href.trim{it<=' '})
   if(u.isAbsolute){if(u.scheme!="https"||!u.host.equals("wiki.bloodontheclocktower.com",ignoreCase=true)||u.userInfo!=null||(u.port!=-1&&u.port!=443))return null}
   else if(u.rawAuthority!=null)return null
   if(u.rawQuery!=null)return null
   val path=u.path?:return null
   val p=when{path.startsWith("./")->path.substring(2);path.startsWith("/")->path.substring(1);else->return null}
   if(p.equals("api.php",true)||p.equals("index.php",true)||p.equals("robots.txt",true)||p.contains('/'))return null
   title(p)
  }catch(_:Exception){null}
 }
 @JvmStatic fun allowedApiAddress(address:String?):Boolean{
  return try{
   val u=URI.create(address);val raw=u.rawQuery
   if(u.scheme!="https"||u.host!="wiki.bloodontheclocktower.com"||u.userInfo!=null||u.port!=-1||u.path!="/api.php"||u.fragment!=null||raw==null||raw.length>2400)return false
   val p=HashMap<String,String>()
   for(pair in raw.split('&')){val i=pair.indexOf('=');if(i<=0)return false;val k=URLDecoder.decode(pair.substring(0,i),"UTF-8");val v=URLDecoder.decode(pair.substring(i+1),"UTF-8");if(p.put(k,v)!=null)return false}
   when{p["action"]=="parse"->title(p["page"])!=null&&address==articleUrl(p["page"]);p["action"]=="query"&&p["list"]=="search"->query(p["srsearch"]).isNotEmpty()&&address==searchUrl(p["srsearch"]);else->false}
  }catch(_:Exception){false}
 }
 @JvmStatic @Throws(Exception::class) fun request(address:String):JSONObject{
  if(!allowedApiAddress(address))throw IOException("Invalid wiki endpoint")
  val c=URL(address).openConnection() as HttpURLConnection
  c.instanceFollowRedirects=false;c.connectTimeout=8000;c.readTimeout=10000;c.requestMethod="GET";c.useCaches=false
  c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","Nocturne/8.5.3 (personal, interactive Wiki reader)");c.setRequestProperty("Cookie","")
  try{
   if(c.responseCode!=200)throw IOException("Wiki unavailable")
   val type=c.contentType;if(type==null||!type.lowercase(Locale.ROOT).startsWith("application/json"))throw IOException("Unexpected Wiki response")
   if(c.contentLength>MAX_BYTES)throw IOException("Wiki page is too large")
   val out=ByteArrayOutputStream()
   c.inputStream.use{input->val bytes=ByteArray(8192);while(true){val n=input.read(bytes);if(n==-1)break;if(Thread.currentThread().isInterrupted)throw InterruptedIOException();if(out.size()+n>MAX_BYTES)throw IOException("Wiki page is too large");out.write(bytes,0,n)}}
   val reply=JSONObject(out.toString("UTF-8"));if(reply.has("error")||reply.has("errors"))throw IOException("Wiki rejected request");return reply
  }finally{c.disconnect()}
 }
 @JvmStatic @Throws(Exception::class) fun parseSearch(json:JSONObject?):List<Result>{
  if(json==null||json.has("error")||json.has("errors"))throw IOException("Search unavailable")
  val a=json.optJSONObject("query")?.optJSONArray("search")?:throw IOException("Unexpected search response")
  val out=ArrayList<Result>();val seen=HashSet<String>()
  for(i in 0 until a.length()){if(out.size>=MAX_RESULTS)break;val row=a.optJSONObject(i)?:continue;if(row.optInt("ns",-1)!=0)continue;val t=title(row.optString("title"));if(t!=null&&seen.add(t))out.add(Result(t))}
  return Collections.unmodifiableList(out)
 }
}
