package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.content.res.ColorStateList
import android.util.AtomicFile
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.zip.GZIPInputStream
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Verified official character pages: private bundled assets with atomic monotonic updates. */
internal object OfficialAlmanacs {
    const val MAX_ROLES=512
    const val MAX_DISK=128L*1024*1024
    @JvmField val IO:ExecutorService=executor("official-almanacs")
    @JvmField val UPDATES:ExecutorService=executor("official-almanac-updates")
    private val DISK_LOCK=Any()
    private fun executor(name:String)=Executors.newSingleThreadExecutor{r->Thread(r,name).apply{isDaemon=true}}
    fun interface Provider { @Throws(Exception::class) fun retrieve(title:String):JSONObject }
    @JvmField val LIVE=Provider{title->WikiClient.request(WikiClient.articleUrl(title))}

    data class Snapshot(val article:WikiClient.Article,val fetchedAt:Long?)
    class Store(context:Context){
        @JvmField val dir=File(context.filesDir,"official-almanacs-v1")
        private val context=context.applicationContext
        companion object {
            private const val BUNDLED="official-almanacs-v1/"
            // Recorded in docs/private-official-almanac-manifest.json, not the app install/build date.
            private val BUNDLED_FETCHED_AT=java.time.Instant.parse("2026-12-31T08:47:48Z").toEpochMilli()
            @JvmStatic @Throws(Exception::class)
            fun key(title:String):String {
                val t=WikiClient.title(title)?:throw IOException("Invalid title")
                return MessageDigest.getInstance("SHA-256").digest(t.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
                    .joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
            }
            private fun sectionKinds(article:WikiClient.Article):EnumSet<WikiClient.Semantic>{
                val result=EnumSet.noneOf(WikiClient.Semantic::class.java)
                article.blocks.forEach{result.add(it.semantic);result.add(it.section)}
                article.sections.forEach{result.add(it.semantic)}
                return result
            }
        }
        @Throws(Exception::class) fun file(title:String)=File(dir,key(title)+".json")
        private fun norm(s:String)=s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"),"")
        private fun check(title:String,json:JSONObject):WikiClient.Article {
            val article=WikiClient.parseArticle(json)
            if(norm(title)!=norm(article.title))throw IOException("Unexpected character page")
            return article
        }
        private fun checkedStream(title:String,input:InputStream):WikiClient.Article {
            val out=ByteArrayOutputStream();val bytes=ByteArray(8192)
            while(true){
                val n=input.read(bytes);if(n==-1)break
                if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
                if(out.size()+n>WikiClient.MAX_BYTES)throw IOException("Almanac too large")
                out.write(bytes,0,n)
            }
            return check(title,JSONObject(String(out.toByteArray(),Charsets.UTF_8)))
        }
        private fun asset(title:String)=BUNDLED+key(title)+".json.gz"
        fun readSnapshot(title:String):Snapshot? {
            val local=synchronized(DISK_LOCK){try{val target=file(title);val article=AtomicFile(target).openRead().use{checkedStream(title,it)};Snapshot(article,target.lastModified().takeIf{it>0L})}catch(_:Exception){null}}
            if(Thread.currentThread().isInterrupted)return local
            val bundled=try{context.assets.open(asset(title)).use{raw->GZIPInputStream(raw).use{Snapshot(checkedStream(title,it),BUNDLED_FETCHED_AT)}}}catch(_:Exception){null}
            return when {local==null->bundled;bundled==null||local.article.revision>=bundled.article.revision->local;else->bundled}
        }
        fun read(title:String):WikiClient.Article?=readSnapshot(title)?.article
        @Throws(Exception::class) fun update(title:String,provider:Provider):Boolean {
            val previous=read(title)
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            val reply=provider.retrieve(title)
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            val candidate=check(title,reply)
            if(previous!=null&&candidate.revision<=previous.revision)return false
            if(previous!=null){
                val oldSections=sectionKinds(previous);val newSections=sectionKinds(candidate)
                for(required in arrayOf(WikiClient.Semantic.SUMMARY,WikiClient.Semantic.HOW_TO_RUN,WikiClient.Semantic.EXAMPLE)){
                    if(oldSections.contains(required)&&!newSections.contains(required))throw IOException("Updated article misses an existing almanac section")
                }
            }
            val stored=write(title,reply)
            val now=System.currentTimeMillis();WikiClient.CACHE.put(title,stored,now,readSnapshot(title)?.fetchedAt ?: 0L,true)
            return true
        }
        @Synchronized fun exists(title:String):Boolean {
            return try{
                val f=file(title)
                if(f.isFile&&f.length()>0&&f.length()<=WikiClient.MAX_BYTES)true
                else context.assets.open(asset(title)).use{true}
            }catch(_:Exception){false}
        }
        @Throws(Exception::class) fun write(title:String,json:JSONObject):WikiClient.Article {
            val a=check(title,json);val bytes=json.toString().toByteArray(Charsets.UTF_8)
            if(bytes.size>WikiClient.MAX_BYTES)throw IOException("Almanac too large")
            return synchronized(DISK_LOCK){
                val latest=read(title)
                if(latest!=null&&latest.revision>=a.revision)return@synchronized latest
                if(!dir.isDirectory&&!dir.mkdirs())throw IOException("Cannot create offline storage")
                val target=file(title)
                val size=dir.listFiles()?.filter{it.isFile&&it!=target}?.sumOf{it.length()}?:0L
                if(size+bytes.size>MAX_DISK)throw IOException("Offline storage limit reached")
                val atomic=AtomicFile(target)
                val out=atomic.startWrite()
                try{out.write(bytes);atomic.finishWrite(out)}catch(e:Exception){atomic.failWrite(out);throw e}
                a
            }
        }
        @Throws(Exception::class) fun load(title:String,provider:Provider):WikiClient.Article {
            read(title)?.let{return it}
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            val data=provider.retrieve(title)
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            return write(title,data)
        }
    }
    @JvmStatic fun roster(data:GrimoireData):List<String>{
        val names=LinkedHashSet<String>()
        for(r in data.official.values){val name=WikiClient.title(r.name);if(name!=null&&names.size<MAX_ROLES)names.add(name)}
        return ArrayList(names)
    }
    fun interface Progress {fun update(done:Int,total:Int,failed:Int,name:String)}
    @JvmStatic @Throws(InterruptedException::class)
    fun batch(store:Store,roster:List<String>,source:Provider,progress:Progress,pauseMs:Long){
        var done=0;var failed=0;var streak=0
        val total=minOf(MAX_ROLES,roster.size)
        for(i in 0 until total){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val name=roster[i];val cached=store.read(name)!=null
            try{if(!cached)store.load(name,source);done++;streak=0}
            catch(_:Exception){if(Thread.currentThread().isInterrupted)throw InterruptedException();failed++;streak++}
            progress.update(done,total,failed,name)
            if(streak>=3)break
            if(!cached&&pauseMs>0)Thread.sleep(pauseMs)
        }
    }
    fun interface UpdateProgress {fun update(checked:Int,total:Int,changed:Int,failed:Int,title:String)}
    @JvmStatic @Throws(InterruptedException::class)
    fun batchUpdate(store:Store,roles:List<String>,source:Provider,progress:UpdateProgress,pauseMs:Long){
        var checked=0;var changed=0;var failed=0;var streak=0
        val total=minOf(MAX_ROLES,roles.size)
        for(i in 0 until total){
            if(Thread.currentThread().isInterrupted)throw InterruptedException()
            val name=roles[i]
            try{if(store.update(name,source))changed++;streak=0}
            catch(_:Exception){if(Thread.currentThread().isInterrupted)throw InterruptedException();failed++;streak++}
            checked++;progress.update(checked,total,changed,failed,name)
            if(streak>=3)break
            if(pauseMs>0)Thread.sleep(pauseMs)
        }
    }
    @JvmStatic fun showDownload(h:MainActivity){
        h.openBottom("Update almanacs",440){l->
            val store=Store(h);val roles=roster(h.data);val n=roles.count(store::exists)
            h.add(l,h.text("Official character pages",18f,GOLD,true),-1,-2,0)
            h.add(l,h.text("Available offline from installation. Check the official Wiki for newer revisions. Existing pages stay available if a check fails.",14f,MUTED,false),-1,-2,8)
            val bar=ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal).apply{
                max=roles.size;progress=0;progressTintList=ColorStateList.valueOf(GOLD)
            }
            h.add(l,bar,-1,14,14)
            val status=h.text("$n / ${roles.size} available offline",14f,TEXT,false);h.add(l,status,-1,-2,7)
            val action=h.pill("Check for updates",true,Runnable{});IconGlyph.apply(action,"rotate-cw",ON_ACCENT,18,true);h.add(l,action,-1,48,12)
            var job:Future<*>?=null;var generation=0
            action.setOnClickListener{
                if(job!=null){generation++;job?.cancel(true);job=null;status.text="Paused · existing pages retained";action.text="Check For Updates";return@setOnClickListener}
                val gen=++generation;action.text="Pause Updates";status.text="Checking official Wiki…";bar.progress=0
                job=UPDATES.submit{
                    var lastChecked=0;var lastChanged=0;var lastFailed=0
                    try{
                        batchUpdate(store,roles,LIVE,UpdateProgress{checked,total,changed,failed,name->
                            lastChecked=checked;lastChanged=changed;lastFailed=failed
                            h.runOnUiThread{
                                if(gen==generation&&l.isAttachedToWindow){bar.progress=checked
                                    status.text="$checked / $total checked · $changed updated"+(if(failed>0)" · $failed unavailable" else "")+" · "+name}
                            }
                        },350)
                    }catch(_:InterruptedException){return@submit}
                    h.runOnUiThread{
                        if(gen!=generation||!l.isAttachedToWindow)return@runOnUiThread
                        job=null;status.text="$lastChecked / ${roles.size} checked · $lastChanged updated"+(if(lastFailed>0)" · $lastFailed unavailable" else "")+(if(lastChecked<roles.size)" · Check again when connected" else "")
                        action.text="Check For Updates"
                    }
                }
            }
            l.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View)=Unit
                override fun onViewDetachedFromWindow(v:View){generation++;job?.cancel(true);job=null}
            })
        }
    }
    /** Native lazy binding: read the bundled article once for flavour, materialize sections on selection. */
    @JvmStatic fun bind(h:MainActivity,role:GrimoireData.Role,host:LinearLayout,overviewFlavour:LinearLayout,
                       almanacFlavour:LinearLayout,contents:LinearLayout,referenceAnchor:View):Runnable {
        val official=h.data.official[role.id]?:return Runnable{}
        val title=official.name;val store=Store(h);val block=h.vertical().apply{tag="official-almanac"}
        h.add(host,block,-1,-2,0)
        val status=h.text("Reading offline almanac…",13f,MUTED,false);h.add(block,status,-1,-2,0)
        var job:Future<*>?=null;var gen=0;var selected=false;var drawn=false;var failed=false
        var article:WikiClient.Article?=null;var fetchedAt:Long?=null
        lateinit var request:Runnable
        val publish=Runnable {
            if(!selected||drawn)return@Runnable
            val result=article
            if(result==null&&!failed)return@Runnable
            block.removeAllViews()
            if(result!=null){
                WikiUi.renderAlmanac(h,role,result,block,contents,referenceAnchor)
                AlmanacPresentation.attribution(h,block,result.revision,"Available offline",fetchedAt)
                drawn=true
            }else{
                h.add(block,h.text("Official almanac unavailable offline",15f,GOLD,true),-1,-2,5)
                h.add(block,h.text("Built-in ability, reminders and night order remain available offline.",13f,MUTED,false),-1,-2,8)
                val retry=h.pill("Download this page",true){
                    failed=false;drawn=false;block.removeAllViews();h.add(block,status,-1,-2,0)
                    status.text="Downloading official almanac…";status.tag="online";request.run()
                }
                IconGlyph.apply(retry,"download",ON_ACCENT,18,true);h.add(block,retry,-1,48,8)
                drawn=true
            }
            h.refitCharacterSheet(block)
        }
        request=Runnable{
            if(job!=null||article!=null)return@Runnable
            val token=++gen;val online=status.tag=="online";status.tag=null
            job=IO.submit{
                val ready=try{if(online)store.load(title,LIVE);store.readSnapshot(title)}catch(_:Exception){null}
                h.runOnUiThread{
                    if(token!=gen||!overviewFlavour.isAttachedToWindow)return@runOnUiThread
                    job=null;article=ready?.article;fetchedAt=ready?.fetchedAt;failed=ready==null;drawn=false
                    if(ready!=null){
                        overviewFlavour.removeAllViews();almanacFlavour.removeAllViews()
                        AlmanacPresentation.flavour(h,ready.article,overviewFlavour);AlmanacPresentation.flavour(h,ready.article,almanacFlavour)
                        h.refitCharacterSheet(overviewFlavour)
                    }
                    publish.run()
                }
            }
        }
        overviewFlavour.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){if(article==null&&!failed)overviewFlavour.post(request)}
            override fun onViewDetachedFromWindow(v:View){gen++;job?.cancel(true);job=null}
        })
        if(overviewFlavour.isAttachedToWindow)overviewFlavour.post(request)
        return Runnable{
            selected=true
            if(article==null&&!failed&&job==null&&overviewFlavour.isAttachedToWindow)request.run()
            publish.run()
        }
    }
}
