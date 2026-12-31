package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.AtomicFile
import android.widget.LinearLayout
import android.widget.ProgressBar
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

/** Data-only refresh from the publisher's documented public Toolmaker Resources.
 * No public game or private Storyteller content is sent over the connection. */
internal object OfficialContentUpdates {
    private const val ORIGIN="https://release.botc.app/resources/"
    private const val MAX_ART=2*1024*1024
    private const val MAX_ART_DISK=128L*1024*1024
    private const val DATA_LIMIT=2*1024*1024
    private const val DAY=24L*60*60*1000
    private val assetName=Regex("characters/[a-z0-9][a-z0-9_-]{0,130}\\.webp")
    private val safePath=Regex("(?:data/(?:roles|nightsheet|jinxes)\\.json|characters/[a-z0-9][a-z0-9_-]{0,119}/[a-z0-9][a-z0-9_-]{0,130}\\.webp)")
    private val worker=Executors.newSingleThreadExecutor{job->Thread(job,"Nocturne-official-content").apply{isDaemon=true}}
    private val busy=AtomicBoolean(false)
    private val diskLock=Any()
    private fun dir(context:Context)=File(context.filesDir,"official-content-v1")
    private fun cache(context:Context)=File(dir(context),"catalogue.json")
    private fun prefs(context:Context)=context.getSharedPreferences("nocturne_official_content",Context.MODE_PRIVATE)

    fun interface Provider { @Throws(IOException::class) fun get(path:String,limit:Int):ByteArray }
    @JvmField val LIVE=Provider(::fetch)
    data class Result(val additions:Int,val total:Int,val missingArt:Int,val blocked:Int)
    private fun bounded(input:InputStream,max:Int):ByteArray{
        val b=ByteArray(8192);val out=ByteArrayOutputStream()
        while(true){val n=input.read(b);if(n<0)break;if(out.size()+n>max)throw IOException("Official response exceeds limit");out.write(b,0,n)}
        return out.toByteArray()
    }
    private fun fetch(path:String,max:Int):ByteArray{
        if(!safePath.matches(path))throw IOException("Unrecognized publisher resource")
        val c=URL(ORIGIN+path).openConnection() as HttpsURLConnection
        c.instanceFollowRedirects=false;c.connectTimeout=6500;c.readTimeout=8000;c.requestMethod="GET"
        c.setRequestProperty("Accept",if(path.endsWith(".json"))"application/json" else "image/webp")
        c.setRequestProperty("Accept-Encoding","identity")
        c.setRequestProperty("User-Agent","Nocturne official catalogue")
        return try {
            if(c.responseCode!=200||c.contentLengthLong>max)throw IOException("Official resource unavailable")
            val mime=c.contentType.orEmpty().substringBefore(';').trim().lowercase()
            if(if(path.endsWith(".json"))mime!="application/json" else mime!="image/webp")throw IOException("Unexpected official resource media type")
            c.inputStream.use{bounded(it,max)}
        } finally {c.disconnect()}
    }
    private fun source(provider:Provider)=OfficialReleaseCatalog.parse(
        JSONArray(provider.get("data/roles.json",DATA_LIMIT).decodeToString()),
        JSONObject(provider.get("data/nightsheet.json",DATA_LIMIT).decodeToString()),
        JSONArray(provider.get("data/jinxes.json",DATA_LIMIT).decodeToString()))
    private fun bundled(context:Context)=source(Provider{path,limit->context.assets.open(path).use{bounded(it,limit)}})
    private fun stored(context:Context):OfficialReleaseCatalog.Release?=synchronized(diskLock){
        try{
            AtomicFile(cache(context)).openRead().use{
                OfficialReleaseCatalog.parseEnvelope(JSONObject(bounded(it,OfficialReleaseCatalog.MAX_BYTES).decodeToString()))
            }
        }catch(_:Exception){null}
    }
    private fun persist(context:Context,release:OfficialReleaseCatalog.Release){
        val bytes=release.json().toString().toByteArray(Charsets.UTF_8)
        if(bytes.size>OfficialReleaseCatalog.MAX_BYTES)throw IOException("Official catalogue exceeds disk limit")
        synchronized(diskLock){
            val target=cache(context)
            if(!target.parentFile!!.isDirectory&&!target.parentFile!!.mkdirs())throw IOException("Official cache unavailable")
            val atomic=AtomicFile(target);val stream=atomic.startWrite()
            try{stream.write(bytes);atomic.finishWrite(stream)}catch(e:Exception){atomic.failWrite(stream);throw e}
        }
    }

