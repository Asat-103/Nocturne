package com.pocketgrimoire.v2.nativeapp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Proxy
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** Exact public Homebrew schema and origin boundary. No private game fields,
 * arbitrary remote artwork, hidden transport data or executable markup. */
internal object HomebrewDefinitionPolicy {
    private const val MAX_JSON=1_000_000
    private const val MAX_IMPORT=250
    private val TEAMS=hashSetOf("townsfolk","outsider","minion","demon","traveller","fabled","loric","other")
    private val STRINGS=listOf("id","name","team","edition","ability","flavor","firstNightReminder","otherNightReminder")
    private val STRING_ARRAYS=listOf("reminders","remindersGlobal","globalReminders")
    private val ID=Regex("[A-Za-z0-9_:-]{1,120}")
    private val PAGE=Regex("/c/[A-Za-z0-9_-]{1,100}/[A-Za-z0-9_-]{1,160}/?")
    private val EXPORT=Regex("/(?:c/[A-Za-z0-9_-]{1,100}/[A-Za-z0-9_-]{1,160}|collection/[A-Za-z0-9_-]{1,160}|s/[A-Za-z0-9_-]{1,160})/?")
    private val ART=Regex("/assets/(?:art/)?[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)")
    private val VERSION=Regex("[?]v=[A-Za-z0-9_-]{1,64}$")
    private val SPACE=Regex("\\s+")
    @JvmStatic fun cleanLabel(s:String?,max:Int)=s.orEmpty().trim{it<=' '}.replace('\n',' ').replace('\r',' ').take(max)
    private fun required(o:JSONObject,key:String,max:Int):String {
        val x=o.opt(key)
        require(x is String&&x.trim{it<=' '}.isNotEmpty()&&x.length<=max){"Missing or invalid $key"}
        return x
    }
    private fun validId(id:String?)=id!=null&&id!="_meta"&&ID.matches(id)
    @JvmStatic @Throws(JSONException::class) fun sanitize(raw:JSONObject):JSONObject{
        val out=JSONObject()
        val id=required(raw,"id",120);required(raw,"name",240);val team=required(raw,"team",32);required(raw,"ability",12000)
        require(validId(id)&&team in TEAMS){"Invalid character ID or team"}
        for(key in STRINGS)if(raw.has(key)){
            val v=raw.opt(key)
            if(v===JSONObject.NULL&&key in listOf("firstNightReminder","otherNightReminder","flavor"))out.put(key,JSONObject.NULL)
            else if(v is String&&v.length<=12000)out.put(key,v)
            else throw IllegalArgumentException("Invalid $key")
        }
        for(key in STRING_ARRAYS)if(raw.has(key)){
            val a=raw.optJSONArray(key)
            require(a!=null&&a.length()<=100){"Invalid $key"}
            val clean=JSONArray()
            for(i in 0 until a.length()){
                val v=a.opt(i);require(v is String&&v.length<=500){"Invalid $key"};clean.put(v)
            }
            out.put(key,clean)
        }
        for(key in listOf("firstNight","otherNight"))if(raw.has(key)){
            val v=raw.opt(key);require(v is Number&&v.toDouble().isFinite()&&v.toDouble() in 0.0..10000.0){"Invalid $key"}
            out.put(key,v)
        }
        if(raw.has("setup")){
            val v=raw.opt("setup");require(v is Boolean){"Invalid setup flag"};out.put("setup",v)
        }
        if(raw.has("image")||raw.has("art")){
            var v=raw.opt("image");if(v==null||v===JSONObject.NULL)v=raw.opt("art")
            when(v){
                is String->{require(v.length<=2048){"Image reference too long"};out.put("image",v)}
                is JSONArray->{
                    require(v.length()<=12){"Too many image references"}
                    val clean=JSONArray()
                    for(i in 0 until v.length()){val x=v.opt(i);require(x is String&&x.length<=2048){"Invalid image reference"};clean.put(x)}
                    out.put("image",clean)
                }
                else->throw IllegalArgumentException("Invalid image reference")
            }
        }
        for(key in listOf("jinxes","special"))if(raw.has(key)){
            val a=raw.optJSONArray(key);require(a!=null&&a.length()<=100){"Invalid $key"}
            val clean=JSONArray()
            for(i in 0 until a.length()){
                val row=a.optJSONObject(i)?:throw IllegalArgumentException("Invalid $key item")
                val x=JSONObject()
                val allowed=if(key=="jinxes")HashSet(listOf("id","reason"))else HashSet(listOf("name","type","time","value","global"))
                for(field in allowed)if(row.has(field)){
                    val v=row.opt(field)
                    if(v is String&&v.length<=12000||v is Boolean||v is Number&&v.toDouble().isFinite())x.put(field,v)
                    else throw IllegalArgumentException("Invalid $key value")
                }
                if(key=="jinxes"&&(!validId(x.optString("id"))||x.optString("reason").isEmpty()))throw IllegalArgumentException("Invalid jinx")
                clean.put(x)
            }
            out.put(key,clean)
        }
        require(out.toString().length<=96_000){"Character definition too large"}
        return out
    }
    @JvmStatic fun storedSource(source:String?):String {
        if(source.isNullOrEmpty()||source.trim{it<=' '}.isEmpty())return ""
        return try{exportUri(source).toString()}catch(_:Exception){""}
    }
    @JvmStatic fun pageUri(input:String?)=checkedUri(input,PAGE)
    @JvmStatic fun exportUri(input:String?)=checkedUri(input,EXPORT)
    @JvmStatic fun artUri(input:String?):URI{
        if(input=="https://menagerie.towerrangers.net/images/nut.png")return URI.create(input)
        var ref=input.orEmpty().trim{it<=' '}
        if(ref.startsWith("art/"))ref="/assets/"+ref
        if(ref.startsWith("/assets/"))ref=HomebrewIndex.ORIGIN+ref
        if(ref.startsWith("assets/"))ref=HomebrewIndex.ORIGIN+"/"+ref
        // Wiki exports use the bare host while its discovery thumbnails use
        // www; accept the same validated path on either public origin.
        val thumbRef=if(ref.startsWith("https://botchomebrew.wiki/assets/thumb/"))
            HomebrewIndex.ORIGIN+ref.substring("https://botchomebrew.wiki".length) else ref
        val original=HomebrewIndex.originalThumb(thumbRef)
        if(original.isNotEmpty())ref=original
        return checkedUri(ref.replaceFirst(VERSION,""),ART)
    }
    private fun checkedUri(input:String?,path:Regex):URI{
        try{
            val uri=URI(input.orEmpty().trim{it<=' '})
            val host=uri.host
            val raw=uri.rawPath
            require(uri.scheme=="https"&&host!=null&&(host.equals("botchomebrew.wiki",true)||host.equals("www.botchomebrew.wiki",true))
                &&uri.rawUserInfo==null&&uri.port==-1&&uri.rawQuery==null&&uri.rawFragment==null&&raw!=null&&!raw.contains("..")&&path.matches(raw)){
                "Use a public Homebrew Wiki character, collection or script link"
            }
            return URI("https",host.lowercase(Locale.ROOT),raw,null)
        }catch(_:URISyntaxException){throw IllegalArgumentException("Invalid Homebrew Wiki link")}
    }
    private fun publicAddress(a:InetAddress):Boolean{
        if(a.isAnyLocalAddress||a.isLoopbackAddress||a.isLinkLocalAddress||a.isSiteLocalAddress||a.isMulticastAddress)return false
        val b=a.address
        if(b.size==16&&(b[0].toInt() and 0xfe)==0xfc)return false
        if(b.size==4){
            val x=b[0].toInt() and 255;val y=b[1].toInt() and 255
            if(x==0||x>=224||x==100&&(y and 0xc0)==64||x==169&&y==254||x==198&&(y==18||y==19))return false
        }
        return true
    }
    @JvmStatic @Throws(IOException::class) fun readBounded(input:InputStream,max:Int):ByteArray{
        val out=ByteArrayOutputStream();val b=ByteArray(8192)
        while(true){val n=input.read(b);if(n==-1)break;if(out.size()+n>max)throw IOException("Response exceeds import limit");out.write(b,0,n)}
        return out.toByteArray()
    }
    @JvmStatic @Throws(IOException::class) fun fetch(uri:URI,limit:Int,artwork:Boolean):ByteArray{
        for(address in InetAddress.getAllByName(uri.host))if(!publicAddress(address))throw IOException("Non-public address rejected")
        val c=uri.toURL().openConnection(Proxy.NO_PROXY) as HttpsURLConnection
        c.instanceFollowRedirects=false;c.connectTimeout=8000;c.readTimeout=8000;c.requestMethod="GET"
        c.setRequestProperty("Accept",if(artwork)"image/png,image/webp,image/jpeg" else "text/html")
        c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("User-Agent","Nocturne private character import")
        try{
            if(c.responseCode!=200)throw IOException("Public page or icon unavailable")
            val mime=c.contentType?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim{it<=' '}.orEmpty()
            if(if(artwork)mime !in listOf("image/png","image/webp","image/jpeg")else mime!="text/html")throw IOException("Unexpected response type")
            if(c.contentLengthLong>limit)throw IOException("Response exceeds import limit")
            return c.inputStream.use{readBounded(it,limit)}
        }finally{c.disconnect()}
    }
    private fun explicitlyHidden(e:Element?):Boolean{
        if(e==null)return false
        val style=e.attr("style").lowercase(Locale.ROOT).replace(SPACE,"")
        return e.hasAttr("hidden")||e.attr("aria-hidden").equals("true",true)||style.contains("display:none")||style.contains("visibility:hidden")
    }
    private fun visibleNode(e:Element?):Boolean{
        var at=e
        while(at!=null){if(explicitlyHidden(at))return false;at=at.parent()}
        return true
    }
    private fun publicJsonBlocks(doc:Document):List<Element>{
        val out=ArrayList<Element>()
        for(code in doc.select("pre.json-body code")){
            val pre=code.closest("pre.json-body")?:continue
            if(explicitlyHidden(code)||!visibleNode(pre.parent()))continue
            if(!explicitlyHidden(pre)){out.add(code);continue}
            val box=pre.closest(".json-box")?:continue
            if(!visibleNode(box))continue
            val control=box.select("button.json-copy").any{visibleNode(it)}||
                doc.select("a#json-download[download],a.json-download[download]").any{visibleNode(it)}
            if(control)out.add(code)
        }
        return out
    }
    class Published(@JvmField val json:String,@JvmField val creator:String,@JvmField val namespace:String,@JvmField val iconCredit:String)
    @JvmStatic fun parsePage(html:String,uri:URI):Published{
        val doc=Jsoup.parse(html,uri.toString());val blocks=publicJsonBlocks(doc)
        require(blocks.size==1){"No single public character JSON export found"}
        val json=blocks[0].wholeText()
        require(json.length<=MAX_JSON){"Character export too large"}
        var creator="";var icon=""
        for(dt in doc.select("dl dt")){
            val dd=dt.nextElementSibling()?:continue;if(dd.tagName()!="dd")continue
            val label=dt.text().trim{it<=' '}.lowercase(Locale.ROOT).replace(":","")
            if(label=="creator"||label=="creators")creator=cleanLabel(dd.text(),240)
            else if(label=="icon from"||label=="icon by")icon=cleanLabel(dd.text(),240)
        }
        return Published(json,creator,uri.path.split('/')[2],icon)
    }
    @JvmStatic fun parseExportPage(html:String,uri:URI?):String{
        require(uri!=null&&exportUri(uri.toString())==uri&&!uri.path.startsWith("/c/")){"Expected a public collection or script page"}
        val doc=Jsoup.parse(html,uri.toString());val blocks=publicJsonBlocks(doc)
        require(blocks.size==1){"No single public JSON export found"}
        val value=blocks[0].wholeText()
        require(value.length<=MAX_JSON){"Export too large"}
        checkDepth(value)
        try{
            val t=JSONTokener(value);val parsed=t.nextValue()
            require(parsed is JSONArray&&t.nextClean()=='\u0000'&&parsed.length()<=MAX_IMPORT){"Expected a bounded public script/collection JSON array"}
        }catch(ex:JSONException){throw IllegalArgumentException("Invalid public export",ex)}
        return value
    }
    @JvmStatic fun checkDepth(input:String){
        var depth=0;var quoted=false;var escaped=false
        for(ch in input){
            if(quoted){
                if(escaped)escaped=false
                else if(ch=='\\')escaped=true
                else if(ch=='"')quoted=false
            }else if(ch=='"')quoted=true
            else if(ch=='{'||ch=='['){depth++;require(depth<=24){"JSON nesting exceeds import limit"}}
            else if(ch=='}'||ch==']')depth--
        }
    }
}
