package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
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
 * Each title has independently seeded slow passes and per-cycle idle gaps.
 */
internal class ScriptLogoShimmer(private val view: View, title: String) {
    private val owner = view.context as? MainActivity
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
    private var queued = false
    private val wake = Runnable { queued = false; if (enabled()) view.invalidate() }
    private val scrollWake = ViewTreeObserver.OnScrollChangedListener {
        if (!queued && enabled()) view.invalidate()
    }

    fun attach() {
        if (!tracked && owner != null) {
            view.viewTreeObserver.addOnScrollChangedListener(scrollWake)
            tracked = true
        }
        if (enabled()) view.invalidate()
    }

    fun detach() {
        if (tracked && view.viewTreeObserver.isAlive)
            view.viewTreeObserver.removeOnScrollChangedListener(scrollWake)
        tracked = false
        stop()
        source = null
        artShader = null
        gradient = null
    }

    fun stop() {
        view.removeCallbacks(wake)
        queued = false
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
        if (!animate) stop() else queue(frame.delay)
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
            val band = max(1f,bounds.width()*.38f)
            // Three shallow facets on the existing pigment. No white burn-out;
            // transparent ends and SRC_ATOP maintain original alpha silhouette.
            gradient = LinearGradient(0f,0f,band,band*.45f,
                intArrayOf(0x00ffffff,0x0affffff,0x25fff7de,0x0affffff,0x00ffffff),
                floatArrayOf(0f,.25f,.5f,.75f,1f), Shader.TileMode.CLAMP)
        }
        val band = max(1f,bounds.width()*.38f)
        // Entire diagonal band starts outside the raster and finishes outside it.
        val span = bounds.width()+bounds.height()*.45f+band*2
        gradientMatrix.setTranslate(bounds.left-band-bounds.height()*.45f+span*frame.phase,bounds.top)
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
            val period = 8400L + hash % 4200L
            val sweep = 3600L + mix(hash+17) % 1800L
            val shifted = elapsed + mix(hash+71) % period
            val cycle = Math.floorDiv(shifted,period)
            val within = Math.floorMod(shifted,period)
            val gap = period-sweep
            val start = mix(hash xor (cycle*7919L)) % (gap-600L).coerceAtLeast(1L)
            val end = start+sweep
            return when {
                within < start -> Frame(-1f,start-within)
                within >= end -> Frame(-1f,period-within)
                else -> Frame((within-start).toFloat()/sweep,42L)
            }
        }
    }
}
