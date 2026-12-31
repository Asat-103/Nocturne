package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Collections

/** Read-only public collection and script browse index. Same source-owned public
 * routes and byte caps as the Java version; shared query and pagination policy. */
object HomebrewBrowseIndex {
    enum class Kind { COLLECTIONS,SCRIPTS }
    const val COLLECTIONS=HomebrewIndex.ORIGIN+"/collections.json?fields=browse"
    const val SCRIPTS=HomebrewIndex.ORIGIN+"/scripts.json?fields=browse"
    const val PAGE_SIZE=24
    const val MAX_BYTES=2*1024*1024
    const val MAX_ROWS=1500
    private val idPattern=Regex("[A-Za-z0-9_-]{1,160}")
    private val rosterId=Regex("[A-Za-z0-9_:-]{1,160}")
    private val versionPattern=Regex("[A-Za-z0-9_-]{1,64}")
    private val collectionArt=Regex("collections/[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)")
    private val scriptArt=Regex("scripts/[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)")

    class Card(
        @JvmField val kind:Kind,@JvmField val id:String,@JvmField val page:String,
        @JvmField val name:String,@JvmField val author:String,@JvmField val description:String,
        @JvmField val art:String,@JvmField val version:String,@JvmField val classification:String,
        @JvmField val curata:Boolean,@JvmField val ordinal:Int,characters:Set<String>,tags:List<String>
    ) {
        @JvmField val characters:Set<String> = Collections.unmodifiableSet(LinkedHashSet(characters))
        @JvmField val tags:List<String> = Collections.unmodifiableList(ArrayList(tags))
        internal val search=CatalogueQuery.fold("$name $author $description "+tags.joinToString(" "))
        internal val foldedName=CatalogueQuery.fold(name)
    }

    class Filter {
        @JvmField var query=""
        @JvmField var curated=true
        @JvmField var sort=0
        @JvmField var size=0
        internal fun snapshot()=BrowseQuery(CatalogueQuery.words(query),curated,sort,size)
    }
    internal data class BrowseQuery(val words:List<String>,val curated:Boolean,val order:Int,val size:Int) {
        fun matches(c:Card):Boolean {
            if(curated&&!c.curata)return false
            val n=c.characters.size
            if(c.kind==Kind.SCRIPTS&&size!=0&&(when(size){1->n>15;2->n<16||n>35;else->n<36}))return false
            return CatalogueQuery.accepts(c.search,words)
        }
        fun comparator(collections:Boolean):Comparator<Card> {
            val name=compareBy<Card>{it.foldedName}
            return when(order){
                1->name.reversed()
                2->if(collections)compareBy<Card>{it.ordinal}else compareByDescending<Card>{it.ordinal}
                3->compareByDescending<Card>{it.characters.size}.then(name)
                else->name
            }
        }
    }

    @JvmStatic fun field(x:JSONObject,k:String,max:Int):String =
        (x.opt(k) as? String)?.let{CatalogueQuery.trim(it).take(max)}?:""

    @JvmStatic fun art(o:JSONObject,kind:Kind):String {
        val a=field(o,"logo",240).ifEmpty{field(o,"header",240)}
        val pattern=if(kind==Kind.COLLECTIONS)collectionArt else scriptArt
        if(a.contains("..")||!pattern.matches(a))return ""
        val v=field(o,"v",64)
        return HomebrewIndex.ORIGIN+"/assets/$a"+if(versionPattern.matches(v))"?v=$v" else ""
    }

    @JvmStatic @Throws(Exception::class) fun parse(json:String?,kind:Kind):List<Card> {
        if(json==null||json.length>MAX_BYTES)throw IOException("Browse index exceeds limits")
        val values=JSONArray(json)
        if(values.length()>MAX_ROWS)throw IOException("Browse list exceeds limit")
        val out=ArrayList<Card>();val seen=HashSet<String>()
        for(i in 0 until values.length()){
            val x=values.optJSONObject(i)?:continue
            val id=field(x,if(kind==Kind.COLLECTIONS)"id" else "slug",160)
            val name=field(x,if(kind==Kind.COLLECTIONS)"displayName" else "name",240)
            if(id.isEmpty()||name.isEmpty()||!idPattern.matches(id)||!seen.add(id))continue
            val url=HomebrewIndex.ORIGIN+(if(kind==Kind.COLLECTIONS)"/collection/" else "/s/")+id
            HomebrewCatalog.exportUri(url)
            val description=field(x,"description",2000).ifEmpty{field(x,"tagline",500)}
            val chars=LinkedHashSet<String>()
            x.optJSONArray("characters")?.let{roster->
                for(j in 0 until minOf(roster.length(),300)){
                    val value=roster.opt(j)
                    if(value is String&&rosterId.matches(value))chars.add(value)
                }
            }
            val tags=ArrayList<String>()
            when(val raw=x.opt("tags")){
                is JSONArray->for(j in 0 until minOf(raw.length(),32))if(raw.opt(j) is String)tags.add(raw.optString(j))
                is String->for(token in raw.split(',')){
                    val tag=CatalogueQuery.trim(token)
                    if(tag.isNotEmpty()&&tags.size<32)tags.add(tag)
                }
            }
            out.add(Card(kind,id,url,name,field(x,"author",240),description,art(x,kind),field(x,"v",64),
                field(x,"classification",32),x.optBoolean("curata",false),i,chars,tags))
        }
        if(out.isEmpty()&&values.length()>0)throw IOException("Public browse schema changed")
        return Collections.unmodifiableList(out)
    }
    @JvmStatic fun select(rows:List<Card>,f:Filter):List<Card> {
        val query=f.snapshot()
        return rows.filterTo(ArrayList()){query.matches(it)}.apply{
            sortWith(query.comparator(rows.firstOrNull()?.kind==Kind.COLLECTIONS))
        }
    }
    @JvmStatic fun pages(count:Int)=CatalogueQuery.pages(count,PAGE_SIZE)
    @JvmStatic fun page(rows:List<Card>,index:Int):List<Card> = CatalogueQuery.page(rows,index,PAGE_SIZE)
    @JvmStatic @Throws(Exception::class) fun fetch(kind:Kind):List<Card> {
        val url=if(kind==Kind.COLLECTIONS)COLLECTIONS else SCRIPTS
        val c=HomebrewIndex.connect(url,"application/json",MAX_BYTES)
        try{return parse(String(HomebrewIndex.read(c,MAX_BYTES,"application/json"),StandardCharsets.UTF_8),kind)}
        finally{c.disconnect()}
    }
}

