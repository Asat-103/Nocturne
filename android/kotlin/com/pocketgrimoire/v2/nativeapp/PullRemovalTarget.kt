package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/** Drop target only exists during an explicit long-press reorder, clipped to Gold. */
internal class PullRemovalTarget(private val h:MainActivity){
    private var target:TextView?=null
    private var parent:FrameLayout?=null
    private var active=false
    fun show(rail:FrameLayout){
        clear();parent=rail
        val w=minOf(h.dp(152f), (rail.width*.68f).toInt()).coerceAtLeast(h.dp(48f))
        val height=minOf(h.dp(72f), (rail.height*.40f).toInt()).coerceAtLeast(h.dp(44f))
        val view=h.text("Remove pull tab",12f,MainActivity.MUTED,false)
        view.tag="pull-remove-target";view.gravity=Gravity.CENTER;view.maxLines=2
        IconGlyph.apply(view,"trash-2",MainActivity.MUTED,20,true)
        view.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,14f)
        view.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;view.isClickable=false
        rail.addView(view,FrameLayout.LayoutParams(w,height,Gravity.CENTER));view.elevation=h.dp(16f).toFloat();target=view
        if(!h.data.reduceMotion){view.alpha=0f;view.scaleX=.9f;view.scaleY=.9f;view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start()}
    }
    fun contains(rawX:Float,rawY:Float):Boolean{
        val rail=parent?:return false;val view=target?:return false
        val at=IntArray(2);rail.getLocationOnScreen(at)
        val p=view.layoutParams
        return hit(rawX-at[0],rawY-at[1],rail.width,rail.height,p.width,p.height)
    }
    fun update(rawX:Float,rawY:Float):Boolean{
        val over=contains(rawX,rawY);val view=target?:return over
        if(active!=over){
            active=over;h.haptic()
            val tint=if(over)MainActivity.RED else MainActivity.MUTED
            view.text=if(over)"Release to remove" else "Remove pull tab"
            view.setTextColor(tint);IconGlyph.apply(view,"trash-2",tint,20,true)
            view.background=h.bg(MainActivity.SURFACE,if(over)MainActivity.RED else MainActivity.LINE,14f)
            if(!h.data.reduceMotion)view.animate().scaleX(if(over)1.06f else 1f).scaleY(if(over)1.06f else 1f).setDuration(100).start()
        }
        return over
    }
    fun clear(){target?.let{it.animate().cancel();(it.parent as? ViewGroup)?.removeView(it)};target=null;parent=null;active=false}
    companion object{
        @JvmStatic fun hit(x:Float,y:Float,w:Int,h:Int,targetWidth:Int,targetHeight:Int):Boolean{
            if(w<=0||h<=0||targetWidth<=0||targetHeight<=0)return false
            return x>=(w-targetWidth)*.5f&&x<(w+targetWidth)*.5f&&y>=(h-targetHeight)*.5f&&y<(h+targetHeight)*.5f
        }
    }
}
