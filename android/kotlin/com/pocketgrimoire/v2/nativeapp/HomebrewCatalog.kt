package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Durable private imported roles and art. The definition and public-origin policy is shared. */
class HomebrewCatalog(private val data:GrimoireData) {
    private val context=data.context.applicationContext
    private val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    private var cachedJson:String?=null
    private var cachedEntries:Map<String,Entry>?=null
    class Entry(definition:JSONObject,private val creator:String,private val source:String,private val namespace:String,
        private val iconCredit:String,private val verified:Boolean) {
        internal val raw=GrimoireData.cloneObj(definition)
        fun id()=raw.optString("id")
        fun name()=raw.optString("name")
        fun team()=raw.optString("team")
        fun ability()=raw.optString("ability")
        fun creator()=creator
        fun sourceUrl()=source
        fun sourceNamespace()=namespace
        fun iconCredit()=iconCredit
        fun verifiedWiki()=verified
        fun hasIcon()=firstTrustedArt(raw)!=null
        fun previewArtwork():String{
            val uri=firstTrustedArt(raw)?:return ""
            val host=uri.host?:return ""
            if(!host.equals("botchomebrew.wiki",true)&&!host.equals("www.botchomebrew.wiki",true)||!uri.path.startsWith("/assets/art/"))return ""
            return HomebrewIndex.ORIGIN+"/assets/thumb/"+uri.path.substring("/assets/art/".length)+".webp"
        }
        fun playable()=team() in PLAYABLE
        fun definition():JSONObject=GrimoireData.cloneObj(raw).apply{
            if(creator.isNotEmpty())GrimoireData.put(this,"creator",creator)
            if(source.isNotEmpty())GrimoireData.put(this,"source_url",source)
            if(iconCredit.isNotEmpty())GrimoireData.put(this,"icon_credit",iconCredit)
        }
        fun role()=GrimoireData.Role(definition())
        fun stored():JSONObject=JSONObject().apply{
            GrimoireData.put(this,"definition",raw);GrimoireData.put(this,"creator",creator);GrimoireData.put(this,"source",source)
            GrimoireData.put(this,"namespace",namespace);GrimoireData.put(this,"iconCredit",iconCredit);GrimoireData.put(this,"verified",verified)
        }
    }
    class ImportResult(imported:List<String>,duplicates:List<String>,conflicts:List<String>,errors:List<String>){
        private val imported=immutable(imported);private val duplicates=immutable(duplicates);private val conflicts=immutable(conflicts);private val errors=immutable(errors)
        fun imported()=imported;fun duplicates()=duplicates;fun conflicts()=conflicts;fun errors()=errors
        override fun equals(other:Any?)=other is ImportResult&&imported==other.imported&&duplicates==other.duplicates&&conflicts==other.conflicts&&errors==other.errors
        override fun hashCode()=31*(31*(31*imported.hashCode()+duplicates.hashCode())+conflicts.hashCode())+errors.hashCode()
        override fun toString()="ImportResult[imported=$imported, duplicates=$duplicates, conflicts=$conflicts, errors=$errors]"
    }
    class Preview(entries:List<Entry>,private val source:String,private val namespace:String,private val omitted:Int){
        private val entries=immutable(entries)
        fun entries()=entries;fun source()=source;fun namespace()=namespace;fun omitted()=omitted
        override fun equals(other:Any?)=other is Preview&&entries==other.entries&&source==other.source&&namespace==other.namespace&&omitted==other.omitted
        override fun hashCode()=31*(31*(31*entries.hashCode()+source.hashCode())+namespace.hashCode())+omitted
        override fun toString()="Preview[entries=$entries, source=$source, namespace=$namespace, omitted=$omitted]"
    }
    private fun officialCollision(id:String?)=data.official.keys.any{it.equals(id,true)}
    private fun readLocked():MutableMap<String,Entry>{
        val saved=prefs.getString(KEY,"[]")
        check(saved!=null&&saved.length<=MAX_STORE){"Couldn't read the homebrew collection. Existing data is preserved."}
        cachedEntries?.let{if(saved==cachedJson)return LinkedHashMap(it)}
        val map=LinkedHashMap<String,Entry>()
        try{
            val rows=JSONArray(saved);require(rows.length()<=MAX_ENTRIES){"Collection size invalid"}
            for(i in 0 until rows.length()){
                val row=rows.getJSONObject(i);val clean=sanitize(row.getJSONObject("definition"));val id=clean.optString("id")
                require(map.keys.none{it.equals(id,true)}){"Duplicate stored character ID"}
                val source=storedSource(row.optString("source"));val verified=row.optBoolean("verified")&&source.isNotEmpty()
                map[id]=Entry(clean,cleanLabel(row.optString("creator"),240),source,cleanLabel(row.optString("namespace"),120),cleanLabel(row.optString("iconCredit"),240),verified)
            }
        }catch(e:Exception){throw IllegalStateException("Couldn't read the homebrew collection. Existing data is preserved.",e)}
        cachedJson=saved;cachedEntries=LinkedHashMap(map);return map
    }
    private fun writeLocked(map:Map<String,Entry>){
        val rows=JSONArray();for(e in map.values)rows.put(e.stored());val json=rows.toString()
        check(json.length<=MAX_STORE){"Homebrew collection storage is full"}
        check(prefs.edit().putString(KEY,json).commit()){"Could not save homebrew collection"}
        cachedJson=json;cachedEntries=LinkedHashMap(map)
    }
    fun entries():List<Entry> = synchronized(LOCK){immutable(readLocked().values.filterNot{officialCollision(it.id())})}
    fun roles():List<GrimoireData.Role> = immutable(entries().map{it.role()})
    fun byId(id:String?):Entry?=synchronized(LOCK){if(officialCollision(id))null else readLocked()[id]}
    fun remove(id:String?):Boolean=synchronized(LOCK){
        val map=readLocked();if(map.remove(id)==null)return@synchronized false;writeLocked(map);HomebrewArticleStore(context).remove(id!!);true
    }
    /** Preview a single explicitly selected public export without changing local storage. */
    fun previewPage(html:String,uri:URI):Preview{
        val safe=exportUri(uri.toString());val json:String;var creator="";val namespace:String;var icon=""
        if(safe.path.startsWith("/c/")){val p=parsePage(html,safe);json=p.json;creator=p.creator;namespace=p.namespace;icon=p.iconCredit}
        else{json=parseExportPage(html,safe);namespace=cleanLabel(safe.path.substring(1),120)}
        HomebrewDefinitionPolicy.checkDepth(json);val rows=ArrayList<Entry>();val used=HashSet<String>();var omitted=0
        try{
            val array=JSONArray(json);require(array.length()<=MAX_IMPORT){"Export exceeds preview limit"}
            for(i in 0 until array.length()){
                val raw=array.optJSONObject(i);if(raw==null){omitted++;continue};val id=raw.optString("id");if(id=="_meta")continue
                if(officialCollision(id)||rows.size>=MAX_ENTRIES||!used.add(id.lowercase(Locale.ROOT))){omitted++;continue}
                try{rows.add(Entry(sanitize(raw),creator.ifEmpty{cleanLabel(raw.optString("creator"),240)},safe.toString(),namespace,icon.ifEmpty{cleanLabel(raw.optString("icon_credit"),240)},true))}catch(_:Exception){omitted++}
            }
        }catch(ex:JSONException){throw IllegalArgumentException("Public export malformed",ex)}
        return Preview(rows,safe.toString(),namespace,omitted)
    }
    fun fetchSelectedScript(url:String?):CompletableFuture<JSONArray>{
        val uri=try{exportUri(url).also{require(it.path.startsWith("/s/")){"Expected public script"}}}catch(e:IllegalArgumentException){return failed(e)}
        return CompletableFuture.supplyAsync({try{selectedScriptPage(fetchHtml(uri,MAX_EXPORT_HTML),uri)}catch(e:Exception){throw CompletionException(IOException("Selected public script unavailable",e))}},IO)
    }
    fun savedArticle(entry:Entry?)=entry?.let{HomebrewArticleStore(context).get(it.id(),it.sourceUrl())}
    fun hasSavedArticle(entry:Entry?)=entry!=null&&HomebrewArticleStore(context).has(entry.id())
    fun rememberArticle(article:HomebrewArticle?):Boolean{
        if(article==null||article.sections.isEmpty())return false
        var retained=false
        for(entry in entries())try{if(URI.create(entry.sourceUrl()).path==URI.create(article.source).path){val kept=HomebrewArticleStore(context).put(entry.id(),article);retained=retained||kept}}catch(_:RuntimeException){}
        return retained
    }
    fun saveArticle(article:HomebrewArticle?):CompletableFuture<ImportResult>{
        val preview=article?.preview?:return failed(IllegalArgumentException("Expected one public character export"))
        if(preview.entries().size!=1)return failed(IllegalArgumentException("Expected one public character export"))
        return savePreview(preview,setOf(preview.entries()[0].id())).thenApply{result->
            if(!rememberArticle(article)&&(result.imported().isNotEmpty()||result.duplicates().isNotEmpty()))withError(result,"Character saved; the almanac couldn't be saved.")else result
        }
    }
    fun fetchArticle(url:String?):CompletableFuture<HomebrewArticle>{
        val uri=try{pageUri(url)}catch(e:IllegalArgumentException){return failed(e)}
        HomebrewArticle.CACHE.get(uri.toString())?.let{return CompletableFuture.completedFuture(it)}
        return CompletableFuture.supplyAsync({try{
            val html=fetchHtml(uri,MAX_HTML);val preview=try{previewPage(html,uri)}catch(_:RuntimeException){null}
            val result=try{HomebrewArticle.parse(html,uri.toString(),preview)}catch(structure:RuntimeException){
                val e=preview?.entries()?.singleOrNull()?:throw structure
                HomebrewArticle(uri.toString(),e.name(),e.ability(),"",emptyList(),emptyList(),emptyList(),false,false,preview)
            }
            HomebrewArticle.CACHE.put(result);rememberArticle(result);result
        }catch(e:Exception){throw CompletionException(IOException("Public character article unavailable",e))}},IO)
    }
    fun previewPublicExport(url:String?):CompletableFuture<Preview>{
        val uri=try{exportUri(url)}catch(e:IllegalArgumentException){return failed(e)}
        return CompletableFuture.supplyAsync({try{previewPage(fetchHtml(uri,if(uri.path.startsWith("/c/"))MAX_HTML else MAX_EXPORT_HTML),uri)}catch(e:Exception){throw CompletionException(IOException("Selected public export unavailable",e))}},IO)
    }
    fun importPreview(preview:Preview,selected:Set<String>):ImportResult{
        val items=JSONArray();val available=HashSet<String>()
        for(e in preview.entries()){available.add(e.id());if(e.id() in selected)items.put(e.definition())}
        require(selected.isNotEmpty()&&available.containsAll(selected)){"Select only characters from this export"}
        return importInternal(items.toString(),"",preview.source(),preview.namespace(),"",true,false)
    }
    fun savePreview(preview:Preview,selected:Set<String>):CompletableFuture<ImportResult>{
        val snapshot=LinkedHashSet(selected)
        return CompletableFuture.supplyAsync({importPreview(preview,snapshot)},IO).thenCompose(::withArt).thenApply{result->
            HomebrewArticle.CACHE.get(preview.source())?.let{rememberArticle(it)};result
        }
    }
    fun fetchPublicExport(url:String?):CompletableFuture<ImportResult>{
        val uri=try{exportUri(url)}catch(e:IllegalArgumentException){return failed(e)}
        if(uri.path.startsWith("/c/"))return fetchCharacter(uri.toString())
        return CompletableFuture.supplyAsync({try{
            val json=parseExportPage(fetchHtml(uri,MAX_EXPORT_HTML),uri);val namespace=cleanLabel(uri.path.substring(1),120)
            importInternal(json,"",uri.toString(),namespace,"",true,false)
        }catch(e:Exception){throw CompletionException(if(e is IllegalArgumentException)e else IOException("Couldn't import the selected export",e))}},IO)
    }
    fun fetchCharacter(url:String?):CompletableFuture<ImportResult>{
        val uri=try{pageUri(url)}catch(e:IllegalArgumentException){return failed(e)}
        return CompletableFuture.supplyAsync({try{
            val html=fetchHtml(uri,MAX_HTML);val p=parsePage(html,uri)
            val result=importInternal(p.json,p.creator,uri.toString(),p.namespace,p.iconCredit,true,true)
            try{rememberArticle(HomebrewArticle.parse(html,uri.toString(),null))}catch(_:RuntimeException){};result
        }catch(e:Exception){throw CompletionException(if(e is IllegalArgumentException)e else IOException("Could not import public character page",e))}},IO)
    }
    fun importJson(json:String?,claimedCreator:String?,sourceUrl:String?)=importInternal(json,cleanLabel(claimedCreator,240),storedSource(sourceUrl),"","",false,false)
    private fun importInternal(input:String?,creator:String,source:String,namespace:String,icon:String,verified:Boolean,single:Boolean):ImportResult{
        require(input!=null&&input.length<=MAX_JSON){"JSON file exceeds import limit"};HomebrewDefinitionPolicy.checkDepth(input)
        val rows=try{val tokenizer=JSONTokener(input);val parsed=tokenizer.nextValue();require(tokenizer.nextClean()=='\u0000'){"Trailing data after JSON document"};when(parsed){is JSONArray->parsed;is JSONObject->JSONArray().put(parsed);else->throw IllegalArgumentException("Choose character JSON or an exported script JSON file")}}catch(e:JSONException){throw IllegalArgumentException("Invalid character JSON",e)}
        require(rows.length()<=MAX_IMPORT){"Import contains too many characters"}
        val added=ArrayList<String>();val dupes=ArrayList<String>();val conflict=ArrayList<String>();val errors=ArrayList<String>();val candidates=ArrayList<Entry>()
        for(i in 0 until rows.length()){
            val item=rows.opt(i)
            if(item is String){if(!officialCollision(item))errors.add("Unresolved character reference: "+cleanLabel(item,120));continue}
            if(item !is JSONObject){errors.add("Invalid character item ${i+1}");continue}
            val id=item.optString("id");if(id=="_meta")continue
            if(officialCollision(id)){conflict.add(id);continue}
            try{val def=sanitize(item);val claimed=creator.ifEmpty{cleanLabel(item.optString("creator"),240)};val credit=icon.ifEmpty{cleanLabel(item.optString("icon_credit"),240)};val ref=source.ifEmpty{storedSource(item.optString("source_url"))};candidates.add(Entry(def,claimed,ref,namespace,credit,verified))}
            catch(e:Exception){errors.add(cleanLabel(id.ifEmpty{"Character ${i+1}"},120)+": "+cleanLabel(e.message,160))}
        }
        require(!single||(candidates.size==1&&errors.isEmpty()&&conflict.isEmpty())){"This page did not export exactly one compatible character"}
        synchronized(LOCK){val map=readLocked();for(e in candidates){
            val old=map.values.firstOrNull{it.id().equals(e.id(),true)}
            if(old!=null){if(old.id()==e.id()&&GrimoireData.canonicalScriptJson(old.raw)==GrimoireData.canonicalScriptJson(e.raw))dupes.add(e.id())else conflict.add(e.id());continue}
            if(map.size>=MAX_ENTRIES){errors.add("Collection is full; remove an imported character before adding "+e.id());continue}
            map[e.id()]=e;added.add(e.id())
        };if(added.isNotEmpty())writeLocked(map)}
        return ImportResult(added,dupes,conflict,errors)
    }
    fun withArt(result:ImportResult):CompletableFuture<ImportResult>{
        val ids=LinkedHashSet(result.imported());ids.addAll(result.duplicates());var task=CompletableFuture.completedFuture(result)
        for(id in ids)task=task.thenCompose{r->
            val e=byId(id)
            if(e==null||artRefs(e.raw).isEmpty())CompletableFuture.completedFuture(r)
            else if(!e.hasIcon())CompletableFuture.completedFuture(withError(r,"Icon unavailable: "+e.name()))
            else fetchArt(id).handle{ok,error->if(ok==true&&error==null)r else withError(r,"Icon unavailable: "+e.name())}
        };return task
    }
    fun fetchArt(id:String):CompletableFuture<Boolean>{
        val uri=try{val e=byId(id)?:return failed(IllegalArgumentException("Unknown imported character"));firstTrustedArt(e.raw)?:return failed(IllegalArgumentException("No trusted wiki-hosted icon; source reference preserved"))}catch(e:RuntimeException){return failed(e)}
        return retainArtUri(uri)
    }
    fun durableArt(definition:JSONObject):Boolean{val uri=firstTrustedArt(definition)?:return artRefs(definition).isEmpty();return validSavedArtFile(artFile(context,uri))}
    fun missingScriptArt(normalized:JSONArray?):Int{
        var n=0;if(normalized!=null)for(i in 0 until minOf(normalized.length(),MAX_IMPORT)){
            val role=normalized.optJSONObject(i);if(role!=null&&!data.official.containsKey(role.optString("id"))&&artRefs(role).isNotEmpty()&&!durableArt(role))n++
        };return n
    }
    fun retainScriptArt(normalized:JSONArray?):CompletableFuture<Int>{
        val trusted=LinkedHashSet<URI>();var missing=0
        if(normalized!=null)for(i in 0 until minOf(normalized.length(),MAX_IMPORT)){
            val role=normalized.optJSONObject(i)?:continue;if(artRefs(role).isEmpty()||data.official.containsKey(role.optString("id")))continue
            val uri=firstTrustedArt(role);if(uri==null)missing++else trusted.add(uri)
        }
        val jobs=trusted.map{retainArtUri(it).handle{ok,error->error==null&&ok==true}}
        return CompletableFuture.allOf(*jobs.toTypedArray()).thenApply{missing+jobs.count{it.join()!=true}}
    }
    private fun retentionKey(uri:URI)=artFile(context,uri).absolutePath
    fun pendingRetention(uri:URI):CompletableFuture<Boolean>?=RETAINING[retentionKey(uri)]
    fun retainArtUri(uri:URI):CompletableFuture<Boolean>{
        val key=retentionKey(uri);RETAINING[key]?.let{return it};val result=CompletableFuture<Boolean>();RETAINING.putIfAbsent(key,result)?.let{return it}
        try{downloadArt(uri).whenComplete{ok,error->try{if(error!=null)result.completeExceptionally(error)else{if(ok==true)try{warmDurableArt(context,uri)}catch(_:RuntimeException){};result.complete(ok)}}finally{RETAINING.remove(key,result)}}}
        catch(failure:RuntimeException){RETAINING.remove(key,result);result.completeExceptionally(failure)}
        return result
    }
    private fun downloadArt(uri:URI):CompletableFuture<Boolean> = CompletableFuture.supplyAsync({try{
        val file=artFile(context,uri);if(validSavedArtFile(file))return@supplyAsync true
        val prior=existingArt(context,uri);var raw:ByteArray?=null
        if(prior!=file&&validSavedArtFile(prior))raw=FileInputStream(prior).use{HomebrewDefinitionPolicy.readBounded(it,MAX_ART)}
        if(!validArtBytes(raw))raw=HomebrewArtCache.get(context).rawExact(uri.toString())
        if(!validArtBytes(raw))raw=HomebrewDefinitionPolicy.fetch(uri,MAX_ART,true)
        if(!validArtBytes(raw))throw IOException("Icon dimensions exceed safe limit")
        val bytes=raw!!
        synchronized(LOCK){
            val dir=artDir(context);if(!dir.isDirectory&&!dir.mkdirs())throw IOException("Icon store unavailable")
            if(validSavedArtFile(file))return@supplyAsync true
            val total=dir.listFiles{f->f.isFile&&f.name.endsWith(".image")}?.sumOf{it.length()}?:0L
            if(total-file.length()+bytes.size>DISK_LIMIT)throw IOException("Artwork storage is full. Existing artwork is kept.")
            val tmp=File.createTempFile("icon-",".tmp",dir)
            try{FileOutputStream(tmp).use{it.write(bytes);it.fd.sync()};if(!tmp.renameTo(file))throw IOException("Couldn't save the artwork")}finally{tmp.delete()}
        };true
    }catch(ex:Exception){throw CompletionException(IOException("Couldn't download the character artwork",ex))}},IO)
    companion object {
        const val WIKI="https://botchomebrew.wiki/"
        private const val PREFS="nocturne_homebrew_catalog";private const val KEY="entries_v1"
        private const val MAX_ENTRIES=200;private const val MAX_IMPORT=250;private const val MAX_JSON=1_000_000;private const val MAX_STORE=2_000_000
        private const val MAX_HTML=512*1024;private const val MAX_EXPORT_HTML=2*1024*1024;private const val MAX_ART=2*1024*1024;private const val DISK_LIMIT=256L*1024*1024
        private val RETAINING=ConcurrentHashMap<String,CompletableFuture<Boolean>>()
        private val FULL_ART=LruCache<String,Boolean>(4096)
        private val PLAYABLE=GrimoireData.TEAMS.toHashSet()
        private val IO=Executors.newFixedThreadPool(2){r->Thread(r,"Nocturne-Homebrew-IO").apply{isDaemon=true}}
        private val LOCK=Any()
        private val ART=object:LruCache<String,Bitmap>(16*1024*1024){override fun sizeOf(key:String,b:Bitmap)=b.byteCount}
        private fun <T> immutable(values:Collection<T>):List<T> = Collections.unmodifiableList(ArrayList(values))
        private fun cleanLabel(value:String?,limit:Int)=HomebrewDefinitionPolicy.cleanLabel(value,limit)
        private fun <T> failed(e:Throwable)=CompletableFuture<T>().apply{completeExceptionally(e)}
        private fun fetchHtml(uri:URI,limit:Int)=String(HomebrewDefinitionPolicy.fetch(uri,limit,false),Charsets.UTF_8)
        @JvmStatic @Throws(JSONException::class) fun sanitize(raw:JSONObject)=HomebrewDefinitionPolicy.sanitize(raw)
        @JvmStatic fun storedSource(source:String?)=HomebrewDefinitionPolicy.storedSource(source)
        @JvmStatic fun pageUri(input:String?)=HomebrewDefinitionPolicy.pageUri(input)
        @JvmStatic fun exportUri(input:String?)=HomebrewDefinitionPolicy.exportUri(input)
        @JvmStatic fun artUri(input:String?)=HomebrewDefinitionPolicy.artUri(input)
        private fun parsePage(html:String,uri:URI)=HomebrewDefinitionPolicy.parsePage(html,uri)
        @JvmStatic fun parseExportPage(html:String,uri:URI?)=HomebrewDefinitionPolicy.parseExportPage(html,uri)
        @JvmStatic @Throws(JSONException::class) fun selectedScriptPage(html:String,uri:URI):JSONArray{
            require(uri.path.startsWith("/s/")){"Expected public script"}
            val raw=JSONArray(parseExportPage(html,uri));val metadata=GrimoireData.cloneObj(GrimoireData.meta(raw));metadata.put("id","_meta");metadata.put("catalogue_url",uri.toString());val full=JSONArray().put(metadata)
            for(i in 0 until raw.length()){
                val item=raw.opt(i);if(GrimoireData.idOf(item)=="_meta")continue
                if(item is String){full.put(item);continue};require(item is JSONObject){"Invalid script role"}
                val role=GrimoireData.cloneObj(item);if(role.has("team")&&role.has("ability")&&!role.has("source_url"))role.put("source_url",uri.toString());full.put(role)
            }
            require(full.length()>=2){"No roles in script"};return full
        }
        @JvmStatic fun activeJinxWarnings(data:GrimoireData,selected:Set<String>,seen:MutableSet<String>):List<String>{
            val out=ArrayList<String>();for(id in selected){
                val role=data.role(id)?:continue;if(data.official.containsKey(id))continue;val rows=role.raw.optJSONArray("jinxes")?:continue
                for(i in 0 until rows.length()){
                    val j=rows.optJSONObject(i)?:continue;val other=j.optString("id");val pair=if(id<other)"$id|$other" else "$other|$id";val target=data.role(other)
                    if(other in selected&&target!=null&&seen.add(pair))out.add(role.name+" x "+target.name+": "+j.optString("reason"))
                }
            };return out
        }
        @JvmStatic fun hasJinx(data:GrimoireData,id:String,selected:Set<String>):Boolean{
            for(owner in selected){val role=data.role(owner)?:continue;if(data.official.containsKey(owner))continue;val rows=role.raw.optJSONArray("jinxes")?:continue
                for(i in 0 until rows.length()){val j=rows.optJSONObject(i)?:continue;val other=j.optString("id");if(other in selected&&(owner==id||other==id))return true}}
            return false
        }
        private fun artRefs(definition:JSONObject):List<String>{
            val refs=LinkedHashSet<String>()
            for(v in listOf(definition.opt("image"),definition.opt("art"))){
                if(v is String&&!v.isBlank())refs.add(v)
                else if(v is JSONArray)for(i in 0 until minOf(v.length(),12)){val x=v.opt(i);if(x is String&&!x.isBlank())refs.add(x)}
            }
            return refs.toList()
        }
        private fun artDir(c:Context)=File(c.filesDir,"homebrew_art")
        private fun hash(text:String):String=try{MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}}catch(e:Exception){throw IllegalStateException(e)}
        private fun artFile(c:Context,uri:URI)=File(artDir(c),hash(uri.toString())+".image")
        private fun existingArt(c:Context,uri:URI):File=artFile(c,uri).let{if(it.isFile)it else File(File(c.cacheDir,"homebrew_art"),hash(uri.toString())+".image")}
        @JvmStatic fun withError(r:ImportResult,message:String)=ImportResult(r.imported(),r.duplicates(),r.conflicts(),r.errors()+message)
        @JvmStatic fun firstTrustedArt(def:JSONObject):URI?{for(ref in artRefs(def))try{return artUri(ref)}catch(_:IllegalArgumentException){};return null}
        private fun validArtBounds(bounds:BitmapFactory.Options)=bounds.outMimeType in listOf("image/png","image/webp","image/jpeg")&&bounds.outWidth in 1..2048&&bounds.outHeight in 1..2048&&bounds.outWidth.toLong()*bounds.outHeight<=4_194_304L
        private fun validSavedArtFile(file:File):Boolean{if(!file.isFile||file.length()<=0||file.length()>MAX_ART)return false;val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.absolutePath,bounds);return validArtBounds(bounds)}
        private fun validArtBytes(raw:ByteArray?):Boolean{if(raw==null||raw.isEmpty()||raw.size>MAX_ART)return false;val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(raw,0,raw.size,bounds);return validArtBounds(bounds)}
        @JvmStatic fun durableArtBitmap(context:Context,definition:JSONObject):Bitmap?{
            val uri=firstTrustedArt(definition)?:return null;val file=artFile(context,uri);if(!validSavedArtFile(file))return null
            return decodeFile(file,640)
        }
        private fun decodeFile(file:File,limit:Int):Bitmap?{
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.absolutePath,bounds);if(!validArtBounds(bounds))return null
            var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>limit)sample*=2
            return BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
        }
        @JvmStatic fun artCacheKey(def:JSONObject)=firstTrustedArt(def)?.toString().orEmpty()
        @JvmStatic fun artSampleKey(definition:JSONObject):String=HomebrewArtCache.canonicalOriginal(artCacheKey(definition)).let{if(FULL_ART.get(it)!=null)"$it#full" else it}
        @JvmStatic fun memoryArt(key:String):Bitmap?=ART.get(HomebrewArtCache.canonicalOriginal(key))?.takeUnless{it.isRecycled}
        @JvmStatic fun warmDurableArt(context:Context,uri:URI):Bitmap?{
            val key=HomebrewArtCache.canonicalOriginal(uri.toString());memoryArt(key)?.let{return it};val file=existingArt(context,uri);if(!validSavedArtFile(file))return null
            val b=decodeFile(file,768);if(b!=null){ART.put(key,b);FULL_ART.put(key,true);file.setLastModified(System.currentTimeMillis())};return b
        }
        @JvmStatic fun cachedArt(context:Context,definition:JSONObject):Bitmap?{
            val uri=firstTrustedArt(definition)?:return null;val key=uri.toString()
            return memoryArt(key)?:warmDurableArt(context,uri)?:HomebrewArtCache.get(context).hit(key)
        }
    }
}
