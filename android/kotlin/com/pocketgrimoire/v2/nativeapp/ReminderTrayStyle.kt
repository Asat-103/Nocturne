package com.pocketgrimoire.v2.nativeapp

import android.view.View
import android.widget.HorizontalScrollView

/** A single native, outlined reminder tray surface for attached and recent tokens. */
object ReminderTrayStyle {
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