    /** Determine which existing homebrew IDs cannot be reclassified by a future publisher release.
     * Saved and archived scripts are inspected as local, inert JSON. */
    private fun collisionIds(context:Context,known:Map<String,JSONObject>):Set<String>{
        val blocked=HashSet<String>()
        val prefs=context.getSharedPreferences("pg_native_v2",Context.MODE_PRIVATE)
        fun script(array:JSONArray?){
            if(array==null)return
            for(i in 0 until array.length()){
                val r=array.optJSONObject(i)?:continue
                val id=r.optString("id")
                if(id.isBlank()||id=="_meta"||!r.has("ability"))continue
                val recognised=known[id]
                if(recognised==null||r.optString("name")!=recognised.optString("name")||
                    r.optString("team")!=recognised.optString("team")||r.optString("ability")!=recognised.optString("ability"))blocked.add(id.lowercase())
            }
        }
        // A malformed saved game never gets rewritten here. Recovery remains MainActivity's job.
        try{
            val raw=prefs.getString("state",null)
            if(raw!=null){
                val state=JSONObject(raw)
                script(state.optJSONArray("publicScript"))
                state.optJSONArray("library")?.let{for(i in 0 until it.length())script(it.optJSONArray(i))}
                state.optJSONArray("archives")?.let{for(i in 0 until it.length())script(it.optJSONObject(i)?.optJSONArray("publicScript"))}
            }
        }catch(_:Exception){/* Existing recovery state is not modified */}
        try{
            val saved=context.getSharedPreferences("nocturne_homebrew_catalog",Context.MODE_PRIVATE).getString("entries_v1","[]")
            val rows=JSONArray(saved?: "[]")
            for(i in 0 until rows.length()){
                val id=rows.optJSONObject(i)?.optJSONObject("definition")?.optString("id").orEmpty()
                if(id.isNotEmpty())blocked.add(id.lowercase())
            }
        }catch(_:Exception){}
        return blocked
    }

    /** Used on next Activity creation, with bundled data taking precedence.
     * Existing role definitions remain exactly those in the app's prior catalogue. */
    fun additions(context:Context,base:RoleRepository.Bundled):RoleRepository.Bundled{
        val saved=stored(context)?:return base
        return try{
            val old=OfficialReleaseCatalog.parse(JSONArray(base.roles.values.map{it.raw}),
                JSONObject().put("firstNight",JSONArray(base.first)).put("otherNight",JSONArray(base.other)),base.jinxes)
            val accepted=OfficialReleaseCatalog.add(old,saved,collisionIds(context,saved.roles))
            val roles=LinkedHashMap(base.roles)
            for((id,raw) in accepted.roles)if(!roles.containsKey(id))roles[id]=GrimoireData.Role(raw)
            if(roles.size==base.roles.size)base else RoleRepository.Bundled(roles,accepted.first.toMutableList(),accepted.other.toMutableList(),accepted.jinxes)
        }catch(_:Exception){base}
    }

