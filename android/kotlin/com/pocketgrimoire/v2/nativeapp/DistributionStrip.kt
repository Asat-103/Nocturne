package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import java.util.function.IntConsumer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Shared expressive player-count slider, with exact table columns when
 * expanded and a full, compact track when the adjacent count is displayed. */
internal class DistributionStrip(
    private val h:MainActivity,@JvmField var count:Int,private var onCount:IntConsumer
):View(h) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    @JvmField var expanded=true
    private var dragging=false
    private var startX=0f
    private var startY=0f
    private var visualCount=minOf(maxCount(),count).toFloat()
    private var thumbPulse=0f
    private var motion:ValueAnimator?=null
    private var pulse:ValueAnimator?=null

    init {
        isFocusable=true;contentDescription="Player distribution"
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES
    }
    private fun maxCount()=minOf(15,h.data.maxSetupPlayers())
    fun setCountListener(consumer:IntConsumer){onCount=consumer}
    fun setExpanded(value:Boolean){expanded=value;invalidate()}
    private fun labelWidth()=if(expanded)minOf(h.dp(78f).toFloat(),width*.29f)else h.dp(5f).toFloat()
    private fun cellWidth()=maxOf(1f,(width-labelWidth()-h.dp(5f))/11f)
    private fun center(n:Float)=labelWidth()+(n-5+.5f)*cellWidth()
    private fun center(n:Int)=center(n.toFloat())
    fun setCount(value:Int){
        count=value.coerceIn(5,h.data.maxSetupPlayers())
        val target=minOf(maxCount(),count).toFloat()
        motion?.cancel()
        if(h.data.reduceMotion||dragging||!ValueAnimator.areAnimatorsEnabled()){visualCount=target;invalidate();return}
        motion=ValueAnimator.ofFloat(visualCount,target).apply {
            duration=150;interpolator=DecelerateInterpolator()
            addUpdateListener{visualCount=it.animatedValue as Float;invalidate()};start()
        }
    }
    private fun pulse(press:Boolean){
        pulse?.cancel();val target=if(press)1f else 0f
        if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()){thumbPulse=target;invalidate();return}
        pulse=ValueAnimator.ofFloat(thumbPulse,target).apply{
            duration=120;addUpdateListener{thumbPulse=it.animatedValue as Float;invalidate()};start()
        }
    }
    override fun onDraw(c:Canvas){
        val top=h.dp(43f).toFloat();val rh=h.dp(24f).toFloat();val left=labelWidth();val cw=cellWidth();val right=left+cw*11
        val active=minOf(maxCount(),count);val y=h.dp(23f).toFloat();val track=maxOf(h.dp(9f),1);val x=center(visualCount)
        SliderStyle.drawTrack(h,c,center(5),center(maxCount()),y,MainActivity.LINE,paint)
        if(maxCount()<15){
            paint.color=MainActivity.blend(MainActivity.RAISED,MainActivity.MUTED,.35f);paint.alpha=86
            paint.strokeWidth=track.toFloat();paint.strokeCap=Paint.Cap.ROUND
            c.drawLine(center(maxCount())+track*.6f,y,center(15),y,paint);paint.alpha=255
        }
        SliderStyle.drawTrack(h,c,center(5),x,y,MainActivity.GOLD,paint)
        SliderStyle.drawThumb(h,c,x,y,MainActivity.GOLD,thumbPulse,paint)
        if(!expanded)return
        val radius=h.dp(h.corner(4f)).toFloat()
        paint.color=MainActivity.blend(MainActivity.RAISED,MainActivity.GOLD,.16f)
        c.drawRoundRect(left+(active-5)*cw,top,left+(active-4)*cw,top+rh*5,radius,radius,paint)
        paint.typeface=Typeface.DEFAULT_BOLD;paint.textSize=minOf(h.dp(11f).toFloat(),cw*.63f)
        paint.textAlign=Paint.Align.RIGHT
        val labels=arrayOf("Players","Townsfolk","Outsiders","Minions","Demons")
        for(row in 0 until 5){
            paint.color=if(row==0)MainActivity.TEXT else h.teamColor(row-1)
            val baseline=top+rh*(row+.5f)-(paint.ascent()+paint.descent())/2
            c.drawText(labels[row],left-h.dp(5f),baseline,paint)
            for(col in 5..15){
                paint.textAlign=Paint.Align.CENTER
                paint.color=when{
                    col>maxCount()->MainActivity.blend(MainActivity.SURFACE,MainActivity.MUTED,.45f)
                    col==active->MainActivity.GOLD
                    row==0->MainActivity.MUTED
                    else->h.teamColor(row-1)
                }
                paint.typeface=if(col==active||row==0)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val text=if(row==0){if(col==15)"15+" else col.toString()}else GrimoireData.split(col)[row-1].toString()
                c.drawText(text,center(col),baseline,paint)
            }
            paint.textAlign=Paint.Align.RIGHT;paint.typeface=Typeface.DEFAULT_BOLD;paint.color=MainActivity.LINE;paint.strokeWidth=.8f
            c.drawLine(left,top+rh*(row+1),right,top+rh*(row+1),paint)
        }
        paint.strokeWidth=1f;paint.color=MainActivity.LINE;paint.style=Paint.Style.STROKE
        c.drawRoundRect(left,top,right,top+rh*5,radius,radius,paint);paint.style=Paint.Style.FILL
    }
    private fun apply(n:Int){
        val next=n.coerceIn(5,maxCount())
        if(next!=count){setCount(next);onCount.accept(next)}
    }
    private fun valueAt(x:Float)=((x-center(5))/cellWidth()).roundToInt()+5
    override fun onTouchEvent(e:MotionEvent):Boolean{
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{
                if(e.x<labelWidth()-h.dp(8f))return false
                startX=e.x;startY=e.y;dragging=false;if(startY<h.dp(43f))pulse(true);return true
            }
            MotionEvent.ACTION_MOVE->{
                val dx=e.x-startX;val dy=e.y-startY
                if(!dragging&&abs(dx)>h.dp(7f)&&abs(dx)>abs(dy)*1.3f&&startY<h.dp(43f)){
                    dragging=true;parent?.requestDisallowInterceptTouchEvent(true)
                }
                if(dragging)apply(valueAt(e.x));return true
            }
            MotionEvent.ACTION_UP->{
                if(dragging||hypot(e.x-startX,e.y-startY)<h.dp(12f)){
                    apply(valueAt(e.x));performClick();h.haptic()
                }
                dragging=false;pulse(false);parent?.requestDisallowInterceptTouchEvent(false);return true
            }
            MotionEvent.ACTION_CANCEL->{dragging=false;pulse(false);parent?.requestDisallowInterceptTouchEvent(false);return true}
        }
        return false
    }
    override fun performClick():Boolean{super.performClick();return true}
    override fun onInitializeAccessibilityNodeInfo(info:AccessibilityNodeInfo){
        super.onInitializeAccessibilityNodeInfo(info)
        info.className="android.widget.SeekBar"
        info.rangeInfo=AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,5f,maxCount().toFloat(),minOf(maxCount(),count).toFloat())
        val split=GrimoireData.split(count)
        info.contentDescription="Players $count, ${split[0]} Townsfolk, ${split[1]} Outsiders, ${split[2]} Minions, ${split[3]} Demons"
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS)
    }
    override fun performAccessibilityAction(action:Int,args:Bundle?):Boolean{
        if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id&&args!=null){
            setCount(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE).roundToInt().coerceIn(5,maxCount()));onCount.accept(count);return true
        }
        return super.performAccessibilityAction(action,args)
    }
}
