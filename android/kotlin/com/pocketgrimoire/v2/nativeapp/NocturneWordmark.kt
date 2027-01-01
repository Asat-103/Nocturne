@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.widget.TextView

/** A single native ink-fit wordmark shared by Home, launch and covered Grimoire. */
class NocturneWordmark(private val host: MainActivity) : TextView(host) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val measured = Rect()
    private val shift = Matrix()
    private val visible = Rect()
    private var currentW = -1
    private var currentH = -1
    private var baseColor = 0
    private var baseSurface = 0
    private var travel = 0f
    private var band = 0f
    private var phase = -1f
    private var shimmer: LinearGradient? = null
    private var sweepStart = -1L
    private var launchMode = false
    private var waitingForVisibility = false
    private var initialized = false
    private val visibilityWake = ViewTreeObserver.OnPreDrawListener {
        if (waitingForVisibility && animatable()) {
            waitingForVisibility = false
            postInvalidateOnAnimation()
        }
        true
    }
    init {
        text = "Nocturne"
        contentDescription = "Nocturne"
        typeface = ScriptIdentity.typeface(host)
        isFocusable = false
        ink.typeface = typeface
        setSingleLine(true)
        ellipsize = null
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        initialized = true
    }
    fun setLaunchMode(value: Boolean) { launchMode = value; invalidate() }

    private fun animatable(): Boolean {
        // TextView may deliver aggregated visibility callbacks during superclass
        // construction; the constructor guard in callbacks below handles that.
        if (host.data == null || host.data.reduceMotion || !ValueAnimator.areAnimatorsEnabled() ||
            !isAttachedToWindow || !isShown || windowVisibility != VISIBLE || host.isFinishing ||
            !getGlobalVisibleRect(visible)) return false
        var ancestor: View? = this
        while (ancestor != null) {
            if (ancestor.alpha <= .01f) return false
            ancestor = ancestor.parent as? View
        }
        return true
    }
    private fun fit() {
        val color = MainActivity.GOLD
        val surface = MainActivity.PANEL
        val w = width
        val h = height
        if (w == currentW && h == currentH && color == baseColor && surface == baseSurface && !measured.isEmpty) return
        currentW = w
        currentH = h
        baseColor = color
        baseSurface = surface
        ink.shader = null
        ink.textSize = 100f
        ink.getTextBounds("Nocturne", 0, 8, measured)
        val sx = maxOf(1, w-host.dp(8f)).toFloat()/maxOf(1, measured.width())
        val sy = maxOf(1, h-host.dp(10f)).toFloat()/maxOf(1, measured.height())
        ink.textSize = maxOf(1f, 100f*minOf(sx,sy))
        ink.getTextBounds("Nocturne", 0, 8, measured)
        band = maxOf(2f,measured.width()*.65f)
        travel = maxOf(1f,band)
        val luminance = Color.luminance(baseColor)
        val sur = Color.luminance(baseSurface)
        val bright = luminance > .56f
        var lightMix = if (bright) .12f else .24f
        var darkMix = if (bright) .22f else .15f
        if (luminance < sur) { lightMix *= .64f; darkMix = maxOf(darkMix,.22f) }
        else if (luminance-sur < .20f) { darkMix *= .64f; lightMix = maxOf(lightMix,.23f) }
        val hi = MainActivity.blend(baseColor, Color.WHITE, lightMix)
        val low = MainActivity.blend(baseColor, Color.BLACK, darkMix)
        val crest = if (bright) low else hi
        val shoulder = if (bright) hi else low
        shimmer = LinearGradient(0f,0f,band,band*.35f,intArrayOf(baseColor,shoulder,crest,shoulder,baseColor),
            floatArrayOf(0f,.27f,.5f,.73f,1f),Shader.TileMode.REPEAT)
    }
    fun inkWidth(): Float { fit(); return measured.width().toFloat() }
    fun inkHeight(): Float { fit(); return measured.height().toFloat() }
    fun shimmerRunning() = sweepStart >= 0 && animatable()
    private fun stop() { sweepStart=-1; phase=-1f; waitingForVisibility=false }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); viewTreeObserver.addOnPreDrawListener(visibilityWake); invalidate() }
    override fun onDetachedFromWindow() {
        if (viewTreeObserver.isAlive) viewTreeObserver.removeOnPreDrawListener(visibilityWake)
        stop(); super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (initialized) { if (visibility == VISIBLE) invalidate() else stop() }
    }
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (initialized && windowVisibility == VISIBLE) invalidate()
    }
    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        if (initialized) { if (visible) invalidate() else stop() }
    }
    override fun onDraw(canvas: Canvas) {
        val moving = animatable()
        if (moving) {
            val now = SystemClock.uptimeMillis()
            if (sweepStart < 0) sweepStart = now
            phase = phaseAt(now, if (launchMode) 360 else 2550)
            waitingForVisibility = false
            postInvalidateOnAnimation()
        } else {
            sweepStart=-1;phase=-1f
            waitingForVisibility=isAttachedToWindow&&isShown&&windowVisibility==VISIBLE&&
                host.data!=null&&!host.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()
        }
        fit()
        ink.color = baseColor
        val shader = shimmer
        if (moving && shader != null) {
            shift.setTranslate(travel*phase,travel*.35f*phase)
            shader.setLocalMatrix(shift)
            ink.shader = shader
        } else ink.shader = null
        val x = (width-measured.width())*.5f-measured.left
        val y = (height-measured.height())*.5f-measured.top
        canvas.drawText("Nocturne",x,y,ink)
    }
    companion object {
        // Translate along the entire vector so repeated gradients have no seam.
        @JvmStatic fun phaseAt(elapsed: Long,period: Long) = Math.floorMod(elapsed,period).toFloat()/period
    }
}
