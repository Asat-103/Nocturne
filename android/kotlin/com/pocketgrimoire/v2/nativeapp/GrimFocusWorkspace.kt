package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt

/** A viewport onto two adjacent, independently laid-out live workspaces.
 * Focus is camera movement, not changing either workspace's width. */
internal class GrimFocusWorkspace(private val host: MainActivity) : LinearLayout(host) {
    private lateinit var board: View
    private lateinit var inspector: View
    private var animation: ValueAnimator? = null
    private var inspectorPrimary = false
    private var downX = 0f
    private var downY = 0f
    private var tapPane = -1
    private var downTime = 0L
    private val slop = ViewConfiguration.get(host).scaledTouchSlop
    private var focusChanged: Runnable? = null
    private var travel = 0
    private var previousViewport = 0
    private var peekPress = false
    private var inspectorOpacity=0f

    init { orientation = HORIZONTAL; clipChildren = true; clipToPadding=true; isClickable = true }

    fun bind(board: View, inspector: View, initialInspector: Boolean, changed: Runnable) {
        this.board = board
        this.inspector = inspector
        focusChanged = changed
        inspectorPrimary = initialInspector
        requestLayout()
    }

    private fun boardWidth(viewport: Int):Int {
        val p=inspector.layoutParams as LayoutParams
        return AdaptiveGrimLayout.focusBoardWidth(viewport,resources.displayMetrics.density,p.leftMargin,p.rightMargin)
    }

