package com.pocketgrimoire.v2.nativeapp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Collections
import java.util.Locale
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/** Passive, version-specific public script details; no markup execution. */
class BotcPublicDetails private constructor(@JvmField val notes:String,entries:List<Comment>){
    class Comment(author:String?,@JvmField val body:String,depth:Int){
        @JvmField val author=author.orEmpty().trim{it<=' '}
        @JvmField val depth=depth.coerceIn(0,3)
    }
    @JvmField val entries:List<Comment> = Collections.unmodifiableList(ArrayList(entries))
    @JvmField val comments:List<String> = Collections.unmodifiableList(entries.map{it.body})

    companion object{
        private const val MAX_BYTES=1_500_000
        private const val MAX_NOTES=20_000
        private const val MAX_COMMENT=10_000
        private const val MAX_COMMENTS=200
        private val versionPattern=Regex("[A-Za-z0-9._-]{1,64}")
        private val pathPattern=Regex("/script/[1-9][0-9]*/[A-Za-z0-9._-]+")
        private val cache=object:LinkedHashMap<String,BotcPublicDetails>(24,.75f,true){
            override fun removeEldestEntry(e:MutableMap.MutableEntry<String,BotcPublicDetails>?)=size>24
        }
        @JvmStatic @Throws(IOException::class)
        fun fetch(source:String,version:String?):BotcPublicDetails{
            val url=validate(source,version)
            synchronized(cache){cache[source]?.let{return it}}
            val c=url.openConnection() as HttpURLConnection
            c.connectTimeout=8000;c.readTimeout=12000;c.instanceFollowRedirects=false;c.requestMethod="GET"
            c.setRequestProperty("Accept","text/html");c.setRequestProperty("User-Agent","Nocturne/8 native public-script companion")
            try{
                if(c.responseCode!=200)throw IOException("Public script page unavailable")
                if(c.contentType?.lowercase(Locale.ROOT)?.contains("text/html")!=true)throw IOException("Unexpected public script format")
                val out=ByteArrayOutputStream()
                c.inputStream.use{input->
                    val buf=ByteArray(8192)
                    while(true){val n=input.read(buf);if(n==-1)break;if(out.size()+n>MAX_BYTES)throw IOException("Public script page too large");out.write(buf,0,n)}
                }
                val page=parse(out.toString(Charsets.UTF_8.name()),version)
                synchronized(cache){cache[source]=page}
                return page
            }finally{c.disconnect()}
        }
        private fun validate(source:String,version:String?):URL{
            if(version==null||!versionPattern.matches(version)||version=="."||version=="..")throw IOException("Unknown script version")
            try{
                val uri=URI.create(source);val path=uri.path
                if(uri.scheme!="https"||uri.host!="www.botcscripts.com"||uri.port!=-1||uri.rawUserInfo!=null||
                    uri.rawQuery!=null||uri.rawFragment!=null||path==null||!pathPattern.matches(path)||!path.endsWith("/$version"))
                    throw IOException("Unexpected public script address")
                return uri.toURL()
            }catch(e:IllegalArgumentException){throw IOException("Unexpected public script address",e)}
        }
        @JvmStatic @Throws(IOException::class)
        fun parse(html:String,version:String?):BotcPublicDetails{
            val doc=Jsoup.parse(html)
            val selected=doc.selectFirst("select[name=selected_version] option[selected]")
            if(selected==null||version!=selected.text().trim{it<=' '}||doc.selectFirst("#characters")==null)throw IOException("Public script version mismatch")
            val notes=doc.getElementById("notes")
            val comments=doc.getElementById("comments")?:throw IOException("Public comments section not found")
            val description=notes?.let{blocks(it,MAX_NOTES)}.orEmpty()
            val messages=ArrayList<Comment>()
            for(row in comments.children()){
                if(!row.hasClass("row"))continue
                val body=row.selectFirst(".col")?:continue
                val author=author(row,body);val clean=body.clone()
                clean.select(".comment-author,.comment-username,.comment-user,.author-name,.username").remove()
                val text=blocks(clean,MAX_COMMENT)
                if(text.isNotEmpty()&&messages.size<MAX_COMMENTS)messages.add(Comment(author,text,row.attr("data-depth").toIntOrNull()?:0))
            }
            return BotcPublicDetails(description,messages)
        }
        @JvmStatic fun author(row:Element,body:Element):String{
            for(el in listOf(row,body))for(attr in listOf("data-comment-author","data-username","data-author"))
                if(el.hasAttr(attr))el.attr(attr).trim{it<=' '}.takeIf{it.isNotEmpty()}?.let{return it}
            for(el in row.select(".comment-author,.comment-username,.comment-user,.author-name,.username,a[href^=/user/],a[href^=/users/],a[href^=/profile/]")){
                if(el.closest("p,blockquote")!=null)continue
                val value=el.text().trim{it<=' '};if(value.isNotEmpty())return value
            }
            return ""
        }
        private fun blocks(container:Element,max:Int):String{
            val clean=container.clone()
            clean.select("script,style,form,button,iframe,svg,object,embed,template,noscript,input,select").remove()
            val chunks=ArrayList<String>()
            for(node in clean.childNodes()){
                val text=when(node){is Element->node.text();is TextNode->node.text();else->""}.trim{it<=' '}
                if(text.isNotEmpty())chunks.add(text)
            }
            val text=chunks.joinToString("\n\n").trim{it<=' '}
            return if(text.length>max)text.substring(0,max)+"." else text
        }
    }
}
