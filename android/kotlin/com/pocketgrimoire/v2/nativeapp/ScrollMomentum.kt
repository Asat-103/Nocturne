@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import java.util.function.BooleanSupplier
import java.util.function.IntConsumer
import java.util.function.IntSupplier
import kotlin.math.abs

/**
 * Shared partial-header settle behavior for ScrollView and virtual ListView.
 * Native drag/fling remains the authority. A quiet interval is restarted on
 * every actual position change; only the small, partially collapsed region
 * snaps, leaving ordinary long-list momentum and the chosen content intact.
 */
class ScrollMomentum(private val view: View, private val host: MainActivity,
                     private val boundary: IntSupplier, private val offset: IntSupplier,
                     private val move: IntConsumer, private val active: BooleanSupplier, private val userOnly:Boolean) {
    private var touching=false
    private var nativeFling=false
    private var armed=false
    private var snapping=false
    private var snap: ValueAnimator?=null
    private val settleTask=Runnable { settle() }

    fun beginTouch() {
        touching=true;armed=true;nativeFling=false
        view.removeCallbacks(settleTask)
        cancelSnap()
    }
    fun endTouch() {
        touching=false
        queue()
    }
    fun cancelTouch() {
        touching=false;armed=false;nativeFling=false
        view.removeCallbacks(settleTask);cancelSnap()
    }
    // AbsListView exposes its real fling state. Never race it with a snap,
    // even if a slow or quantized fling produces no position callback.
    fun nativeFling(active:Boolean) {
        nativeFling=active
        if(active) view.removeCallbacks(settleTask) else if(!touching) queue()
    }
    fun positionChanged() {
        if(!touching&&!snapping) queue()
    }
    private fun eligible(): Boolean {
        val y=offset.asInt
        return view.isAttachedToWindow&&active.asBoolean&&(!userOnly||armed)&&!touching&&!nativeFling&&!snapping&&y>0&&y<boundary.asInt.coerceAtLeast(1)
    }
    private fun queue() {
        view.removeCallbacks(settleTask)
        if(eligible()||userOnly&&armed&&!touching&&!nativeFling&&!snapping&&view.isAttachedToWindow) view.postDelayed(settleTask,95L)
    }
    fun settle() {
        if(!eligible()){if(!touching&&!nativeFling&&!snapping)armed=false;return}
        armed=false
        val y=offset.asInt
        val end=boundary.asInt.coerceAtLeast(1)
        val target=if(y*2<end)0 else end
        snapping=true
        if(host.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()) {
            // Suppress nested callbacks when the content is shorter than the span.
            try{move.accept(target)}finally{snapping=false}
            return
        }
        val next=ValueAnimator.ofInt(y,target)
        snap=next
        next.duration=minOf(280,160+abs(target-y)).toLong()
        next.interpolator=DecelerateInterpolator(1.6f)
        next.addUpdateListener { animator ->
            if(snap===animator&&view.isAttachedToWindow&&active.asBoolean)
                move.accept(animator.animatedValue as Int)
        }
        next.addListener(object:AnimatorListenerAdapter(){
            override fun onAnimationEnd(animation:Animator) {
                if(snap===animation){snap=null;snapping=false}
            }
        })
        next.start()
    }
    private fun cancelSnap() {
        val old=snap
        snap=null
        snapping=false
        old?.cancel()
    }
    fun detach() {
        touching=false;armed=false;nativeFling=false
        view.removeCallbacks(settleTask)
        cancelSnap()
    }
}


/** Keep native drag coordinates in the DOWN viewport's window coordinate
 * space. Header collapse moves a scroll widget's top while it owns a pointer;
 * passing that shift to ScrollView/ListView makes every next MOVE feed back
 * into the scroll distance and velocity. DOWN and child hit-testing are left
 * untouched. The original MotionEvent is never modified. */
class StableScrollTouch(private val view:View) {
    private val location=IntArray(2)
    private var anchorX=0
    private var anchorY=0
    private var active=false
    fun event(original:MotionEvent):MotionEvent {
        view.getLocationOnScreen(location)
        val action=original.actionMasked
        if(action==MotionEvent.ACTION_DOWN) {
            anchorX=location[0];anchorY=location[1];active=true
            return original
        }
        if(!active)return original
        val dx=location[0]-anchorX;val dy=location[1]-anchorY
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)active=false
        if(dx==0&&dy==0)return original
        return MotionEvent.obtain(original).apply { offsetLocation(dx.toFloat(),dy.toFloat()) }
    }
    fun reset(){active=false}
}
