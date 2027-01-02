package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Path
import android.os.SystemClock
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** The anchored Add palette supports taps, double taps, and hold-to-select. */
internal class AddPalette(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.bg(fill:Int,stroke:Int,radius:Int)=bg(fill,stroke,radius.toFloat())
    private var lastTap=-1L
    fun menu() {
        if(h.addPanelActive()) { h.dismissUserSheet();return }
        var pull=h.pendingPullKey=="Add"
        var anchor=if(pull) h.tabFor("Add") else h.dockTabs?.findViewWithTag<TextView>("dock-add")
        if(anchor==null) { anchor=h.tabFor("Add");pull=true }
        if(anchor==null) return
        val now=SystemClock.uptimeMillis()
        if(h.addStrip!=null) {
            val quick=anchor===h.addAnchor && lastTap>=0 && now-lastTap<=InteractionPreferences.doubleTapTimeout(h)
            val fromPull=h.addStripPull;dismiss()
            if(quick) { h.pendingPullKey=if(fromPull) "Add" else null;h.openDock("Add") { h.reminderPicker(-1) };h.haptic() }
            return
        }
        show(anchor,pull);if(h.addStrip!=null) lastTap=now
    }
    fun dismiss() {
        lastTap=-1;val old=h.addStrip ?: return;h.addStrip=null;old.animate().cancel()
        if(old is ViewGroup) for(i in 0 until old.childCount) old.getChildAt(i).animate().cancel()
        (old.parent as? ViewGroup)?.removeView(old)
        h.addAnchor?.let { anchor ->
            if(h.addStripPull) { h.decorateFolder(anchor,"Add",false);anchor.background=h.folderTabSurface("Add",false) }
            else { anchor.text="Add";anchor.setTextColor(TEXT);anchor.setCompoundDrawablesWithIntrinsicBounds(null,IconGlyph.drawable(h,"plus",TEXT,20),null,null);anchor.contentDescription="Add";anchor.background=h.bg(RAISED,0,11) }
        }
        h.addAnchor=null;h.addStripTargets.clear();h.updateBackRegistration()
    }
    private fun show(anchor:TextView,pull:Boolean) {
        if(h.addPanelActive() || h.boardFrame==null || anchor.width==0) return
        h.closeSheet();h.addAnchor=anchor;h.addStripPull=pull;val a=IntArray(2);val b=IntArray(2);anchor.getLocationOnScreen(a)
        val popupHost=(if(!pull && h.grimExternalDock()) h.root else h.boardFrame) ?: return;popupHost.getLocationOnScreen(b)
        val ax=a[0]-b[0];val ay=a[1]-b[1];val aw=anchor.width;val ah=anchor.height
        val edge=when { pull->h.edgeFor("Add");h.grimExternalDock() && (h.grimLayoutPlan?.railWidth ?: 0)>0->FourEdgePacking.LEFT;h.grimBoardSideDock()->FourEdgePacking.RIGHT;else->FourEdgePacking.BOTTOM }
        val horizontal=FourEdgePacking.vertical(edge)
        val cell=maxOf(dp(48),h.touchSize());val gap=dp(2);val pad=dp(3);val overlap=if(pull) 0 else dp(8)
        val w=if(horizontal) cell*3+gap*2+pad*2+overlap else aw
        val height=if(horizontal) ah else cell*3+gap*2+pad*2+overlap
        var x=when(edge){FourEdgePacking.RIGHT->ax-w+overlap;FourEdgePacking.LEFT->ax+aw-overlap;else->ax}
        var y=when(edge){FourEdgePacking.BOTTOM->ay-height+overlap;FourEdgePacking.TOP->ay+ah-overlap;else->ay}
        if(!pull && edge==FourEdgePacking.BOTTOM) y-=dp(7)
        var maxX=popupHost.width-(if(h.grimBoardSideDock()) dp(96) else 0)
        if(!pull && h.grimBoardSideDock()) maxX=ax+overlap
        if(pull) {
            val minX=h.canvasLeft();val minY=h.canvasTop();x=maxOf(minX,minOf(minX+h.pullRailWidth()-w,x));y=maxOf(minY,minOf(minY+h.pullRailHeight()-height,y))
        } else { x=maxOf(0,minOf(maxX-w,x));y=maxOf(0,minOf(popupHost.height-height,y)) }
        val strip=if(horizontal) h.row() else h.vertical();strip.setPadding(pad,pad,pad+(if(horizontal) overlap else 0),pad+(if(horizontal) 0 else overlap));strip.background=h.bg(PANEL,0,13);strip.tag="grimoire-add-strip"
        val inwardPositive=edge==FourEdgePacking.TOP || edge==FourEdgePacking.LEFT
        val labels=listOf("Reminder tokens","Character / Traveller","Fabled & Loric").let { if(inwardPositive) it.reversed() else it }
        val icons=listOf("plus","user-round","sparkles").let { if(inwardPositive) it.reversed() else it }
        val choices=listOf<Runnable>(Runnable { h.reminderPicker(-1) },Runnable(h::addPlayerMenu),Runnable(h::fabledMenu)).let { if(inwardPositive) it.reversed() else it }
        h.addStripTargets.clear()
        for(i in labels.indices) {
            val option=h.vectorButton(icons[i],labels[i]) { dismiss();h.openDock("Add",choices[i]) }
            option.contentDescription=labels[i];val reminder=labels[i]=="Reminder tokens";option.isSelected=reminder
            if(!pull && !horizontal) {
                option.text=when { labels[i].startsWith("Reminder")->"Reminder";labels[i].startsWith("Character")->"Character";else->"Support" }
                option.textSize=10f;option.setSingleLine(true);option.setPadding(dp(1),dp(2),dp(1),dp(2));option.setCompoundDrawablesWithIntrinsicBounds(null,IconGlyph.drawable(h,icons[i],if(reminder) ON_ACCENT else TEXT,17),null,null);h.fitLine(option,8f,10f)
            } else if(reminder) IconGlyph.apply(option,icons[i],ON_ACCENT,20,false)
            option.setTextColor(if(reminder) ON_ACCENT else TEXT);option.background=h.bg(if(reminder) GOLD else RAISED,0,9)
            val sz=if(horizontal) LinearLayout.LayoutParams(cell,-1) else LinearLayout.LayoutParams(-1,cell);if(i>0) { if(horizontal) sz.leftMargin=gap else sz.topMargin=gap };strip.addView(option,sz);h.addStripTargets.add(option)
        }
        val f=FrameLayout.LayoutParams(w,height,Gravity.TOP or Gravity.LEFT);f.leftMargin=x;f.topMargin=y
        val clip=object:FrameLayout(h) {
            val canvasMask=Path()
            override fun dispatchDraw(c:Canvas) {
                if(!pull) { super.dispatchDraw(c);return }
                val save=c.save();c.clipRect(0,0,width,this.height);h.clipToGrimCanvas(c,this,canvasMask);super.dispatchDraw(c);c.restoreToCount(save)
            }
        }
        clip.tag="grimoire-add-strip";clip.clipChildren=true;clip.clipToPadding=true
        // Pull stacking may lower/raise the navigation after closeSheet(). Use
        // the actual current layer, not a hard-coded elevation from the old stack.
        val navZ=(if(pull) h.folderRail?.z else h.dockTabs?.z) ?: dp(if(pull) 5 else 6).toFloat()
        clip.elevation=(navZ-maxOf(.5f,dp(1)*.5f)).coerceAtLeast(0f)
        clip.addView(strip,FrameLayout.LayoutParams(-1,-1));popupHost.addView(clip,f);h.addStrip=clip
        anchor.contentDescription="Cancel Add"
        if(pull) { anchor.text="";IconGlyph.apply(anchor,"x",TEXT,20,false);anchor.background=h.bg(RAISED,0,10) }
        else { anchor.text="Cancel";anchor.setCompoundDrawablesWithIntrinsicBounds(null,IconGlyph.drawable(h,"x",ON_ACCENT,20),null,null);anchor.background=h.bg(GOLD,0,11);anchor.setTextColor(ON_ACCENT) }
        if(!h.data.reduceMotion) {
            strip.translationX=(if(horizontal) if(edge==FourEdgePacking.RIGHT) w else -w else 0).toFloat();strip.translationY=(if(horizontal) 0 else if(edge==FourEdgePacking.BOTTOM) height else -height).toFloat()
            strip.animate().translationX(0f).translationY(0f).setInterpolator(DecelerateInterpolator()).setDuration(190).start()
        };h.updateBackRegistration()
    }
    private fun targetAt(x:Float,y:Float):View? {
        val strip=h.addStrip ?: return null;val clip=IntArray(2);strip.getLocationOnScreen(clip)
        if(x<clip[0] || x>=clip[0]+strip.width || y<clip[1] || y>=clip[1]+strip.height) return null
        for(option in h.addStripTargets) { val loc=IntArray(2);option.getLocationOnScreen(loc);if(x>=loc[0] && x<loc[0]+option.width && y>=loc[1] && y<loc[1]+option.height) return option }
        return null
    }
    fun bindHold(button:TextView) {
        button.setOnTouchListener(object:View.OnTouchListener {
            var sx=0f;var sy=0f;var held=false;var timer:Runnable?=null;var highlight:View?=null
            override fun onTouch(v:View,e:MotionEvent):Boolean {
                val a=e.actionMasked
                when(a) {
                    MotionEvent.ACTION_DOWN -> {
                        sx=e.rawX;sy=e.rawY;held=false;highlight=null
                        timer=Runnable { if(h.addStrip==null && !h.addPanelActive()) { held=true;show(button,false);h.haptic();v.parent.requestDisallowInterceptTouchEvent(true) } }
                        v.postDelayed(timer,InteractionPreferences.holdTimeout(h,false))
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if(held) {
                            val target=targetAt(e.rawX,e.rawY)
                            if(highlight!==target) {
                                highlight?.let { it.background=h.bg(if(it.isSelected) GOLD else RAISED,0,9) }
                                highlight=target;target?.let { it.background=h.bg(if(it.isSelected) GOLD else RAISED,GOLD,9);h.haptic() }
                            }
                        } else if(kotlin.math.hypot(e.rawX-sx,e.rawY-sy)>dp(9)) timer?.let { v.removeCallbacks(it) }
                    }
                    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
                        timer?.let { v.removeCallbacks(it) };v.parent.requestDisallowInterceptTouchEvent(false)
                        if(held) { val target=if(a==MotionEvent.ACTION_UP) targetAt(e.rawX,e.rawY) else null;if(target!=null) target.performClick() else dismiss() }
                        else if(a==MotionEvent.ACTION_UP && kotlin.math.hypot(e.rawX-sx,e.rawY-sy)<dp(12)) v.performClick()
                    }
                }
                return true
            }
        })
    }
}
