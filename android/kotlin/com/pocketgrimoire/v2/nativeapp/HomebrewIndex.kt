package com.pocketgrimoire.v2.nativeapp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.Proxy
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import java.util.TreeSet
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Read-only public Homebrew character index. Typed source cards and a pure query
 * reducer replace the original Java implementation; Java ABI retained for
 * existing native screens and artwork cache during the ongoing migration.
 */
object HomebrewIndex {
    const val ORIGIN="https://www.botchomebrew.wiki"
    const val GRID="$ORIGIN/characters.json?fields=grid"
    const val PAGE_SIZE=48
    const val MAX_BYTES=8*1024*1024
    const val MAX_ROWS=20000
    @JvmField val TEAMS=arrayOf("townsfolk","outsider","minion","demon","traveller","fabled","loric","other")
    @JvmField val TEAM_SET:Set<String> = HashSet(TEAMS.toList())
    @JvmField val SORTS=arrayOf("Most listed in scripts","Newest","Oldest","Name A–Z","Name Z–A","Shorter abilities","Longer abilities")

    private val artPath=Regex("art/[A-Za-z0-9_.-]{1,200}")
    private val fileName=Regex("[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)")
    private val versionPattern=Regex("[A-Za-z0-9_-]{1,64}")
    private val thumbPath=Regex("/assets/thumb/[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)\\.webp")
    private val imagePath=Regex("/assets/(?:(?:thumb|art|collections|scripts)/)?[A-Za-z0-9_.-]{1,210}\\.(?i:png|webp|jpg|jpeg)")
    private val versionQuery=Regex("v=[A-Za-z0-9_-]{1,64}")

    class Card(
        @JvmField val page:String,@JvmField val name:String,@JvmField val team:String,
        @JvmField val ability:String,@JvmField val creator:String,@JvmField val collection:String,
        @JvmField val classification:String,@JvmField val thumb:String,tags:List<String>,
        @JvmField val curata:Boolean,@JvmField val ordinal:Int
    ) {
        @JvmField var slug=""
        @JvmField var scriptListings=0
        @JvmField val tags:List<String> = Collections.unmodifiableList(ArrayList(tags))
        @JvmField val partial=classification.equals("partial",ignoreCase=true)
        @JvmField val search=fold("$name $creator $collection $team $ability "+tags.joinToString(" "))
        internal val foldedName=fold(name)
        internal val foldedCreator=fold(creator)
        internal val foldedCollection=fold(collection)
    }

    class Directory(cards:List<Card>,@JvmField val omitted:Int) {
        @JvmField val cards:List<Card> = Collections.unmodifiableList(ArrayList(cards))
        @JvmField val tags:List<String>
        @JvmField var usageAvailable=false
        init {
            val names=TreeSet(String.CASE_INSENSITIVE_ORDER)
            for (card in cards) for(tag in card.tags)if(names.size<256)names.add(tag)
            tags=Collections.unmodifiableList(ArrayList(names))
        }
    }

    // Mutable selection remains the compatibility boundary for Java callers.
    // A query transaction snapshots it so a later UI edit cannot alter results.
    class Filter {
        @JvmField var status=0
        @JvmField var sort=0
        @JvmField var search=""
        @JvmField var creator=""
        @JvmField var collection=""
        @JvmField val teams:MutableSet<String> = LinkedHashSet(TEAMS.toList())
        @JvmField val tags:MutableSet<String> = LinkedHashSet()
        fun reset(){
            status=0;sort=0;search="";creator="";collection=""
            teams.clear();teams.addAll(TEAMS);tags.clear()
        }
        internal fun query()=CharacterQuery(status,sort,CatalogueQuery.words(search),fold(creator),fold(collection),teams.toSet(),tags.toSet())
    }

