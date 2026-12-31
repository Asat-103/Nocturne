package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import android.view.ViewTreeObserver
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicLong

/**
 * Native artwork renderer for catalogues and Home. Exact slot-size output, a
 * prioritized bounded worker queue, bounded raster memory and a disk page cache.
 * Neither worker nor disk callbacks retain the Activity.
 */
class AsyncCatalogueLogo(c: Context, title: String, horizontal: Boolean, private val light: Boolean,
                         private val still: Boolean, rowIndex: Int) : View(c) {
    private class RankedTask(task: Callable<Void?>, visible: Boolean) :
        FutureTask<Void?>(task), Comparable<RankedTask> {
        private val sequence = SEQUENCE.getAndIncrement()
        @Volatile var rank = if (visible) 0 else 1
        override fun compareTo(other: RankedTask): Int {
            val order = rank.compareTo(other.rank)
            return if (order != 0) order else sequence.compareTo(other.sequence)
        }
    }

    private val app = c.applicationContext ?: c
    private val spec = ScriptIdentity.LogoSpec(c,title,horizontal,horizontal,0)
    private val shimmer = ScriptLogoShimmer(this,spec.name)
    private val rowDelay = rowIndex.coerceIn(0,5)*18L
    private val skeletonColor = MainActivity.LINE
    private var pageWarm = false
    private var diskReady = false
    private var retainPage = true
    private var homeTile = false
    private var pageCount = 1
    private var radius = radiusFor(c,16f,ScriptTools.CARD_PAD.toFloat())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val visible = Rect()
    private val destination = RectF()
    private var image: Bitmap? = null
    private var pending: RankedTask? = null
    private var generation = 0L
    private var fadeStart = 0L
    private var failed = false
    private var atomic = false
    private var deliveredCallback = false
    private var fallbackReturn = false
    // Fallback text is a presentation state, NOT cancellation of valid work.
    private var renderFailures = 0
    private var retryAfter = 0L
    private var visibleSince = 0L
    private var onReady: Runnable? = null
    private var visibilityAnchor: WeakReference<View>? = null
    private val watchdog = Runnable { tickQueued=false; checkVisibility() }
    private var tickQueued = false
    private var initialized = false
    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { checkVisibility() }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
        initialized = true
    }
    private fun radiusFor(c: Context,outer: Float,inset: Float):Float =
        if (c is MainActivity) maxOf(0,c.dp(c.corner(c.innerRadius(outer,inset)))).toFloat()
        else maxOf(0f,c.resources.displayMetrics.density*maxOf(0f,outer-inset))
    fun markHomeTile() { homeTile=true; prewarmPage(1) }
    fun setContainerCorner(outer: Float,inset: Float) { radius=radiusFor(context,outer,inset);invalidate() }
    fun setReadyListener(listener: Runnable?) { atomic=true;onReady=listener;notifyReady();checkVisibility() }
    fun isReady() = image!=null||diskReady||failed
    fun prewarmPage(count:Int) { pageWarm=true;pageCount=count.coerceIn(1,50);post{checkVisibility()} }
    fun isFallback() = failed
    private fun notifyReady() {
        if (!isReady()||deliveredCallback||onReady==null) return
        deliveredCallback=true
        post { if (isAttachedToWindow&&isReady()) onReady?.run() }
    }
    private fun scheduleTick() {
        if (!tickQueued&&isAttachedToWindow) { tickQueued=true;postDelayed(watchdog,100) }
    }
    private fun resetClock() { visibleSince=0;removeCallbacks(watchdog);tickQueued=false }
    private fun resetRetry() { renderFailures=0;retryAfter=0;fallbackReturn=false }
    fun setVisibilityAnchor(anchor: View?) { visibilityAnchor=anchor?.let { WeakReference(it) } }
    private fun measured() = isAttachedToWindow&&isShown&&windowVisibility==VISIBLE&&width>1&&height>1
    private fun requestNow() = measured()&&(visibleNow()||pageWarm&&!diskReady)
    private fun visibleNow():Boolean {
        val anchor=visibilityAnchor?.get() ?: this
        return measured()&&anchor.isShown&&anchor.getLocalVisibleRect(visible)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow();shimmer.attach()
        viewTreeObserver.addOnScrollChangedListener(scrollListener)
        post { checkVisibility() }
    }
    override fun onDetachedFromWindow() {
        shimmer.detach()
        if (viewTreeObserver.isAlive) viewTreeObserver.removeOnScrollChangedListener(scrollListener)
        cancel();resetClock();resetRetry();image=null;diskReady=false;failed=false;deliveredCallback=false
        super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility:Int) {
        super.onWindowVisibilityChanged(visibility)
        if (!initialized) return
        if (visibility==VISIBLE) post { checkVisibility() }
        else { shimmer.stop();cancel();resetClock();if (failed) resetRetry() }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        if (!initialized) return
        cancel();resetClock();resetRetry();image=null;diskReady=false;failed=false;deliveredCallback=false
        post { checkVisibility() }
    }
    private fun checkVisibility() {
        if (!measured()) { if (pending!=null) cancel();resetClock();return }
        val onScreen=visibleNow()
        pending?.let {
            if (onScreen&&it.rank!=0&&WORK.remove(it)) { it.rank=0;WORK.queue.offer(it) }
        }
        if (onScreen&&pageWarm&&failed&&renderFailures==MAX_RENDER_FAILURES&&visibleSince==0L) resetRetry()
        retainPage=!pageWarm||width.toLong()*height*4*pageCount<=PAGE_RASTER_LIMIT
        if (!onScreen&&!pageWarm) {
            if (pending!=null) cancel()
            resetClock();if (failed) resetRetry();return
        }
        if (pageWarm&&!retainPage&&!onScreen&&(diskReady||image!=null)) {
            if (!diskReady) image?.let {
                queueDisk(app,spec.cacheKey(width,height,light),it,WeakReference(this),generation,width,height)
                failed=true;renderFailures=MAX_RENDER_FAILURES
            }
            image=null;notifyReady();resetClock();return
        }
        if (image!=null) { notifyReady();resetClock();return }
        val now=SystemClock.uptimeMillis()
        if (onScreen&&visibleSince==0L) visibleSince=now
        if (onScreen&&!failed&&now-visibleSince>=FALLBACK_MS) {
            // Immediate readable fallback does not discard queued work.
            failed=true;invalidate();notifyReady()
        }
        maybeRequest()
        if (image==null&&requestNow()&&((pending!=null&&!failed)||(pending==null&&renderFailures<MAX_RENDER_FAILURES)))
            scheduleTick()
        else if (image!=null) resetClock()
    }
    private fun cancel() {
        generation++
        val task=pending;pending=null
        if (task!=null) { task.cancel(false);WORK.remove(task) }
    }
    private fun maybeRequest() {
        if (image!=null||pending!=null||!requestNow()||renderFailures>=MAX_RENDER_FAILURES||SystemClock.uptimeMillis()<retryAfter) return
        val w=width;val h=height
        val key=spec.cacheKey(w,h,light)
        val cached=CACHE.get(key)
        val onScreen=visibleNow()
        if (cached!=null&&(!pageWarm||retainPage||onScreen||diskReady)) {
            val was=failed;failed=false;image=cached;fallbackReturn=was
            fadeStart=if (was&&!still) SystemClock.uptimeMillis() else 0
            if (was) deliveredCallback=false
            invalidate();notifyReady()
            if (pageWarm&&!diskReady) queueDisk(app,key,cached,WeakReference(this),generation,w,h)
            return
        }
        if (w.toLong()*h>4L*1024*1024) {
            renderFailures=MAX_RENDER_FAILURES;failed=true;invalidate();notifyReady();return
        }
        val id=++generation
        val target=WeakReference(this)
        val application=app
        val inputs=spec
        val theme=light
        val prewarm=pageWarm
        val needDiskBeforeRelease=prewarm&&!retainPage&&!onScreen
        val task=RankedTask(Callable {
            var raster:Bitmap?=null
            var stored=false
            try {
                raster=CACHE.get(key)
                val file=if (prewarm) diskFile(application,key) else null
                if (raster==null&&file!=null&&file.isFile) {
                    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    BitmapFactory.decodeFile(file.path,bounds)
                    if (bounds.outWidth==w&&bounds.outHeight==h) {
                        raster=BitmapFactory.decodeFile(file.path)
                        stored=raster!=null
                        if (stored) file.setLastModified(System.currentTimeMillis())
                    }
                    if (!stored) file.delete()
                }
                if (raster==null) raster=renderExact(application,inputs,w,h,theme)
                if (raster!=null) {
                    if (raster.allocationByteCount<=CACHE_BYTES) CACHE.put(key,raster)
                    if (file!=null) {
                        stored=stored||file.isFile
                        if (!stored&&needDiskBeforeRelease) stored=writeDisk(file,raster)
                    }
                }
            } catch (_:RuntimeException) {} catch (_:OutOfMemoryError) {}
            val ready=raster
            val saved=stored
            UI.post { target.get()?.deliver(id,w,h,ready,saved) }
            if (ready!=null&&prewarm&&!saved&&!needDiskBeforeRelease) queueDisk(application,key,ready,target,id,w,h)
            null
        },onScreen)
        pending=task
        try {
            if (WORK.queue.size>=QUEUE_LIMIT) throw RejectedExecutionException()
            WORK.execute(task)
        } catch (_:RejectedExecutionException) { pending=null;retryAfter=SystemClock.uptimeMillis()+80;scheduleTick() }
    }
    private fun deliver(id:Long,w:Int,h:Int,raster:Bitmap?,stored:Boolean) {
        if (id!=generation||!isAttachedToWindow||width!=w||height!=h) return
        pending=null
        if (raster==null) {
            renderFailures++;retryAfter=SystemClock.uptimeMillis()+300L*renderFailures;failed=true
            invalidate();notifyReady();if (renderFailures<MAX_RENDER_FAILURES&&requestNow()) scheduleTick();return
        }
        val was=failed;failed=false;renderFailures=0;retryAfter=0;fallbackReturn=was;diskReady=stored
        image=if (pageWarm&&!retainPage&&!visibleNow()) null else raster
        if (pageWarm&&!retainPage&&!visibleNow()&&!stored) {
            failed=true;renderFailures=MAX_RENDER_FAILURES
            queueDisk(app,spec.cacheKey(w,h,light),raster,WeakReference(this),id,w,h)
        }
        fadeStart=if (still) 0 else if (was) SystemClock.uptimeMillis() else if (atomic) 0 else SystemClock.uptimeMillis()+rowDelay
        if (was) deliveredCallback=false
        resetClock();invalidate();notifyReady()
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c);destination.set(0f,0f,width.toFloat(),height.toFloat())
        if (image==null) {
            checkVisibility()
            if (failed||diskReady||homeTile) fallback(c) else placeholder(c,1f)
            return
        }
        val alpha=if (fadeStart==0L||still||atomic&&!fallbackReturn) 1f
            else ((SystemClock.uptimeMillis()-fadeStart)/170f).coerceIn(0f,1f)
        if (alpha<1f) {
            if (fallbackReturn||homeTile) fallback(c,1-alpha) else placeholder(c,1-alpha)
            postInvalidateOnAnimation()
        }
        image?.let { shimmer.drawBitmap(c,it,destination,Math.round(alpha*255)) }
    }
    private fun placeholder(c:Canvas,alpha:Float) {
        paint.shader=null;paint.color=skeletonColor;paint.alpha=Math.round(Color.alpha(skeletonColor)*alpha)
        c.drawRoundRect(destination,radius,radius,paint)
        if (!still&&alpha>0&&visibleNow()) {
            val x=((SystemClock.uptimeMillis()%1300)/1300f)*(width*2)-width
            paint.alpha=Math.round(255*alpha)
            paint.shader=LinearGradient(x,0f,x+maxOf(1f,width*.65f),0f,intArrayOf(0x00ffffff,0x2affffff,0x00ffffff),null,Shader.TileMode.CLAMP)
            c.drawRoundRect(destination,radius,radius,paint)
            paint.shader=null;postInvalidateOnAnimation()
        }
        paint.alpha=255
    }
    private fun fallback(c:Canvas,alpha:Float=1f) {
        paint.shader=null;paint.color=ScriptIdentity.logoInk(spec.name,false);paint.alpha=Math.round(255*alpha)
        paint.typeface=ScriptIdentity.typeface(context);paint.textAlign=Paint.Align.CENTER
        paint.textSize=maxOf(9f,minOf(height*.34f,44*spec.density))
        val available=maxOf(1f,width-8*spec.density)
        val textW=paint.measureText(spec.name)
        if (textW>available) paint.textSize=paint.textSize*available/textW
        val fm=paint.fontMetrics
        c.drawText(spec.name,width/2f,height/2f-(fm.ascent+fm.descent)/2,paint)
        paint.alpha=255
    }
    fun hasRaster()=image!=null||diskReady

    companion object {
        private const val CACHE_BYTES=16*1024*1024
        private const val QUEUE_LIMIT=48
        private const val PAGE_RASTER_LIMIT=40L*1024*1024
        private const val DISK_LIMIT=96L*1024*1024
        private const val MAX_RENDER_FAILURES=3
        private const val FALLBACK_MS=2600L
        private val SEQUENCE=AtomicLong()
        private val CACHE=object:LruCache<String,Bitmap>(CACHE_BYTES) {
            override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
        }
        private val UI=Handler(Looper.getMainLooper())
        private val WORK=ThreadPoolExecutor(2,2,30L,TimeUnit.SECONDS,PriorityBlockingQueue<Runnable>(QUEUE_LIMIT),
            ThreadFactory { task -> Thread({
                try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) } catch (_:RuntimeException) {}
                task.run()
            },"Nocturne-catalogue-logo").apply{isDaemon=true} }).apply{allowCoreThreadTimeOut(true)}
        private val DISK=ThreadPoolExecutor(1,1,30L,TimeUnit.SECONDS,ArrayBlockingQueue<Runnable>(16),
            ThreadFactory { task -> Thread({
                try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) } catch (_:RuntimeException) {}
                task.run()
            },"Nocturne-logo-disk").apply{isDaemon=true} }).apply{allowCoreThreadTimeOut(true)}
        private val DISK_LOCK=Any()
        private val DISK_PENDING=HashSet<String>()
        private var diskPendingBytes=0L
        private fun queueDisk(context:Context,key:String,raster:Bitmap,target:WeakReference<AsyncCatalogueLogo>,id:Long,w:Int,h:Int) {
            val bytes=raster.allocationByteCount.toLong()
            synchronized(DISK_LOCK) {
                if (key in DISK_PENDING||diskPendingBytes+bytes>20L*1024*1024) return
                DISK_PENDING.add(key);diskPendingBytes+=bytes
            }
            try {
                DISK.execute {
                    var ok=false
                    try {
                        val file=diskFile(context,key)
                        ok=file!=null&&(file.isFile||writeDisk(file,raster))
                    } finally { synchronized(DISK_LOCK) { DISK_PENDING.remove(key);diskPendingBytes-=bytes } }
                    if (ok) UI.post {
                        val v=target.get()
                        if (v!=null&&v.generation==id&&v.isAttachedToWindow&&v.width==w&&v.height==h) {
                            v.diskReady=true
                            if (v.pageWarm&&!v.retainPage&&!v.visibleNow()) v.image=null
                            v.invalidate()
                        }
                    }
                }
            } catch (_:RejectedExecutionException) { synchronized(DISK_LOCK){DISK_PENDING.remove(key);diskPendingBytes-=bytes} }
        }
        private fun diskFile(context:Context,key:String):File? = try {
            val digest=MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            val name=buildString { digest.forEach { append(String.format(Locale.ROOT,"%02x",it.toInt() and 255)) } }
            File(File(context.cacheDir,"script-logos-8511"),"$name.png")
        } catch (_:Exception) { null }
        private fun writeDisk(file:File,bitmap:Bitmap):Boolean {
            val dir=file.parentFile ?: return false
            var tmp:File?=null
            try {
                if (!dir.isDirectory&&!dir.mkdirs()) return false
                tmp=File.createTempFile("logo-",".tmp",dir)
                FileOutputStream(tmp).use { if (!bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) return false }
                synchronized(DISK_LOCK) {
                    if (file.isFile) return true
                    if (!tmp.renameTo(file)) return false
                    val files=dir.listFiles{_,n -> n.endsWith(".png")}
                    if (files!=null) {
                        files.sortBy { it.lastModified() }
                        var used=files.sumOf{it.length()}
                        for(f in files) if(used>DISK_LIMIT&&f!=file) {
                            val n=f.length();if(f.delete())used-=n
                        }
                    }
                }
                return true
            } catch (_:IOException) { return false }
            finally { tmp?.delete() }
        }
        @Suppress("EXPOSED_PARAMETER_TYPE")
        @JvmStatic fun renderExact(app:Context,spec:ScriptIdentity.LogoSpec,width:Int,height:Int,light:Boolean):Bitmap? {
            if (width<=1||height<=1||width.toLong()*height>4L*1024*1024) return null
            val raster=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888).apply { density=Bitmap.DENSITY_NONE }
            ScriptIdentity.Renderer(app,spec).draw(Canvas(raster),width.toFloat(),height.toFloat(),light)
            return raster
        }
        @JvmStatic fun queuedCount()=WORK.queue.size
        @JvmStatic fun cacheBytes()=CACHE.size()
    }
}
