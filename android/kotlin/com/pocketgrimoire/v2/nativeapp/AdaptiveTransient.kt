package com.pocketgrimoire.v2.nativeapp

import android.graphics.Rect
import kotlin.math.min
import kotlin.math.max

/** Transient composition uses the available pane, rather than device orientation.
 * Dialogs never bridge a separating hinge; the opaque player reveal remains a
 * full-window privacy surface with content on one unobstructed pane. */
internal object AdaptiveTransient {
    @JvmStatic fun pane(window:AdaptiveWindow):Rect {
        val area=window.safeBounds()
        val fold=window.separatingHinge()?:return area
        if(window.horizontalHinge()){
            if(fold.top>=window.heightPx-fold.bottom) area.bottom=area.top+fold.top
            else area.top+=fold.bottom
        }else{
            if(fold.left>=window.widthPx-fold.right) area.right=area.left+fold.left
            else area.left+=fold.right
        }
        return area
    }
    @JvmStatic fun floating(window:AdaptiveWindow):Boolean =
        window.widthDp>=600 || !pane(window).equals(window.fullBounds())
    @JvmStatic fun width(window:AdaptiveWindow,caption:String?):Int {
        if(!floating(window))return -1
        val area=pane(window)
        val target=when(caption){
            "Setup" -> if(window.heightDp<720) 768 else 680
            "Character","Script reference","Player layout","Info layout","Reminder tray","Characters","Bag","Select characters" -> 680
            "Share script","End game","Confirm","Delete info token?","Setup options" -> 440
            "Front artwork","Reverse artwork","New info token","Edit info token","Token actions" -> 520
            "Make Nocturne yours" -> if(window.widthDp>=840&&window.separatingHinge()==null)700 else 560
            else -> 560
        }
        val inset=(32*window.density).toInt()
        return max(1,min(area.width()-inset,(target*window.density).toInt()))
    }
    @JvmStatic fun height(window:AdaptiveWindow):Int =
        max(1,pane(window).height()-if(floating(window)&&window.heightDp>=480)(24*window.density).toInt() else 0)
    /** Search a small set of readable grids against actual draw space. */
    @JvmStatic fun drawGrid(widthDp:Int,heightDp:Int,count:Int):IntArray {
        val n=max(1,count)
        val room=max(100,heightDp-192)
        var bestCols=1
        var bestSize=0
        for(cols in 1..min(8,n)){
            val rows=(n+cols-1)/cols
            val side=min(148,min((widthDp-cols*6)/cols,(room-rows*10)/rows))
            if(side>bestSize){bestSize=side;bestCols=cols}
        }
        return intArrayOf(bestCols,max(72,bestSize))
    }
    @JvmStatic fun splitSetup(widthDp:Int,heightDp:Int):Boolean =
        widthDp>=720 && heightDp in 420..720
}