    internal data class CharacterQuery(
        val status:Int,val order:Int,val words:List<String>,val creator:String,
        val collection:String,val teams:Set<String>,val tags:Set<String>
    ) {
        fun matches(c:Card):Boolean {
            if(c.team !in teams||status==0&&!c.curata||status==2&&!c.partial||
                !c.foldedCreator.contains(creator)||!c.foldedCollection.contains(collection))return false
            if(!CatalogueQuery.accepts(c.search,words))return false
            return tags.all{tag->c.tags.any{it.equals(tag,ignoreCase=true)}}
        }
        fun comparator(usage:Boolean):Comparator<Card> {
            val name=compareBy<Card>{it.foldedName}
            return when(order){
                0->if(usage)compareByDescending<Card>{it.scriptListings}.then(name) else name
                1->compareByDescending<Card>{it.ordinal}
                2->compareBy<Card>{it.ordinal}
                3->name
                4->name.reversed()
                5->compareBy<Card>{it.ability.length}.then(name)
                else->compareByDescending<Card>{it.ability.length}.then(name)
            }
        }
    }

    @JvmStatic fun fold(x:String?)=CatalogueQuery.fold(x)
    private fun field(o:JSONObject,key:String,limit:Int):String {
        val raw=o.opt(key) as? String ?: return ""
        return CatalogueQuery.trim(raw).take(limit)
    }

    @JvmStatic fun page(value:String?):String {
        if(value==null)return ""
        val v=CatalogueQuery.trim(value)
        val source=when {
            v.startsWith("c/")->"$ORIGIN/$v"
            v.startsWith("/c/")->"$ORIGIN$v"
            else->v
        }
        return try { HomebrewCatalog.pageUri(source).toString() }catch(_:RuntimeException){""}
    }

    /** Same-origin source thumbnails only. External art is not fetched speculatively. */
    @JvmStatic fun thumb(o:JSONObject):String {
        val art=field(o,"art",240);val version=field(o,"v",64)
        if(art.contains(".."))return ""
        val path=when {
            artPath.matches(art)->"/assets/thumb/"+art.substring(4)+".webp"
            fileName.matches(art)->"/assets/$art"
            else->return ""
        }
        return ORIGIN+path+if(versionPattern.matches(version))"?v=$version" else ""
    }

    @JvmStatic fun originalThumb(url:String?):String {
        return try {
            val u=URI.create(url)
            val p=u.rawPath
            if(u.scheme!="https"||u.host!="www.botchomebrew.wiki"||u.port!=-1||
                u.userInfo!=null||u.fragment!=null||p.contains("..")||!thumbPath.matches(p))return ""
            val q=u.rawQuery
            if(q!=null&&!versionQuery.matches(q))return ""
            "$ORIGIN/assets/art/"+p.substring("/assets/thumb/".length,p.length-5)+if(q==null)"" else "?$q"
        }catch(_:RuntimeException){""}
    }

    @JvmStatic @Throws(JSONException::class,IOException::class) fun parse(json:String?):Directory {
        if(json==null||json.length>MAX_BYTES)throw IOException("Public index exceeds bounds")
        val arr=JSONArray(json)
        if(arr.length()>MAX_ROWS)throw IOException("Public index exceeds row limit")
        val rows=ArrayList<Card>()
        val seen=HashSet<String>()
        var omitted=0
        for(i in 0 until arr.length()) {
            val x=arr.optJSONObject(i)
            if(x==null){omitted++;continue}
            val source=page(field(x,"page",500))
            val name=field(x,"name",240);val team=field(x,"team",32);val ability=field(x,"ability",12000)
            if(source.isEmpty()||name.isEmpty()||team !in TEAM_SET||!seen.add(URI.create(source).path)){
                omitted++;continue
            }
            val tags=ArrayList<String>()
            for(raw in field(x,"tags",4000).split(',')){
                val tag=CatalogueQuery.trim(raw)
                if(tag.isNotEmpty()&&tag.length<=80&&tags.size<100)tags.add(tag)
            }
            rows.add(Card(source,name,team,ability,field(x,"creator",240),field(x,"appearsIn",240),
                field(x,"classification",32),thumb(x),tags,x.optBoolean("curata",false),i).apply{slug=field(x,"slug",160)})
        }
        if(rows.isNotEmpty()||arr.length()==0)return Directory(rows,omitted)
        throw IOException("Public directory schema changed")
    }
    @JvmStatic fun select(data:Directory,f:Filter):List<Card> {
        val query=f.query()
        return data.cards.filterTo(ArrayList()){query.matches(it)}.apply{sortWith(query.comparator(data.usageAvailable))}
    }
    @JvmStatic fun pages(n:Int)=CatalogueQuery.pages(n,PAGE_SIZE)
    @JvmStatic fun page(rows:List<Card>,page:Int):List<Card> = CatalogueQuery.page(rows,page,PAGE_SIZE)

