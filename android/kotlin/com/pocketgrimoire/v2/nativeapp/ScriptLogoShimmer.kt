package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.content.ContextWrapper
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.graphics.Color
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A transient sheen on a finished, native-resolution logo raster. Never mutates
 * the source/cached/export logo, never shades alpha-transparent background.
 * Each title has an independently seeded, slow continuous loop.
 */
internal class ScriptLogoShimmer(private val view: View, title: String) {
    private val owner = generateSequence(view.context){(it as? ContextWrapper)?.baseContext?.takeUnless{base->base===it}}.take(12).filterIsInstance<MainActivity>().firstOrNull()
    private val titleKey=title.trim().lowercase(java.util.Locale.ROOT)
    private val seed = title.hashCode().toLong() and 0xffffffffL
    private val visible = Rect()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val artMatrix = Matrix()
    private val gradientMatrix = Matrix()
    private val previousBounds = RectF()
    private var source: Bitmap? = null
    private var artShader: BitmapShader? = null
    private var colorMask: Bitmap? = null
    private var colorShader: BitmapShader? = null
    private var composited: ComposeShader? = null
    private var gradient: LinearGradient? = null
    private var tracked = false
    private var waiting = false
    private val preDrawWake = ViewTreeObserver.OnPreDrawListener {
        if (waiting && enabled()) { waiting = false; view.invalidate() }; true
    }
    private var queued = false
    private val wake = Runnable { queued = false; if (enabled()) view.invalidate() else waiting = true }
    private val scrollWake = ViewTreeObserver.OnScrollChangedListener {
        if (!queued && enabled()) view.invalidate()
    }

    fun attach() {
        if (!tracked && owner != null) {
            view.viewTreeObserver.addOnScrollChangedListener(scrollWake)
            view.viewTreeObserver.addOnPreDrawListener(preDrawWake)
            tracked = true
        }
        if (enabled()) view.invalidate() else waiting = true
    }

    fun detach() {
        if (tracked && view.viewTreeObserver.isAlive) {
            view.viewTreeObserver.removeOnScrollChangedListener(scrollWake)
            view.viewTreeObserver.removeOnPreDrawListener(preDrawWake)
        }
        tracked = false
        waiting = false
        stop()
        source = null
        artShader = null
        colorMask = null
        colorShader = null
        composited = null
        gradient = null
    }

    fun stop() {
        view.removeCallbacks(wake)
        queued = false
    }
    /** Hardware-accelerated parents can reveal a cached child without invoking its onDraw.
     * Remain armed until the next visible pre-draw after both attach and an ancestor transition. */
    fun deferUntilVisible(){
        stop()
        waiting=owner?.data?.let{it.scriptLogoShimmer&&!it.reduceMotion}==true
    }

    fun enabled(): Boolean {
        val activity = owner ?: return false
        val data = activity.data ?: return false
        if (!data.scriptLogoShimmer || data.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
            || !view.isAttachedToWindow || !view.isShown || view.windowVisibility != View.VISIBLE
            || activity.isFinishing || !view.getGlobalVisibleRect(visible)) return false
        var ancestor: View? = view
        while (ancestor != null) {
            if (ancestor.alpha <= .01f) return false
            ancestor = ancestor.parent as? View
        }
        return true
    }

    private fun queue(delay: Long) {
        if (!queued) {
            queued = true
            view.postDelayed(wake, delay.coerceAtLeast(40))
        }
    }

    private var tintHue=25f
    private fun deriveDominantHue(bitmap: Bitmap): Float {
        val hsv=FloatArray(3)
        val bins=FloatArray(24)
        try {
            val stepX=(bitmap.width/24).coerceAtLeast(1)
            val stepY=(bitmap.height/16).coerceAtLeast(1)
            for(y in 0 until bitmap.height step stepY) for(x in 0 until bitmap.width step stepX){
                val pixel=bitmap.getPixel(x,y)
                val alpha=Color.alpha(pixel)/255f
                if(alpha<.45f)continue
                Color.colorToHSV(pixel,hsv)
                if(hsv[1]<.25f||hsv[2]<.15f)continue
                bins[(hsv[0]/15f).toInt().coerceIn(0,23)]+=alpha*hsv[1]*hsv[1]*hsv[2]
            }
        }catch(_:IllegalArgumentException){}catch(_:IllegalStateException){}
        val strongest=bins.indices.maxByOrNull{bins[it]}?:0
        return if(bins[strongest]>.01f)(strongest*15f+7.5f)else 25f
    }
    /** One alpha byte per source pixel. Preserve white/bone and black ink with
     * a soft chroma knee: nearly neutral pixels don't pick up a moving tint,
     * strongly dyed details and title lettering get the full coloured sheen.
     * The outer SRC_ATOP composition preserves the original raster's coverage. */
    private fun colorMask(bitmap: Bitmap): Bitmap? = try {
        val w=bitmap.width;val h=bitmap.height
        val result=Bitmap.createBitmap(w,h,Bitmap.Config.ALPHA_8)
        result.density=Bitmap.DENSITY_NONE
        val weights=ByteBuffer.allocate(result.rowBytes*h)
        val row=IntArray(w)
        for(y in 0 until h){
            bitmap.getPixels(row,0,w,0,y,w,1)
            for(x in 0 until w){
                val pixel=row[x]
                val r=Color.red(pixel);val g=Color.green(pixel);val b=Color.blue(pixel)
                val brightest=max(r,max(g,b));val chroma=brightest-min(r,min(g,b))
                val saturation=chroma.toFloat()/max(1,brightest)
                val strength=if(Color.alpha(pixel)==0)0f else
                    ((saturation-.12f)/.36f).coerceIn(0f,1f)*
                    ((chroma-12f)/40f).coerceIn(0f,1f)
                weights.put((strength*255f).roundToInt().toByte())
            }
            repeat(result.rowBytes-w){weights.put(0.toByte())}
        }
        weights.flip()
        result.copyPixelsFromBuffer(weights)
        result
    }catch(_:IllegalArgumentException){null}catch(_:IllegalStateException){null}catch(_:OutOfMemoryError){null}