    private fun artPath(context:Context,asset:String):File? =
        if(assetName.matches(asset)) File(File(dir(context),"art"),asset.substringAfterLast('/')) else null
    @JvmStatic fun readArt(context:Context,asset:String):ByteArray?{
        val f=artPath(context,asset)?:return null
        if(!f.isFile||f.length() !in 12..MAX_ART.toLong())return null
        return try{f.inputStream().use{bounded(it,MAX_ART)}}catch(_:IOException){null}
    }
    fun bitmap(context:Context,asset:String):Bitmap?{
        val bytes=readArt(context,asset)?:return null
        return BitmapFactory.decodeByteArray(bytes,0,bytes.size)
    }
    private fun storeArt(context:Context,asset:String,bytes:ByteArray){
        if(bytes.size !in 12..MAX_ART||!bytes.copyOfRange(0,4).contentEquals("RIFF".toByteArray())||
            !bytes.copyOfRange(8,12).contentEquals("WEBP".toByteArray()))throw IOException("Invalid official character icon")
        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        if(opts.outWidth !in 1..1024||opts.outHeight !in 1..1024)throw IOException("Invalid official character icon dimensions")
        val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:throw IOException("Invalid character icon")
        decoded.recycle()
        val target=artPath(context,asset)?:throw IOException("Invalid official character path")
        synchronized(diskLock){
            val parent=target.parentFile!!
            if(!parent.isDirectory&&!parent.mkdirs())throw IOException("Official artwork unavailable")
            val used=parent.listFiles()?.filter{it.isFile&&it!=target}?.sumOf{it.length()}?:0L
            if(used+bytes.size>MAX_ART_DISK)throw IOException("Official art storage limit reached")
            val file=AtomicFile(target);val stream=file.startWrite()
            try{stream.write(bytes);file.finishWrite(stream)}catch(e:Exception){file.failWrite(stream);throw e}
        }
    }

    /** Three manifests form one validated transaction. No old cache is removed on an error.
     * Art retrieval is independently retryable; previously cached icons remain durable. */
    @JvmStatic fun refresh(context:Context,provider:Provider,includeAlmanacs:Boolean=true):Result{
        val base=bundled(context)
        val old=stored(context)?.let{OfficialReleaseCatalog.add(base,it)}?:base
        val latest=source(provider)
        val blocked=collisionIds(context,old.roles)
        val next=OfficialReleaseCatalog.add(old,latest,blocked)
        if(next.roles.size>old.roles.size)persist(context,next)
        val extras=next.roles.keys-base.roles.keys
        var missingArt=0
        for(id in extras){
            if(id in blocked)continue
            val role=next.roles.getValue(id);val edition=role.getString("edition")
            val suffix=when(role.getString("team")){
                "fabled","loric"->listOf(".webp")
                "traveller"->listOf(".webp","_g.webp","_e.webp")
                else->listOf("_g.webp","_e.webp")
            }
            for(s in suffix){
                val asset="characters/$id$s"
                if(readArt(context,asset)!=null)continue
                try{storeArt(context,asset,provider.get("characters/$edition/$id$s",MAX_ART))}
                catch(_:Exception){missingArt++}
            }
            if(includeAlmanacs)try {
                val title=role.getString("name");val store=OfficialAlmanacs.Store(context)
                if(!store.exists(title))store.load(title,OfficialAlmanacs.LIVE)
            } catch(_:Exception){/* Text remains available in Glossary and the almanac can retry. */}
        }
        return Result(next.roles.size-old.roles.size,next.roles.size,missingArt,latest.roles.keys.count{it in blocked&&it !in old.roles})
    }

    private fun online(context:Context):Boolean=try{
        val cm=context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities=cm.getNetworkCapabilities(cm.activeNetwork)
        capabilities!=null&&capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }catch(_:Exception){false}
    private fun request(context:Context,result:(Result?,String?)->Unit){
        val app=context.applicationContext
        if(!online(app)){result(null,"Connect to the internet to check");return}
        if(!busy.compareAndSet(false,true)){result(null,"Official catalogue check already running");return}
        prefs(app).edit().putLong("last_attempt",System.currentTimeMillis()).apply()
        worker.execute{
            try{
                val r=refresh(app,LIVE,true);prefs(app).edit().putLong("last_success",System.currentTimeMillis()).apply()
                result(r,null)
            }catch(_:Exception){result(null,"Check unavailable · local catalogue retained")}
            finally{busy.set(false)}
        }
    }
    /** Never block startup or check repeatedly. Once per day on a validated connection. */
    @JvmStatic fun maybeCheck(h:MainActivity){
        val app=h.applicationContext
        val previous=prefs(app).getLong("last_attempt",0)
        val now=System.currentTimeMillis()
        if(previous>0&&now>=previous&&now-previous<DAY)return
        if(!online(app))return
        request(app){r,_->if(r!=null&&r.additions>0)h.runOnUiThread{
            if(!h.isFinishing&&!h.isDestroyed)h.toast("${r.additions} new official characters ready · reopen Nocturne")
        }}
    }

