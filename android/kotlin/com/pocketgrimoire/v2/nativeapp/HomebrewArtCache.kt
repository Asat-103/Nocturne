@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.io.*
import java.lang.ref.WeakReference
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicLong

/** Bounded public preview artwork cache, separate from durable saved definitions. */
class HomebrewArtCache(private val dir:File,private val fetcher:Fetcher){
    fun interface Fetcher{@Throws(Exception::class) fun fetch(url:String):ByteArray?}
    class Entry(@JvmField val bitmap:Bitmap,@JvmField val fetched:Long)
    class DiskData(@JvmField val bytes:ByteArray,@JvmField val fetched:Long)
    private var lastTrim=0L
    private val pendingBytes=ConcurrentHashMap<String,CompletableFuture<DiskData?>>()
    private val memory=object:LruCache<String,Entry>(MEMORY_BYTES){
        override fun sizeOf(key:String,e:Entry)=e.bitmap.allocationByteCount
    }
    private fun memoryKey(url:String):String {
        // Preserve the directory's explicit versioned thumbnail key. Its
        // currently displayed image also satisfies the unversioned script URL.
        if(url.contains("?v="))return url
        return canonicalOriginal(url)
    }
    private fun remember(url:String,entry:Entry){
        val key=memoryKey(url)
        memory.put(key,entry)
        val original=canonicalOriginal(url)
        if(original!=key)memory.put(original,entry)
    }
    fun hit(url:String?):Bitmap?{
        if(url.isNullOrEmpty())return null
        val key=memoryKey(url)
        val e=memory.get(key)?:return null
        if(!fresh(e.fetched)){memory.remove(key);return null}
        return e.bitmap
    }
    /** Discovery and explicit scripts use the same small public thumbnails.
     * Disk lookups and network decoding are performed only on artwork workers.
     * Exact originals remain distinct on disk for durable retention. */
    fun loadRolePreview(uri:URI):Bitmap? {
        val original=uri.toString()
        hit(original)?.let{return it}
        // Original already being downloaded by another consumer: join it
        // instead of starting a second transfer.
        if(pendingBytes.containsKey(original))return load(original,true)
        load(original,false)?.let{return it}
        val thumb=thumbnail(uri)
        if(thumb!=null)try{load(thumb,true)?.let{return it}}
        catch(e:InterruptedException){throw e}catch(_:Exception){}
        // Missing thumbnails and non-thumbnail wiki art still work.
        return load(original,true)
    }
    fun file(url:String)=File(dir,key(url)+".img")
    @Synchronized private fun readFile(url:String):DiskData?{
        val f=file(url)
        if(!f.isFile)return null
        return try{
            DataInputStream(BufferedInputStream(FileInputStream(f))).use{input->
                if(f.length()>FILE_MAX+16||input.readInt()!=MAGIC)throw IOException("Invalid preview")
                val fetched=input.readLong();val n=input.readInt()
                if(!fresh(fetched)||n<=0||n>FILE_MAX||f.length()!=16L+n)throw IOException("Expired preview")
                val raw=ByteArray(n);input.readFully(raw);f.setLastModified(System.currentTimeMillis())
                DiskData(raw,fetched)
            }
        }catch(_:Exception){f.delete();null}
    }
    @Synchronized private fun writeFile(url:String,raw:ByteArray?,fetched:Long){
        if(raw==null||raw.size>FILE_MAX||Thread.currentThread().isInterrupted)return
        var tmp:File?=null
        try{
            if(!dir.isDirectory&&!dir.mkdirs())return
            val temporary=File.createTempFile("art-",".tmp",dir);tmp=temporary
            DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use{out->
                out.writeInt(MAGIC);out.writeLong(fetched);out.writeInt(raw.size);out.write(raw)
            }
            if(Thread.currentThread().isInterrupted)return
            val target=file(url)
            if(!temporary.renameTo(target)){target.delete();if(!temporary.renameTo(target))return}
            tmp=null;trim()
        }catch(_:IOException){}finally{tmp?.delete()}
    }
    private data class DiskEntry(val file:File,val touched:Long,val bytes:Long)
    @Synchronized fun trim(){
        val listing=dir.listFiles()?:return
        val files=ArrayList<DiskEntry>()
        for(f in listing){
            if(!f.isFile||!DISK_NAME.matches(f.name))continue
            val keep=try{DataInputStream(FileInputStream(f)).use{it.readInt()==MAGIC&&fresh(it.readLong())&&f.length()<=FILE_MAX+16}}
                catch(_:IOException){false}
            if(!keep){f.delete();continue}
            files.add(DiskEntry(f,f.lastModified(),f.length()))
        }
        files.sortWith(compareBy<DiskEntry>{it.touched}.thenBy{it.file.name})
        var remain=files.size;var total=files.sumOf{it.bytes}
        for(entry in files){
            if(remain<=FILE_COUNT&&total<=DISK_BYTES)break
            if(entry.file.delete()){remain--;total-=entry.bytes}
        }
    }
    @Synchronized private fun maybeTrim(){
        val now=SystemClock.elapsedRealtime()
        if(lastTrim==0L||now-lastTrim>3600000){lastTrim=maxOf(1L,now);trim()}
    }
    @Throws(Exception::class) fun load(url:String,network:Boolean):Bitmap?{
        if(Thread.currentThread().isInterrupted)return null
        maybeTrim();hit(url)?.let{return it}
        val disk=readFile(url)
        if(disk!=null){
            val bitmap=decode(disk.bytes)
            if(bitmap!=null){remember(url,Entry(bitmap,disk.fetched));return bitmap}
            file(url).delete()
        }
        if(!network||Thread.currentThread().isInterrupted)return null
        return loadShared(url)
    }
    private fun loadShared(url:String):Bitmap?{
        val own=CompletableFuture<DiskData?>()
        val prior=pendingBytes.putIfAbsent(url,own)
        if(prior!=null){
            val stored=prior.get()
            hit(url)?.let{return it}
            if(stored==null)return null
            return decode(stored.bytes)?.also{remember(url,Entry(it,stored.fetched))}
        }
        try{
            val raw=fetcher.fetch(url)
            if(Thread.currentThread().isInterrupted)throw InterruptedIOException()
            val b=decode(raw)
            if(b!=null&&raw!=null){
                val now=System.currentTimeMillis();remember(url,Entry(b,now));writeFile(url,raw,now)
                own.complete(DiskData(raw,now))
            }else own.complete(null)
            return b
        }catch(e:Exception){own.completeExceptionally(e);throw e}finally{pendingBytes.remove(url,own)}
    }
    /** Exact original URL only: thumbnails never satisfy permanent retention. */
    fun rawExact(url:String):ByteArray?{
        readFile(url)?.let{return it.bytes}
        val loading=pendingBytes[url]
        if(loading!=null)try{return loading.get(6,TimeUnit.SECONDS)?.bytes}
        catch(_:InterruptedException){Thread.currentThread().interrupt()}catch(_:Exception){}
        return null
    }
    fun clearMemory(){memory.evictAll()}

