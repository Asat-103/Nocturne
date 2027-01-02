package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** An empty network-only catalogue keeps the same centered, scroll-safe
 * status and equal-width actions on every available window and pane size.
 * Any existing cached results remain the responsibility of their controller. */
internal class OfflineCatalogueState(
    private val a:Activity,
    private val parent:LinearLayout,
    retry:Runnable,
    saved:Runnable?,
    savedLabel:String="Open Saved Scripts"
){
    private val hidden=LinkedHashMap<View,Int>()
    private val scroll=ScrollView(a).apply{
        tag="catalogue-offline";isFillViewport=true;isVerticalScrollBarEnabled=false
    }
    init{
        val center=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(12),dp(8),dp(12),dp(8))}
        scroll.addView(center,FrameLayout.LayoutParams(-1,-2))
        val column=object:LinearLayout(a){
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                val width=minOf(View.MeasureSpec.getSize(widthMeasureSpec),dp(288))
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),heightMeasureSpec)
            }
        }.apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL;tag="catalogue-offline-content"}
        center.addView(column,LinearLayout.LayoutParams(-1,-2))
        val message=ScriptTools.t(a,"Offline · Connect to the internet",17,MainActivity.TEXT,true).apply{
            gravity=Gravity.CENTER;tag="catalogue-offline-message"
        }
        column.addView(message,LinearLayout.LayoutParams(-1,-2))
        fun addAction(label:String,action:Runnable,margin:Int){
            val b=ScriptTools.button(a,label,false,action).apply{
                // The icon is optional here, whereas the entire label must
                // remain readable even in a narrow pane or enlarged UI.
                text=label;setSingleLine(false);maxLines=2
                minHeight=ScriptTools.touch(a);minimumHeight=minHeight
            }
            column.addView(b,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(margin)})
        }
        addAction("Retry",retry,12)
        if(saved!=null)addAction(savedLabel,saved,8)
        scroll.visibility=View.GONE
        parent.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun dp(n:Int)=ScriptTools.dp(a,n.toFloat())
    fun show(){
        for(i in 0 until parent.childCount){
            val v=parent.getChildAt(i)
            if(v!==scroll){
                if(!hidden.containsKey(v))hidden[v]=v.visibility
                v.visibility=View.GONE
            }
        }
        scroll.visibility=View.VISIBLE
    }
    fun hide(){
        scroll.visibility=View.GONE
        hidden.forEach{(v,visibility)->if(v.parent===parent)v.visibility=visibility}
        hidden.clear()
    }
}