    /** Edition names aren't part of roles.json; do not invent a published title. The exact source code
     * appears until the edition's actual named script is available through botcscripts.com. */
    @JvmStatic fun newEditionScripts(data:GrimoireData):List<JSONArray>{
        return OfficialReleaseCatalog.newEditionGroups(data.official.values).map{(edition,roles)->
            JSONArray().put(JSONObject().put("id","_meta").put("name","Official edition · $edition")
                .put("author","The Pandemonium Institute").put("script_type","Full").put("notes","Publisher edition key: $edition")).apply{
                roles.forEach{put(JSONObject(it.raw.toString()))}
            }
        }
    }
    @JvmStatic fun showEditions(h:MainActivity){
        h.openBottom("New official editions",420){l->
            val scripts=newEditionScripts(h.data)
            if(scripts.isEmpty())h.add(l,h.text("No new complete edition groups in the downloaded catalogue.",14f,MainActivity.MUTED,false),-1,-2,5)
            for(s in scripts){
                val row=h.row();val title=GrimoireData.meta(s).optString("name")
                row.addView(h.pill(title,false){h.usePublicScript(s)},LinearLayout.LayoutParams(0,h.dp(48f),1f))
                row.addView(h.vectorButton("book-marked","Save $title"){h.savePublicScript(s)},h.lp(48,48))
                h.add(l,row,-1,-2,6)
            }
        }
    }
    @JvmStatic fun show(h:MainActivity){
        h.openBottom("Update official content",440){l->
            h.add(l,h.text("${h.data.official.size} official characters available offline",17f,MainActivity.GOLD,true),-1,-2,0)
            h.add(l,h.text("New characters, edition groups and artwork are checked daily online. Existing games retain their character definitions. New content appears after reopening Nocturne.",13f,MainActivity.MUTED,false),-1,-2,7)
            val bar=ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal).apply{isIndeterminate=true;indeterminateTintList=ColorStateList.valueOf(MainActivity.GOLD);visibility=android.view.View.GONE}
            h.add(l,bar,-1,10,8)
            val status=h.text("Source: official Toolmaker Resources",12f,MainActivity.MUTED,false)
            h.add(l,status,-1,-2,6)
            val action=h.pill("Check now",true,Runnable{})
            action.setOnClickListener{
                action.isEnabled=false;bar.visibility=android.view.View.VISIBLE;status.text="Checking release catalogue…"
                request(h){r,error->h.runOnUiThread{
                    if(!l.isAttachedToWindow)return@runOnUiThread
                    action.isEnabled=true;bar.visibility=android.view.View.GONE
                    status.text=when{
                        error!=null->error
                        r==null->"Local catalogue retained"
                        else->"${r.total} verified characters · "+(if(r.additions==0)"no new IDs" else "${r.additions} new; reopen Nocturne")+
                            (if(r.missingArt>0)" · ${r.missingArt} icons will retry" else "")+(if(r.blocked>0)" · ${r.blocked} existing homebrew IDs retained" else "")
                    }
                }}
            }
            h.add(l,action,-1,48,8)
            if(newEditionScripts(h.data).isNotEmpty())h.add(l,h.pill("New official editions",false){showEditions(h)},-1,48,8)
        }
    }
}