    class Page(@JvmField val cache:HomebrewArtCache){
        @JvmField val main=Handler(Looper.getMainLooper())
        @JvmField val current=LinkedHashSet<String>()
        @JvmField val jobs=HashMap<String,Job>()
        @JvmField val failed=HashSet<String>()
        @JvmField val retryScheduled=HashSet<String>()
        @JvmField val retries=HashMap<String,Int>()
        @JvmField val targets=HashMap<String,MutableList<WeakReference<Preview>>>()
        @JvmField var network=true
        @JvmField var attached=false
        fun activate(){attached=true}
        private fun network(online:Boolean){
            if(online&&!network){
                failed.clear()
                val stale=jobs.keys.toList().filter{jobs[it]?.online==false}.mapNotNull{jobs.remove(it)}
                stale.forEach{IO.remove(it)};stale.forEach{it.cancel(true)}
            }
            network=online
        }
        fun page(rows:List<HomebrewIndex.Card>,online:Boolean)=pageKeys(rows.map{it.thumb},online)
        fun pageKeys(keys:Collection<String?>,online:Boolean){
            network(online)
            val next=LinkedHashSet<String>()
            for(key in keys)if(!key.isNullOrEmpty()&&next.size<HomebrewIndex.PAGE_SIZE)next.add(key)
            val obsolete=jobs.keys.toList().filter{it !in next}.mapNotNull{jobs.remove(it)}
            obsolete.forEach{IO.remove(it)};obsolete.forEach{it.cancel(true)}
            targets.keys.retainAll(next);failed.retainAll(next);retryScheduled.retainAll(next);retries.keys.retainAll(next)
            current.clear();current.addAll(next);current.forEach(::request)
        }
        fun retry(online:Boolean){network(online);failed.clear();retries.clear();current.forEach(::request)}
        fun detach(){
            attached=false
            jobs.values.forEach{IO.remove(it)};jobs.values.forEach{it.cancel(true)}
            jobs.clear();current.clear();failed.clear();targets.clear();retryScheduled.clear();retries.clear()
        }
        fun bind(v:Preview,url:String?){
            v.url=url
            if(url.isNullOrEmpty()){v.unavailable(false);return}
            val hit=cache.hit(url)
            if(hit!=null){v.ready(hit,false);return}
            if(url in failed)v.unavailable(true)else v.pending()
            if(url !in current)return
            val refs=targets.getOrPut(url){ArrayList()}
            refs.removeAll{it.get()==null};while(refs.size>=8)refs.removeAt(0)
            refs.add(WeakReference(v));request(url)
            val active=jobs[url]
            if(active!=null&&active.rank!=0&&IO.remove(active)){
                active.rank=0;IO.queue.offer(active)
            }
        }
        private fun deliver(url:String,bitmap:Bitmap?){
            val refs=if(bitmap==null)targets[url]else targets.remove(url)
            refs?.forEach{ref->
                val v=ref.get()
                if(v!=null&&url==v.url){if(bitmap==null)v.unavailable(true)else v.ready(bitmap,true)}
            }
        }
        private fun request(url:String){
            if(!attached||url !in current||url in jobs||url in failed||url in retryScheduled)return
            cache.hit(url)?.let{deliver(url,it);return}
            val job=Job(url,network);jobs[url]=job
            try{
                if(IO.queue.size>=64)throw RejectedExecutionException()
                IO.execute(job);retries.remove(url)
            }catch(_:RejectedExecutionException){
                jobs.remove(url)
                val n=(retries[url]?:0)+1;retries[url]=n
                if(n>12){failed.add(url);deliver(url,null);return}
                retryScheduled.add(url)
                main.postDelayed({retryScheduled.remove(url);if(attached&&url in current)request(url)},180)
            }
        }
        inner class Job(@JvmField val url:String,@JvmField val online:Boolean):
            FutureTask<Bitmap?>(Callable{
                try{cache.load(url,online)}catch(_:Exception){null}catch(_:OutOfMemoryError){null}
            }),Comparable<Job>{
            @JvmField val sequence=SEQUENCE.getAndIncrement()
            @Volatile @JvmField var rank=1
            override fun compareTo(other:Job):Int{
                val x=rank.compareTo(other.rank);return if(x!=0)x else sequence.compareTo(other.sequence)
            }
            override fun done(){
                val result=try{if(!isCancelled)get()else null}catch(_:Exception){null}
                main.post{
                    if(!attached||jobs[url]!==this||url !in current)return@post
                    jobs.remove(url)
                    if(result==null)failed.add(url)
                    deliver(url,result)
                }
            }
        }
    }
    class Preview(@JvmField val h:MainActivity):FrameLayout(h){
        @JvmField val image:ImageView=object:ImageView(h){
            private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            private val dst=RectF()
            override fun onDraw(canvas:Canvas){
                val b=(drawable as? BitmapDrawable)?.bitmap
                if(b!=null&&!b.isRecycled&&width>0&&height>0){
                    val scale=minOf(width/b.width.toFloat(),height/b.height.toFloat())
                    val w=b.width*scale;val ht=b.height*scale
                    dst.set((width-w)/2,(height-ht)/2,(width+w)/2,(height+ht)/2)
                    canvas.drawBitmap(b,null,dst,p);return
                }
                super.onDraw(canvas)
            }
        }
        @JvmField val label=h.text("",10f,MainActivity.MUTED,false)
        @JvmField var url:String?=""
        @JvmField var state="pending"
        @JvmField var stateChanged:Runnable?=null
        init{
            clipChildren=false
            image.scaleType=ImageView.ScaleType.FIT_CENTER;image.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(image,LayoutParams(-1,-1))
            label.gravity=Gravity.CENTER;label.maxLines=2;label.includeFontPadding=false;label.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(label,LayoutParams(-1,-1));importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        fun onState(action:Runnable?){stateChanged=action;action?.run()}
        fun notifyState(){stateChanged?.run()}
        fun pending(){
            state="pending";image.animate().cancel();image.setImageDrawable(null);image.alpha=1f
            label.text="";label.visibility=GONE;background=h.bg(MainActivity.PANEL,MainActivity.LINE,8f);notifyState()
        }
        fun unavailable(retry:Boolean){
            state="unavailable";image.animate().cancel();image.setImageDrawable(null);background=null
            label.text=if(retry)"Artwork unavailable" else "No art";label.visibility=VISIBLE;notifyState()
        }
        fun ready(b:Bitmap,animate:Boolean){
            state="ready";background=null;label.visibility=GONE;image.animate().cancel();image.setImageBitmap(b);image.invalidate();invalidate()
            if(animate&&!h.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()){image.alpha=.2f;image.animate().alpha(1f).setDuration(150).start()}else image.alpha=1f
            notifyState()
        }
    }
    companion object{
        const val MEMORY_BYTES=10*1024*1024
        const val DISK_BYTES=16*1024*1024
        // Originals can exceed the thumbnail limit; preserve the catalogue's
        // existing 2MiB artwork safety bound for fallback requests.
        const val FILE_MAX=2*1024*1024
        const val FILE_COUNT=256
        const val TTL=7L*24*60*60*1000
        private const val MAGIC=0x48424131
        private val DISK_NAME=Regex("[a-f0-9]{64}\\.img")
        private val SEQUENCE=AtomicLong()
        private val IO=ThreadPoolExecutor(6,6,20L,TimeUnit.SECONDS,PriorityBlockingQueue<Runnable>(64),
            ThreadFactory{r->Thread(r,"Nocturne-homebrew-art").apply{isDaemon=true}}).apply{allowCoreThreadTimeOut(true)}
        private var shared:HomebrewArtCache?=null
        @JvmStatic @Synchronized fun get(c:Context):HomebrewArtCache{
            val d=File(c.cacheDir,"homebrew-art-v1")
            val current=shared
            if(current==null||current.dir!=d)shared=HomebrewArtCache(d,Fetcher(::fetchPublic))
            return shared!!
        }
        @JvmStatic fun canonicalOriginal(input:String):String {
            return try {
                val uri=HomebrewCatalog.artUri(input)
                if(uri.host=="botchomebrew.wiki")HomebrewIndex.ORIGIN+uri.rawPath else uri.toString()
            } catch(_:IllegalArgumentException){input}
        }
        @JvmStatic fun thumbnail(uri:URI):String? {
            if(uri.host !in listOf("botchomebrew.wiki","www.botchomebrew.wiki")||!uri.rawPath.startsWith("/assets/art/"))return null
            return HomebrewIndex.ORIGIN+"/assets/thumb/"+uri.rawPath.substring("/assets/art/".length)+".webp"
        }
        private fun fetchPublic(input:String):ByteArray{
            val url=if(input.startsWith("https://botchomebrew.wiki/assets/"))HomebrewIndex.ORIGIN+URI.create(input).rawPath else input
            val c=HomebrewIndex.connect(url,"image/webp,image/png,image/jpeg",FILE_MAX)
            try{
                c.connectTimeout=4000;c.readTimeout=5000
                val code=c.responseCode;val original=HomebrewIndex.originalThumb(url)
                if((code==404||code==410)&&original.isNotEmpty())return fetchPublic(original)
                return HomebrewIndex.read(c,FILE_MAX,"image/")
            }finally{c.disconnect()}
        }
        @JvmStatic fun fresh(whenMillis:Long)= (System.currentTimeMillis()-whenMillis).let{it>=-60000&&it<TTL}
        private fun decode(raw:ByteArray?):Bitmap?{
            if(raw==null||raw.isEmpty()||raw.size>FILE_MAX)return null
            val o=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(raw,0,raw.size,o)
            if(o.outWidth<=0||o.outHeight<=0||o.outWidth>2048||o.outHeight>2048)return null
            o.inJustDecodeBounds=false;o.inSampleSize=maxOf(1,Integer.highestOneBit(maxOf(o.outWidth,o.outHeight)/192))
            val b=BitmapFactory.decodeByteArray(raw,0,raw.size,o)?:return null
            val max=maxOf(b.width,b.height)
            if(max<=192)return b
            val scaled=Bitmap.createScaledBitmap(b,maxOf(1,Math.round(b.width*192f/max)),maxOf(1,Math.round(b.height*192f/max)),true)
            if(scaled!==b)b.recycle()
            return scaled
        }
        private fun key(url:String)=try{MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8)).joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}}
            catch(e:Exception){throw IllegalStateException(e)}
    }
}
