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
import kotlin.math.max

/**
 * A transient sheen on a finished, native-resolution logo raster. Never mutates
 * the source/cached/export logo, never shades alpha-transparent background.
 * Each title has an independently seeded, slow continuous loop.
 */
internal class ScriptLogoShimmer(private val view: View, title: String) {
    private val owner = generateSequence(view.context){(it as? ContextWrapper)?.baseContext?.takeUnless{base->base===it}}.take(12).filterIsInstance<MainActivity>().firstOrNull()
    private val seed = title.hashCode().toLong() and 0xffffffffL
    private val visible = Rect()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val artMatrix = Matrix()
    private val gradientMatrix = Matrix()
    private val previousBounds = RectF()
    private var source: Bitmap? = null
    private var artShader: BitmapShader? = null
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

    fun drawBitmap(canvas: Canvas, bitmap: Bitmap, bounds: RectF, alpha: Int = 255) {
        bitmapPaint.alpha = alpha.coerceIn(0,255)
        val animate = alpha == 255 && enabled()
        val frame = if (animate) frameAt(seed, SystemClock.uptimeMillis()) else Frame(-1f,0)
        if (!animate) { deferUntilVisible() } else { waiting = false; queue(frame.delay) }
        if (!animate || frame.phase < 0f || bounds.isEmpty) {
            canvas.drawBitmap(bitmap, null, bounds, bitmapPaint)
            return
        }
        if (source !== bitmap || previousBounds != bounds || gradient == null) {
            source = bitmap
            previousBounds.set(bounds)
            artShader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                artMatrix.reset()
                artMatrix.setScale(bounds.width()/bitmap.width,bounds.height()/bitmap.height)
                artMatrix.postTranslate(bounds.left,bounds.top)
                it.setLocalMatrix(artMatrix)
            }
            val band = max(1f,bounds.width()*.78f)
            // The periodic diagonal wave remains present on every frame.
            // SRC_ATOP preserves transparent artwork and its original coverage.
            gradient = LinearGradient(0f,0f,band,band*.35f,
                intArrayOf(0x100b1432,0x06ffffff,0x34fff7de,0x06ffffff,0x100b1432),
                floatArrayOf(0f,.25f,.5f,.75f,1f), Shader.TileMode.REPEAT)
        }
        val band = max(1f,bounds.width()*.78f)
        // Move along the FULL gradient vector, including y, so the modulo seam
        // really is a whole period in the shader's projected coordinates.
        gradientMatrix.setTranslate(bounds.left+band*frame.phase,bounds.top+band*.35f*frame.phase)
        gradient!!.setLocalMatrix(gradientMatrix)
        sheenPaint.shader = ComposeShader(artShader!!, gradient!!, PorterDuff.Mode.SRC_ATOP)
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
            val period = 5800L + hash % 4300L
            val shifted = elapsed + mix(hash+71) % period
            val within = Math.floorMod(shifted,period)
            return Frame(within.toFloat()/period,42L)
        }
    }
}