    /** Legacy transport security is preserved: same origin/path allowlist, HTTPS,
     * no redirect or proxy, conservative response caps and public-address rejection. */
    @JvmStatic @Throws(IOException::class) fun connect(url:String,accept:String,limit:Int):HttpsURLConnection {
        val u=URI.create(url)
        if(u.scheme!="https"||u.host!="www.botchomebrew.wiki"||u.port!=-1||
            u.userInfo!=null||u.fragment!=null||u.rawPath.contains(".."))throw IOException("Unexpected public origin")
        val path=u.rawPath;val query=u.rawQuery
        val grid=url==GRID||url==HomebrewBrowseIndex.COLLECTIONS||url==HomebrewBrowseIndex.SCRIPTS
        val image=imagePath.matches(path)&&(query==null||versionQuery.matches(query))
        if(!grid&&!image)throw IOException("Unapproved public resource")
        for(address in InetAddress.getAllByName(u.host)){
            val raw=address.address
            if(address.isAnyLocalAddress||address.isLoopbackAddress||address.isLinkLocalAddress||address.isSiteLocalAddress||
                address.isMulticastAddress||(raw.size==16&&(raw[0].toInt() and 0xfe)==0xfc))
                throw IOException("Non-public address rejected")
        }
        return (u.toURL().openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply {
            connectTimeout=7000;readTimeout=10000;instanceFollowRedirects=false;useCaches=false
            setRequestProperty("Accept",accept);setRequestProperty("Accept-Encoding","identity")
            setRequestProperty("User-Agent","Nocturne public Homebrew directory")
        }
    }

    @JvmStatic @Throws(IOException::class) fun read(c:HttpsURLConnection,limit:Int,mimePrefix:String):ByteArray {
        if(c.responseCode!=200)throw IOException("Public directory unavailable")
        val type=c.contentType
        if(type==null||!type.lowercase(Locale.ROOT).startsWith(mimePrefix))throw IOException("Unexpected public response type")
        if(c.contentLengthLong>limit)throw IOException("Public response exceeds limit")
        val out=ByteArrayOutputStream()
        c.inputStream.use { input ->
            val buf=ByteArray(8192)
            while(true){
                val n=input.read(buf)
                if(n==-1)break
                if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
                if(out.size()+n>limit)throw IOException("Public response exceeds limit")
                out.write(buf,0,n)
            }
        }
        return out.toByteArray()
    }

    /** Real listing counts, matching exact unique public slugs only. */
    @JvmStatic fun withUsage(directory:Directory,scripts:List<HomebrewBrowseIndex.Card>):Directory {
        val occurrences=HashMap<String,Int>();val ids=HashMap<String,Int>()
        for(c in directory.cards)if(c.slug.isNotEmpty())ids.merge(c.slug,1,Int::plus)
        for(script in scripts)if(script.kind==HomebrewBrowseIndex.Kind.SCRIPTS)
            for(id in script.characters)occurrences.merge(id,1,Int::plus)
        var matched=0
        for(c in directory.cards){
            c.scriptListings=if(ids.getOrDefault(c.slug,0)==1)occurrences.getOrDefault(c.slug,0) else 0
            if(c.scriptListings>0)matched++
        }
        directory.usageAvailable=matched>=5&&matched*4>=occurrences.size
        return directory
    }
    @JvmStatic @Throws(IOException::class,JSONException::class) fun fetchWithUsage():Directory {
        val directory=fetch()
        return try{withUsage(directory,HomebrewBrowseIndex.fetch(HomebrewBrowseIndex.Kind.SCRIPTS))}
        catch(_:Exception){directory}
    }
    @JvmStatic @Throws(IOException::class,JSONException::class) fun fetch():Directory {
        val c=connect(GRID,"application/json",MAX_BYTES)
        try{return parse(String(read(c,MAX_BYTES,"application/json"),StandardCharsets.UTF_8))}
        finally{c.disconnect()}
    }
}

