package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.IOException
import java.util.Collections

/** Public MediaWiki read-only client and immutable native semantic records. */
class WikiClient : WikiClientSource {
    class Result(@JvmField val title: String)
    enum class Kind { HEADING, PARAGRAPH, LIST, TABLE }
    enum class Style { BOLD, ITALIC, LINK }
    enum class Semantic { BODY, SUMMARY, ABILITY, HOW_TO_RUN, EXAMPLE, STRATEGY, RULE, INFOBOX, QUOTE, ASIDE, DEFINITION, CAPTION, MEDIA, DIVIDER }
    class Run(@JvmField val start: Int,@JvmField val end: Int,@JvmField val style: Style,@JvmField val target: String?)
    class Cell @JvmOverloads constructor(@JvmField val text: String,runs: List<Run>,@JvmField val header: Boolean,
        @JvmField val columnSpan: Int,@JvmField val rowSpan: Int,media: List<MediaRef> = emptyList()) {
        @JvmField val runs = immutable(runs)
        @JvmField val media = immutable(media)
    }
    class MediaRef(@JvmField val alt: String,@JvmField val characterTitle: String,@JvmField val caption: String)
    class Section(@JvmField val title: String,@JvmField val anchor: String,@JvmField val level: Int,
        @JvmField val blockIndex: Int,@JvmField val semantic: Semantic)
    class Block(
        @JvmField val kind: Kind,@JvmField val level: Int,@JvmField val text: String,runs: List<Run>,
        @JvmField val semantic: Semantic,@JvmField val section: Semantic,@JvmField val group: Int,
        @JvmField val ordered: Boolean,@JvmField val ordinal: Int,@JvmField val continuation: Boolean,
        @JvmField val anchor: String,@JvmField val sectionTitle: String,cells: List<Cell>,@JvmField val media: MediaRef?
    ) {
        @JvmField val runs = immutable(runs)
        @JvmField val cells = immutable(cells)
        constructor(k:Kind,l:Int,t:String,r:List<Run>):this(k,l,t,r,Semantic.BODY,Semantic.BODY,0,false,0,false,"","",emptyList(),null)
    }
    class Article(@JvmField val title: String,@JvmField val revision: Long,blocks: List<Block>,@JvmField val images: Boolean,
        sections: List<Section>,media: List<MediaRef>) {
        @JvmField val blocks = immutable(blocks)
        @JvmField val sections = immutable(sections)
        @JvmField val media = immutable(media)
        @JvmField val originalUrl = original(title)
        @JvmField val revisionUrl = ORIGIN + "/index.php?title=" + enc(title.replace(' ','_')) + "&oldid=" + revision
        constructor(t:String,revision:Long,b:List<Block>,images:Boolean):this(t,revision,b,images,
            b.mapIndexedNotNull { i, block -> if (block.kind == Kind.HEADING) Section(block.text,block.anchor.ifEmpty{"section-$i"},block.level,i,block.semantic) else null },emptyList())
    }
    class Cached @JvmOverloads constructor(@JvmField val article: Article,@JvmField val time: Long,@JvmField val fetchedAt:Long=time,@JvmField val offline:Boolean=false)
    class Cache {
        private val values = LinkedHashMap<String,Cached>(8,.75f,true)
        @Synchronized fun entry(title:String,now:Long):Cached? {
            val cached = values[title] ?: return null
            if (now < cached.time || now-cached.time > CACHE_TTL) { values.remove(title);return null }
            return cached
        }
        @Synchronized fun get(title:String,now:Long):Article?=entry(title,now)?.article
        @JvmOverloads @Synchronized fun put(title:String,article:Article,now:Long,fetchedAt:Long=now,offline:Boolean=false) {
            values[title] = Cached(article,now,fetchedAt,offline)
            while(values.size>CACHE_SIZE) values.remove(values.keys.first())
        }
        @Synchronized fun size() = values.size
    }

    @Throws(Exception::class) override fun article(t:String) = parseArticle(request(articleUrl(t)))
    @Throws(Exception::class) override fun search(q:String) = parseSearch(request(searchUrl(q)))

