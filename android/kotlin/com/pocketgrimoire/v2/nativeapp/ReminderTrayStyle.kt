package com.pocketgrimoire.v2.nativeapp

import android.view.View
import android.widget.HorizontalScrollView
import kotlin.math.roundToInt

/** A single native, outlined reminder tray surface for attached and recent tokens. */
internal object ReminderTrayStyle {
    data class Grid(@JvmField val columns:Int,@JvmField val chipPx:Int)
    /** Cell width and token diameter are independent. If two view modes fit the
     * same column count their physical token sizes still remain distinct. */
    @JvmStatic fun grid(widthPx:Int,density:Float,scale:Float,mode:Int):Grid {
        val available=widthPx.coerceAtLeast(1)
        val desired=(intArrayOf(48,66,94)[mode.coerceIn(0,2)]*density*scale).roundToInt()
        val margin=(8*density*maxOf(1f,scale)).roundToInt().coerceAtLeast(2)
        val minimum=(48*density).roundToInt()
        val cell=(desired+margin).coerceAtLeast(minimum+margin)
        val cols=(available/cell).coerceIn(1,12)
        return Grid(cols,desired.coerceAtMost((available/cols-margin).coerceAtLeast(1)))
    }
    @JvmStatic fun apply(h:MainActivity,scroll:HorizontalScrollView){
        scroll.isHorizontalScrollBarEnabled=false
        scroll.isVerticalScrollBarEnabled=false
        scroll.clipToPadding=false
        scroll.overScrollMode=View.OVER_SCROLL_NEVER
        scroll.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,10f)
        scroll.setPadding(h.dp(4f),h.dp(2f),h.dp(4f),h.dp(2f))
        scroll.isFillViewport=true
    }
}
