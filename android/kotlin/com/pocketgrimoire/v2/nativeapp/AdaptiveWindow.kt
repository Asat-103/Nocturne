@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.graphics.Rect
import kotlin.math.max

/** Observed window geometry rather than orientation or device identity. All native
 * workspace decisions share this snapshot; public Rect values are always copies. */
class AdaptiveWindow private constructor(w:Int,h:Int,d:Float,separating:Rect?,span:Boolean,private val home:Boolean) {
    enum class Size { COMPACT, MEDIUM, EXPANDED }
    @JvmField val density=max(.5f,d)
    private val full=Rect(0,0,max(1,w),max(1,h))
    private val area:Rect
    private val hinge:Rect?
    @JvmField val widthPx:Int
    @JvmField val heightPx:Int
    @JvmField val widthDp:Int
    @JvmField val heightDp:Int
    @JvmField val size:Size

    init {
        val gap=separating?.let { raw ->
            val r=Rect(raw)
            if(r.width()==0&&r.height()>0) r.right++
            if(r.height()==0&&r.width()>0) r.bottom++
            r.takeIf{it.intersect(full)&&it.width()>0&&it.height()>0}
        }
        val vertical=gap!=null&&gap.height()>=full.height()/2&&gap.height()>gap.width()
        val horizontal=gap!=null&&!vertical
        val canSpan=span&&gap!=null&&(
            vertical&&gap.left>=px(320)&&full.right-gap.right>=px(280)&&full.height()>=px(480)||
                horizontal&&!home&&full.width()>=px(720)&&gap.top>=px(400)&&full.bottom-gap.bottom>=px(260)
            )
        area=Rect(full)
        if(gap!=null&&!canSpan) {
            if(vertical) {
                if(gap.left>=full.right-gap.right) area.right=gap.left else area.left=gap.right
            } else if(horizontal) {
                if(gap.top>=full.bottom-gap.bottom) area.bottom=gap.top else area.top=gap.bottom
            }
        }
        if(area.width()<=0||area.height()<=0) area.set(full)
        hinge=if(canSpan) Rect(gap!!).apply{offset(-area.left,-area.top)}else null
        widthPx=area.width();heightPx=area.height()
        widthDp=Math.round(widthPx/density);heightDp=Math.round(heightPx/density)
        size=when {
            widthDp<600 -> Size.COMPACT
            widthDp<840 -> Size.MEDIUM
            else -> Size.EXPANDED
        }
    }

    private fun px(n:Int)=Math.round(n*density)
    /** Physical chrome dimensions, separate from the user's text/UI scale.
     * Touch targets remain at least 48dp; large displays gain content instead
     * of enlarged navigation. Gutter is reserved in pane composition. */
    fun gutterPx()=px(if(size==Size.COMPACT)12 else 16)
    fun touchTargetPx()=px(48)
    fun railReservationPx()=px(76)
    fun workspace()=heightDp>=480&&(widthDp>=720||hinge!=null||widthDp>=600&&heightDp>=760)
    fun rail()=home&&area.height()==full.height()&&((heightDp>=480&&widthDp>=840&&widthDp>heightDp)||(heightDp<480&&widthDp>=600))&&(hinge==null||leftPanePx()>=px(400))
    fun railWidthPx()=if(rail())railReservationPx()else 0
    fun contentWidthPx()=max(1,widthPx-railWidthPx())
    fun contentWidthDp()=Math.round(contentWidthPx()/density)
    fun cataloguePane()=workspace()&&((hinge==null&&contentWidthDp()>=(if(heightDp>widthDp)900 else 720))||(hinge!=null&&leftPanePx()-railWidthPx()>=px(300)&&rightPanePx()>=px(280)))
    fun separatingHinge():Rect?=hinge?.let{Rect(it)}
    fun safeBounds()=Rect(area)
    fun fullBounds()=Rect(full)
    fun horizontalHinge()=hinge!=null&&hinge.width()>hinge.height()
    fun topPanePx()=if(horizontalHinge())hinge!!.top else heightPx
    fun bottomPanePx()=if(horizontalHinge())heightPx-hinge!!.bottom else 0
    fun leftPanePx()=if(hinge==null||horizontalHinge())widthPx else hinge.left
    fun rightPanePx()=if(hinge==null||horizontalHinge())0 else widthPx-hinge.right
    fun hingeGapPx()=if(hinge==null)0 else if(horizontalHinge())hinge.height() else hinge.width()
    fun topology()="$size/${workspace()}/${rail()}/${hinge?.flattenToString()?:"flat"}/${area.flattenToString()}"

    companion object {
        @JvmStatic fun geometry(w:Int,h:Int,density:Float,separating:Rect?,span:Boolean,home:Boolean)=AdaptiveWindow(w,h,density,separating,span,home)
        @JvmStatic fun of(h:MainActivity)=forScene(h,h.screen)
        @JvmStatic fun forScene(h:MainActivity,scene:String?):AdaptiveWindow {
            val c=h.resources.configuration
            val metrics=h.resources.displayMetrics
            val d=metrics.density
            val w=when {
                h.adaptiveMeasuredWidthPx>0 -> h.adaptiveMeasuredWidthPx
                c.screenWidthDp>0 -> Math.round(c.screenWidthDp*d)
                else -> metrics.widthPixels
            }
            val height=when {
                h.adaptiveMeasuredHeightPx>0 -> h.adaptiveMeasuredHeightPx
                c.screenHeightDp>0 -> Math.round(c.screenHeightDp*d)
                else -> metrics.heightPixels
            }
            val home=scene=="home"
            val fold=h.adaptiveSeparatingHinge
            val settingsSpan=h.currentHomeTab==4&&fold!=null&&fold.left>=Math.round(320*d)&&w-fold.right>=Math.round(320*d)
            val span=scene=="board"||home&&(h.currentHomeTab==0||h.currentHomeTab==1||h.currentHomeTab==6||h.currentHomeTab==7||settingsSpan)
            return geometry(w,height,d,fold,span,home)
        }
    }
}

