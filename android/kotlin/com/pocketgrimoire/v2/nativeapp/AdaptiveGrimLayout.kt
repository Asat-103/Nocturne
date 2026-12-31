package com.pocketgrimoire.v2.nativeapp

import kotlin.math.max
import kotlin.math.min

/** The Storyteller workspace is an adaptive supporting-pane layout, rather
 * than forcing a phone UI into a larger region. Portrait uses one real detail
 * pane beneath the playing surface; landscape supplies full-height panes;
 * separating hinges never carry a tap target. Navigation shares Home's actual
 * rail sizes and bottom slot geometry. */
object AdaptiveGrimLayout {
    class Plan internal constructor(
        @JvmField val external:Boolean,
        @JvmField val railWidth:Int,
        @JvmField val bottomReserve:Int,
        @JvmField val dockWidth:Int,
        @JvmField val dockBottomOffset:Int,
        @JvmField val topDockReserve:Int,
        @JvmField val foldRightNav:Boolean,
        @JvmField val stacked:Boolean,
        @JvmField val horizontalFold:Boolean,
        @JvmField val boardWidth:Int,
        @JvmField val inspectorWidth:Int,
        @JvmField val gap:Int,
        @JvmField val boardWeight:Float
    )
    @JvmStatic fun plan(w:AdaptiveWindow):Plan{
        val d=w.density
        fun px(n:Int)=Math.round(n*d)
        val hinge=w.separatingHinge()
        val horizontalFold=w.horizontalHinge()
        // Build the same nav topology that Home uses, not a separate rule
        // based on "tablet", orientation configuration, or player count.
        val home=AdaptiveWindow.geometry(w.widthPx,w.heightPx,d,hinge,true,true)
        val external=w.workspace()||home.rail()||w.widthDp>w.heightDp
        val rail=if(external&&!horizontalFold)home.railWidthPx() else 0
        val footer=if(external&&rail==0)px(83) else 0
        val topDock=horizontalFold&&w.topPanePx()>w.bottomPanePx()
        val bottomReserve=if(topDock)0 else footer
        val dockBottom=if(topDock)w.heightPx-w.topPanePx()else 0
        val foldNav=external&&hinge!=null&&!horizontalFold&&rail==0
        val dockWidth=if(rail>0)rail else if(foldNav)w.rightPanePx()else w.widthPx
        val available=max(1,w.widthPx-rail)
        val stacked=horizontalFold||hinge==null&&w.heightDp>=w.widthDp*1.05f
        val gap=if(hinge!=null&&!horizontalFold)w.hingeGapPx() else w.gutterPx()
        val boardWidth:Int
        val paneWidth:Int
        if(stacked){
            boardWidth=available
            paneWidth=max(1,available-px(10))
        }else if(hinge!=null){
            boardWidth=max(1,w.leftPanePx()-rail)
            paneWidth=max(1,w.rightPanePx()-px(5))
        }else{
            // Keep the board primary while bounding inspector reading width.
            paneWidth=min(px(410),max(px(302),Math.round(available*.34f))).coerceAtMost(max(px(220),available-gap-px(304)-px(8)))
            boardWidth=max(1,available-gap-paneWidth-px(8))
        }
        // Portrait favors the board while preserving useful reading space.
        // The mounted divider can expand the inspector when required.
        val boardWeight=if(w.heightDp>=1000)1.30f else 1.12f
        return Plan(external,rail,bottomReserve,dockWidth,dockBottom,if(topDock)footer else 0,foldNav,stacked,horizontalFold,boardWidth,paneWidth,gap,boardWeight)
    }
    @JvmStatic fun railCellHeight(w:AdaptiveWindow,count:Int):Int{
        val short=w.heightDp<480||w.heightDp<count*63+76
        return Math.round((if(short)52 else 60)*w.density)
    }
    @JvmStatic fun rightNavCount(w:AdaptiveWindow,count:Int):Int{
        val margin=Math.round(8*w.density)
        val cellMin=Math.round(48*w.density)
        val leftW=max(1,w.leftPanePx()-2*margin)
        val rightW=max(1,w.rightPanePx()-2*margin)
        var split=Math.round(count*leftW.toFloat()/max(1,leftW+rightW)).coerceIn(1,count-1)
        while(split*cellMin>leftW&&split>1)split--
        while((count-split)*cellMin>rightW&&split<count-1)split++
        return count-split
    }
}