    class Inline {
        @JvmField val text = StringBuilder()
        @JvmField val runs = ArrayList<Run>()
        private fun checkText() { if(text.length>MAX_TEXT) throw IOException("Page too complex for native reader") }
        @Throws(IOException::class) fun append(raw:String?) {
            if(raw == null) return
            for(ch in raw) {
                if(Character.isWhitespace(ch)||ch=='\u00a0'){
                    if(text.isNotEmpty() && text.last() != ' ' && text.last() != '\n')text.append(' ')
                }else if(!Character.isISOControl(ch))text.append(ch)
                checkText()
            }
        }
        @Throws(IOException::class) fun breakLine(){
            while(text.isNotEmpty()&&text.last()==' ')text.setLength(text.length-1)
            if(text.isNotEmpty()&&text.last()!='\n')text.append('\n')
            checkText()
        }
        @Throws(IOException::class) fun run(start:Int,style:Style,target:String?){
            val end=text.length
            if(end>start){if(runs.size>=4096)throw IOException("Page too complex for native reader");runs.add(Run(start,end,style,target))}
        }
        private fun style(start:Int,element:Element,tag:String){
            when(tag){
                "b","strong","th" -> run(start,Style.BOLD,null)
                "i","em","cite" -> run(start,Style.ITALIC,null)
                "a" -> titleFromHref(element.attr("href"))?.let{run(start,Style.LINK,it)}
            }
        }
        @JvmOverloads @Throws(IOException::class) fun add(n:Node,depth:Int=0){
            if(depth>64)throw IOException("Page too complex for native reader")
            if(n is TextNode){append(n.wholeText);return}
            if(n !is Element)return
            val tag=n.normalName()
            if(tag in SKIP_INLINE)return
            if(tag=="br"){breakLine();return}
            val start=text.length
            for(child in n.childNodes())add(child,depth+1)
            style(start,n,tag)
        }
        @Throws(IOException::class) fun addCell(n:Node,depth:Int) {
            if(depth>64)throw IOException("Page too complex for native reader")
            if(n is TextNode){append(n.wholeText);return}
            if(n !is Element)return
            val tag=n.normalName()
            if(tag=="br"){breakLine();return}
            if(tag=="img"||tag=="figure")return
            if(tag=="table"){
                for(child in n.children())if(child.normalName()=="caption"){breakLine();addCell(child,depth+1)}
                for(row in n.select("tr")){
                    if(row.closest("table")!==n)continue
                    breakLine()
                    var first=true
                    for(child in row.children())if(child.normalName()=="td"||child.normalName()=="th"){
                        if(!first)append(" · ")
                        addCell(child,depth+1);first=false
                    }
                }
                breakLine();return
            }
            if(tag=="ul"||tag=="ol"||tag=="dl"){
                var item = if(tag=="ol")n.attr("start").toIntOrNull()?:1 else 1
                for(child in n.children()){
                    breakLine()
                    if(child.normalName()=="li")append(if(tag=="ol")"${item++}. " else "• ")
                    addCell(child,depth+1)
                }
                breakLine();return
            }
            if(tag in SKIP_INLINE)return
            val block=tag in setOf("p","div","blockquote","dt","dd")
            if(block)breakLine()
            val start=text.length
            for(child in n.childNodes())addCell(child,depth+1)
            style(start,n,tag)
            if(block)breakLine()
        }
        fun block(kind:Kind,level:Int):Block? {
            var length=text.length
            while(length>0&&(text[length-1]==' '||text[length-1]=='\n'))length--
            if(length<=0)return null
            val clean=ArrayList<Run>()
            for(run in runs){
                val a=run.start.coerceIn(0,length)
                val b=run.end.coerceIn(a,length)
                if(b>a)clean.add(Run(a,b,run.style,run.target))
            }
            return Block(kind,level,text.substring(0,length),clean)
        }
        @Throws(IOException::class) fun join(b:Block?){
            if(b==null)return
            val offset=text.length
            text.append(b.text)
            checkText()
            for(run in b.runs)runs.add(Run(offset+run.start,offset+run.end,run.style,run.target))
        }
    }

    internal class Parser(articleTitle:String,supplied:JSONArray?,characterPage:Boolean):WikiSemanticParser(articleTitle,supplied,characterPage)

    companion object {
        const val ORIGIN = "https://wiki.bloodontheclocktower.com"
        const val API = ORIGIN+"/api.php"
        const val ATTRIBUTION = "Blood on the Clocktower Wiki · The Pandemonium Institute"
        const val MAX_BYTES = 1_500_000
        const val MAX_TEXT = 64_000
        const val MAX_BLOCKS = 360
        const val MAX_RESULTS = 20
        const val CACHE_TTL = 15*60_000L
        const val CACHE_SIZE = 4
        @JvmField val CACHE = Cache()
        @JvmField val STRUCTURAL: Set<String> = hashSetOf("p","div","section","article","h1","h2","h3","h4","h5","h6","ul","ol","dl","table","blockquote","figure","figcaption","pre","hr","aside","details","summary","img")
        @JvmField val SKIP_INLINE: Set<String> = hashSetOf("img","script","style","svg","figure","ul","ol","dl","table","input","iframe","object","embed","video","audio")
        private fun <T> immutable(input:List<T>):List<T> = Collections.unmodifiableList(ArrayList(input))
        @JvmStatic fun title(value:String?) = WikiProtocol.title(value)
        @JvmStatic fun query(value:String?) = WikiProtocol.query(value)
        @JvmStatic fun enc(value:String) = WikiProtocol.enc(value)
        @JvmStatic fun original(value:String?) = WikiProtocol.original(value)
        @JvmStatic fun articleUrl(value:String?) = WikiProtocol.articleUrl(value)
        @JvmStatic fun searchUrl(value:String?) = WikiProtocol.searchUrl(value)
        @JvmStatic fun titleFromHref(href:String?) = WikiProtocol.titleFromHref(href)
        @JvmStatic fun allowedApiAddress(address:String?) = WikiProtocol.allowedApiAddress(address)
        @JvmStatic @Throws(Exception::class) fun request(address:String) = WikiProtocol.request(address)
        @JvmStatic @Throws(Exception::class) fun parseSearch(json:JSONObject?) = WikiProtocol.parseSearch(json)
        @JvmStatic @Throws(Exception::class) fun parseArticle(json:JSONObject?) = WikiSemanticParser.parseArticle(json)
        @JvmStatic fun headingSemantic(text:String) = WikiSemanticParser.headingSemantic(text)
        @JvmStatic fun elementSemantic(e:Element) = WikiSemanticParser.elementSemantic(e)
    }
}

/** Explicit provider seam for deterministic renderer tests; production uses WikiClient. */
interface WikiClientSource {
    @Throws(Exception::class) fun article(title:String):WikiClient.Article
    @Throws(Exception::class) fun search(query:String):List<WikiClient.Result>
}