    fun isInspectorPrimary() = inspectorPrimary
    fun targetInspectorWidth() = if(::inspector.isInitialized&&measuredWidth>0) AdaptiveGrimLayout.focusInspectorWidth(measuredWidth,resources.displayMetrics.density) else AdaptiveGrimLayout.plan(AdaptiveWindow.of(host)).inspectorWidth

    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        if(!::board.isInitialized){super.onMeasure(widthMeasureSpec,heightMeasureSpec);return}
        val viewport=MeasureSpec.getSize(widthMeasureSpec)
        val height=MeasureSpec.getSize(heightMeasureSpec)
        val bw=boardWidth(viewport)
        val iw=AdaptiveGrimLayout.focusInspectorWidth(viewport,resources.displayMetrics.density)
        val b=board.layoutParams as LayoutParams
        val i=inspector.layoutParams as LayoutParams
        fun exact(n:Int)=MeasureSpec.makeMeasureSpec(n.coerceAtLeast(1),MeasureSpec.EXACTLY)
        board.measure(exact(bw),exact(height-b.topMargin-b.bottomMargin))
        inspector.measure(exact(iw),exact(height-i.topMargin-i.bottomMargin))
        setMeasuredDimension(viewport,height)
    }

    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        if(!::board.isInitialized){super.onLayout(changed,l,t,r,b);return}
        val boardParams=board.layoutParams as LayoutParams
        val paneParams=inspector.layoutParams as LayoutParams
        val boardLeft=boardParams.leftMargin
        val boardTop=boardParams.topMargin
        board.layout(boardLeft,boardTop,boardLeft+board.measuredWidth,boardTop+board.measuredHeight)
        val panelLeft=board.right+boardParams.rightMargin+paneParams.leftMargin
        val panelTop=paneParams.topMargin
        inspector.layout(panelLeft,panelTop,panelLeft+inspector.measuredWidth,panelTop+inspector.measuredHeight)
        travel=(inspector.right+paneParams.rightMargin-width).coerceAtLeast(0)
        if(previousViewport!=width){
            val old=animation;animation=null;old?.cancel()
            previousViewport=width
            scrollTo(if(inspectorPrimary)travel else 0,0)
        }else if(animation==null)scrollTo(if(inspectorPrimary)travel else 0,0)
        if(animation==null)showInspectorContent(inspectorPrimary)
    }

    // The parked peek is an affordance, not a clipped thumbnail of controls.
    // Keep the actual panel mounted and measured, but hide its content and
    // accessibility descendants until the workspace enters focus.
    private fun showInspectorContent(visible:Boolean)=setInspectorContent(if(visible)1f else 0f,visible)

    private fun setInspectorContent(alpha:Float,accessible:Boolean){
        val group=inspector as? ViewGroup ?: return
        inspectorOpacity=alpha
        group.importantForAccessibility=if(accessible) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        for(i in 0 until group.childCount){val child=group.getChildAt(i);if(child.alpha!=alpha)child.alpha=alpha}
    }

    fun focusInspector(value: Boolean, animate: Boolean = true) {
        if(!::board.isInitialized)return
        val next=if(value)travel else 0
        if(value==inspectorPrimary && (animation!=null || next==scrollX))return
        inspectorPrimary=value
        val old=animation;animation=null;old?.cancel()
        if(!animate || host.data.reduceMotion || !ValueAnimator.areAnimatorsEnabled() || !isLaidOut) {
            scrollTo(next,0);showInspectorContent(value);focusChanged?.run(); return
        }
        val startScroll=scrollX;val startOpacity=inspectorOpacity;val targetOpacity=if(value)1f else 0f
        animation=ValueAnimator.ofFloat(0f,1f).apply {
            duration=280
            interpolator=PathInterpolator(.2f,.75f,.25f,1f)
            addUpdateListener { val t=it.animatedValue as Float;scrollTo((startScroll+(next-startScroll)*t).roundToInt(),0);setInspectorContent(startOpacity+(targetOpacity-startOpacity)*t,false) }
            addListener(object:android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a:android.animation.Animator) {
                    if(animation===a){animation=null;scrollTo(if(inspectorPrimary)travel else 0,0);showInspectorContent(inspectorPrimary);focusChanged?.run()}
                }
            })
            start()
        }
    }

    fun toggleFocus() = focusInspector(!inspectorPrimary)

    private fun paneAt(x:Float):Int=when{
        x+scrollX>=board.left && x+scrollX<board.right -> 0
        x+scrollX>=inspector.left && x+scrollX<inspector.right -> 1
        x+scrollX>=board.right && x+scrollX<inspector.left -> if(inspectorPrimary)0 else 1
        else -> -1
    }

    private fun onPull(e:MotionEvent):Boolean {
        val rect=Rect()
        for(id in host.visiblePullOrder()){
            for(tab in arrayOf(host.tabFor(id),host.closeFor(id)))if(tab!=null&&tab.isShown&&tab.getGlobalVisibleRect(rect)&&rect.contains(e.rawX.toInt(),e.rawY.toInt()))return true
        }
        return false
    }

    override fun dispatchTouchEvent(e: MotionEvent):Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX=e.x;downY=e.y;downTime=e.eventTime;tapPane=if(onPull(e))-1 else paneAt(e.x);peekPress=animation==null&&tapPane>=0&&(tapPane==1)!=inspectorPrimary }
            MotionEvent.ACTION_MOVE -> if(abs(e.x-downX)>slop || abs(e.y-downY)>slop)tapPane=-1
            MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL -> tapPane=-1
        }
        val tap = if(e.actionMasked==MotionEvent.ACTION_UP && tapPane>=0 &&
            e.eventTime-downTime<ViewConfiguration.getLongPressTimeout() &&
            abs(e.x-downX)<=slop && abs(e.y-downY)<=slop)tapPane else -1
        val wasSecondary = tap>=0 && (tap==1)!=inspectorPrimary
        val handled=if(peekPress)true else super.dispatchTouchEvent(e)
        if(e.actionMasked==MotionEvent.ACTION_UP){
            tapPane=-1;peekPress=false
            if(wasSecondary)post{if(isAttachedToWindow)focusInspector(tap==1)}
        }
        if(e.actionMasked==MotionEvent.ACTION_CANCEL)peekPress=false
        return handled || tap>=0
    }

    override fun onDetachedFromWindow() {
        val old=animation;animation=null;old?.cancel()
        super.onDetachedFromWindow()
    }
}
