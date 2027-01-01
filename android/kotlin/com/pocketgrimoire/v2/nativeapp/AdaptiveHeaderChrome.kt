package com.pocketgrimoire.v2.nativeapp

/** Shared physical separation of the landscape navigation plate and page header.
 * Folded/phone layouts retain their existing safe-pane geometry. */
internal object AdaptiveHeaderChrome {
    fun flatRail(window:AdaptiveWindow)=window.rail()&&window.separatingHinge()==null
    fun railInset(window:AdaptiveWindow)=Math.round(4f*window.density)
    // Match the rail's 4dp outer inset plus five dp of breathing room inside
    // the board's rounded header. Page controls align on the same baseline.
    fun controlTop(h:MainActivity,window:AdaptiveWindow)=railInset(window)+h.dp(5f)
    // Board uses the same Home navigation topology for its rail, although its
    // own AdaptiveWindow is intentionally marked as a non-Home scene.
    fun actionTop(h:MainActivity,window:AdaptiveWindow):Int {
        val home=if(window.separatingHinge()==null) AdaptiveWindow.geometry(window.widthPx,window.heightPx,window.density,null,true,true) else window
        return if(flatRail(home))controlTop(h,home)else h.dp(8f)
    }
}
