package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt

/** Two live workspaces, not two recreated screens. A short tap makes the
 * touched area primary; a drag, multi-touch or scroll retains the split.
 * Separating hinges and the existing portrait divider use their own geometry. */
class GrimFocusWorkspace(private val host: MainActivity) : LinearLayout(host) {
    private lateinit var board: View
    private lateinit var inspector: View
    private var animation: ValueAnimator? = null
    private var boardFraction = .67f
    private var inspectorPrimary = false
    private var downX = 0f
    private var downY = 0f
    private var tapPane = -1
    private var downTime = 0L
    private val slop = ViewConfiguration.get(host).scaledTouchSlop
    private var focusChanged: Runnable? = null

    init { orientation = HORIZONTAL; clipChildren = true; isClickable = true }

    fun bind(board: View, inspector: View, initialInspector: Boolean, changed: Runnable) {
        this.board = board
        this.inspector = inspector
        focusChanged = changed
        inspectorPrimary = initialInspector
        boardFraction = target(initialInspector)
        applyFraction(boardFraction)
        addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if(r-l != oldR-oldL && animation == null) applyFraction(target(inspectorPrimary))
        }
    }

    private fun available(): Int {
        val width = width.takeIf { it > 0 } ?: AdaptiveWindow.of(host).let {
            AdaptiveGrimLayout.plan(it).boardWidth + AdaptiveGrimLayout.plan(it).inspectorWidth
        }
        val margins = (inspector.layoutParams as LayoutParams).let { it.leftMargin + it.rightMargin }
        return (width - margins).coerceAtLeast(1)
    }

    private fun target(inspect: Boolean): Float {
        val available = available().toFloat()
        // Retain a useful peek at the other workspace; never squeeze controls
        // into a decorative sliver, including medium-width landscape windows.
        val d = resources.displayMetrics.density
        val low = minOf(320f*d/available, .48f)
        val secondary = if (available/d >= 1050f) 385f else 275f
        val high = 1f-minOf(secondary*d/available, .48f)
        return (if(inspect) .36f else .67f).coerceIn(low,high)
    }

    fun isInspectorPrimary() = inspectorPrimary
    fun targetInspectorWidth() = (available()*(1f-target(inspectorPrimary))).roundToInt()

    private fun applyFraction(value: Float) {
        if (!::board.isInitialized) return
        boardFraction = value
        val a = board.layoutParams as LayoutParams
        val b = inspector.layoutParams as LayoutParams
        if(a.width==0 && abs(a.weight-value)<.0005f && abs(b.weight-(1-value))<.0005f)return
        a.width=0; a.weight=value; b.width=0; b.weight=1-value
        board.layoutParams=a; inspector.layoutParams=b
    }

    fun focusInspector(value: Boolean, animate: Boolean = true) {
        if(!::board.isInitialized)return
        val next = target(value)
        if(value==inspectorPrimary && (animation!=null || abs(next-boardFraction)<.001f))return
        inspectorPrimary=value
        val old=animation;animation=null;old?.cancel()
        if(!animate || host.data.reduceMotion || !ValueAnimator.areAnimatorsEnabled() || !isLaidOut) {
            applyFraction(next); focusChanged?.run(); return
        }
        animation=ValueAnimator.ofFloat(boardFraction,next).apply {
            duration=280
            interpolator=PathInterpolator(.2f,.75f,.25f,1f)
            addUpdateListener { applyFraction(it.animatedValue as Float) }
            addListener(object:android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a:android.animation.Animator) {
                    if(animation===a){animation=null;applyFraction(target(inspectorPrimary));focusChanged?.run()}
                }
            })
            start()
        }
    }

    fun toggleFocus() = focusInspector(!inspectorPrimary)

    private fun paneAt(x:Float):Int=when{
        x>=board.left && x<board.right -> 0
        x>=inspector.left && x<inspector.right -> 1
        else -> -1
    }

    override fun dispatchTouchEvent(e: MotionEvent):Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX=e.x;downY=e.y;downTime=e.eventTime;tapPane=paneAt(e.x) }
            MotionEvent.ACTION_MOVE -> if(abs(e.x-downX)>slop || abs(e.y-downY)>slop)tapPane=-1
            MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL -> tapPane=-1
        }
        val tap = if(e.actionMasked==MotionEvent.ACTION_UP && tapPane>=0 &&
            e.eventTime-downTime<ViewConfiguration.getLongPressTimeout() &&
            abs(e.x-downX)<=slop && abs(e.y-downY)<=slop)tapPane else -1
        val wasSecondary = tap>=0 && (tap==1)!=inspectorPrimary
        val handled=super.dispatchTouchEvent(e)
        if(e.actionMasked==MotionEvent.ACTION_UP){
            tapPane=-1
            // Dispatch the real click first. A token may open its inspector;
            // tapping the smaller board itself still brings it back to focus.
            if(wasSecondary)post{if(isAttachedToWindow)focusInspector(tap==1)}
        }
        return handled || tap>=0
    }

    override fun onDetachedFromWindow() {
        val old=animation;animation=null;old?.cancel()
        super.onDetachedFromWindow()
    }
}