    private fun sheen(alpha:Int,saturation:Float,value:Float,offset:Float=0f)=
        Color.HSVToColor(alpha,floatArrayOf((tintHue+offset+360f)%360f,saturation,value))

    fun drawBitmap(canvas: Canvas, bitmap: Bitmap, bounds: RectF, alpha: Int = 255) {
        bitmapPaint.alpha = alpha.coerceIn(0,255)
        val animate = alpha == 255 && enabled()
        val frame = if (animate) frameAt(seed, SystemClock.uptimeMillis()) else Frame(-1f,0)
        if (!animate) { deferUntilVisible() } else { waiting = false; queue(frame.delay) }
        if (!animate || frame.phase < 0f || bounds.isEmpty) {
            canvas.drawBitmap(bitmap, null, bounds, bitmapPaint)
            return
        }
        if (source !== bitmap) {
            tintHue=when(titleKey){
                "trouble brewing"->30f
                "sects & violets","sects and violets"->209f
                "bad moon rising"->44f
                else->(deriveDominantHue(bitmap)+12f)%360f
            }
            source=bitmap
            colorMask=colorMask(bitmap)
            composited=null
        }
        if(colorMask==null){
            canvas.drawBitmap(bitmap,null,bounds,bitmapPaint)
            return
        }
        if (composited==null || previousBounds != bounds || gradient == null) {
            previousBounds.set(bounds)
            artMatrix.reset()
            artMatrix.setScale(bounds.width()/bitmap.width,bounds.height()/bitmap.height)
            artMatrix.postTranslate(bounds.left,bounds.top)
            artShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                it.setLocalMatrix(artMatrix)
            }
            colorShader = BitmapShader(colorMask!!, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                it.setLocalMatrix(artMatrix)
            }
            val band = max(1f,bounds.width()*.78f)
            gradient = LinearGradient(0f,0f,band,band*.35f,
                intArrayOf(sheen(0x03,.75f,.74f,-18f),sheen(0x25,.72f,.96f,-12f),
                    sheen(0x65,.78f,1f,7f),sheen(0x28,.68f,.98f,18f),sheen(0x03,.75f,.74f,-18f)),
                floatArrayOf(0f,.30f,.50f,.70f,1f), Shader.TileMode.REPEAT)
            val tintedInk=ComposeShader(colorShader!!,gradient!!,PorterDuff.Mode.SRC_IN)
            composited=ComposeShader(artShader!!,tintedInk,PorterDuff.Mode.SRC_ATOP)
        }
        val band = max(1f,bounds.width()*.78f)
        // Move along the FULL gradient vector, including y, so the modulo seam
        // really is a whole period in the shader's projected coordinates.
        gradientMatrix.setTranslate(bounds.left+band*frame.phase,bounds.top+band*.35f*frame.phase)
        gradient!!.setLocalMatrix(gradientMatrix)
        sheenPaint.shader = composited
        canvas.drawRect(bounds,sheenPaint)
        sheenPaint.shader = null
    }

    data class Frame(val phase: Float, val delay: Long)
    companion object {
        private fun mix(x: Long): Long {
            var n = x xor (x ushr 16)
            n *= 0x45d9f3bL
            n = n xor (n ushr 16)
            return n and 0xffffffffL
        }
        /** Stable timing from content, not creation order or a global synchronized loop. */
        @JvmStatic fun frameAt(seed: Long, elapsed: Long): Frame {
            val hash = mix(seed)
            val period = 4600L + hash % 2200L
            val shifted = elapsed + mix(hash+71) % period
            val within = Math.floorMod(shifted,period)
            return Frame(within.toFloat()/period,42L)
        }
    }
}
