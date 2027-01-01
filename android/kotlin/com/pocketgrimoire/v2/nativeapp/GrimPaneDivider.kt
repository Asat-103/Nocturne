package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.abs

/** Resize the tabletop/reference split, retaining the mounted board, tokens
 * and active panel. Physical hinges remain fixed. Tapping also moves to a
 * reading-focused height for keyboard or accessibility users. */
internal class GrimPaneDivider(
    private val host:MainActivity,
    private val upper:View,
    private val lower:View,
    private val defaultWeight:Float
):View(host){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var initialY=0f
    private var initialUpper=0f
    private var startWeight=defaultWeight
    private var dragged=false
    private var fraction=defaultWeight/(1f+defaultWeight)
    init{
        tag="grim-pane-divider";isClickable=true;isFocusable=true
        contentDescription="Resize the Grimoire and Storyteller panel. Tap to switch focus or drag to adjust."
        setOnClickListener {
            host.haptic()
            setFraction(if(fraction<.42f)defaultWeight/(1f+defaultWeight)else .34f)
        }
    }
    override fun onDraw(canvas:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        val lineInset=host.dp(7f).toFloat()
        paint.color=MainActivity.LINE;paint.strokeWidth=host.dp(1f).coerceAtLeast(1).toFloat()
        canvas.drawLine(lineInset,h*.5f,w-lineInset,h*.5f,paint)
        paint.color=if(isPressed)MainActivity.GOLD else MainActivity.MUTED
        paint.strokeCap=Paint.Cap.ROUND;paint.strokeWidth=host.dp(4f).coerceAtLeast(2).toFloat()
        val half=host.dp(20f).toFloat()
        canvas.drawLine(w*.5f-half,h*.5f,w*.5f+half,h*.5f,paint)
    }
    private fun setFraction(value:Float){
        val available=upper.height+lower.height
        if(available<=0)return
        // Prioritize usability at normal tablet height; when an IME shrinks
        // the workspace, use fractional bounds rather than forcing overflow.
        val minUpper=minOf(host.dp(185f)/available.toFloat(),.34f)
        val minLower=minOf(host.dp(250f)/available.toFloat(),.44f)
        fraction=value.coerceIn(minUpper,1f-minLower)
        val p=upper.layoutParams as? LinearLayout.LayoutParams?:return
        val q=lower.layoutParams as? LinearLayout.LayoutParams?:return
        p.height=0;p.weight=fraction
        q.height=0;q.weight=1f-fraction
        upper.layoutParams=p;lower.layoutParams=q
        invalidate()
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{
                initialY=e.rawY;initialUpper=upper.height.toFloat();startWeight=fraction
                dragged=false;isPressed=true;invalidate()
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE->{
                val dy=e.rawY-initialY
                if(!dragged&&abs(dy)>host.dp(7f))dragged=true
                if(dragged){
                    val available=upper.height+lower.height
                    if(available>0)setFraction((initialUpper+dy)/available)
                }
                return true
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                parent?.requestDisallowInterceptTouchEvent(false);isPressed=false;invalidate()
                if(e.actionMasked==MotionEvent.ACTION_CANCEL&&dragged)setFraction(startWeight)
                else if(!dragged&&e.actionMasked==MotionEvent.ACTION_UP)performClick()
                return true
            }
        }
        return true
    }
}
