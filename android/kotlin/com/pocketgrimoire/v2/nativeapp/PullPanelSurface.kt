package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.graphics.drawable.*
import android.os.Build
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ImageSpan
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Native pull handles and panel clipping keep the mating edge inside the gold canvas. */
/** Weak view keys make opening order scene-local without retaining closed panels. */
internal object PullStackOrder {
    private val order=java.util.WeakHashMap<View,Long>()
    private var next=0L
    fun register(view:View){ order[view]=++next }
    fun inherit(view:View,old:View){order[view]=order[old] ?: ++next}
    fun of(view:View?):Long=if(view==null) -1L else order[view] ?: -1L
}
internal class PullPanelSurface(private val h:MainActivity) {
    private val closeSides=java.util.WeakHashMap<TextView,Int>()
    private val flapArrows=java.util.WeakHashMap<TextView,Int>()
    private val occlusionOpened=linkedMapOf<String,View>()
    private val railLocation=IntArray(2)
    private val panelLocation=IntArray(2)
    private val canvasRect=Rect()
    private val panelBounds=Rect()
    private val flapBounds=Rect()
    private val anchorBounds=Rect()
    private val candidateBounds=Rect()
    fun stackOrder(view:View)=PullStackOrder.of(view)
    fun currentPhysicalFolder():String? {
        if((h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary()==false)return if(h.coverDrawer!=null)"Cover" else null
        return listOfNotNull(h.nightDrawer,h.notesDrawer).maxByOrNull(PullStackOrder::of)?.tag?.toString() ?: if(h.coverDrawer!=null) "Cover" else null
    }
    fun physicalAboveSheet():Boolean {
        val key=currentPhysicalFolder()
        if(key==null || key=="Cover")return false
        if(!h.adaptiveGrim()&&h.dockSurface!=null && !SheetController.isPullPage(h.activePage)) return false
        return PullStackOrder.of(h.folderFor(key))>PullStackOrder.of(h.dockSurface)
    }
    private fun activeSurfaces(result:MutableMap<String,View> = linkedMapOf()):Map<String,View> {
        result.clear()
        h.coverDrawer?.let { result["Cover"]=it }
        if((h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary()==false)return result
        h.notesDrawer?.let { result["Notes"]=it }
        h.nightDrawer?.let { result["Night"]=it }
        val history=h.sheetHistory.descendingIterator();while(history.hasNext()){val page=history.next();val id=page.edgePullKey;val surface=page.retainedSurface;if(id!=null&&surface!=null)result[id]=surface}
        h.activePage?.edgePullKey?.let { id->h.dockSurface?.let { result[id]=it } }
        return result
    }
    private fun updateStackElevation(){
        val surfaces=linkedSetOf<View>()
        // The cover is a privacy base, not a competing Storyteller panel.
        h.coverDrawer?.elevation=dp(2).toFloat()
        h.closingFolders["Cover"]?.elevation=dp(2).toFloat()
        h.nightDrawer?.let(surfaces::add);h.notesDrawer?.let(surfaces::add)
        h.closingFolders.filterKeys{it!="Cover"}.values.forEach(surfaces::add)
        for(page in h.sheetHistory)page.retainedSurface?.let(surfaces::add)
        h.dockSurface?.let(surfaces::add)
        fun regular(surface:View):Boolean = when(surface){
            h.dockSurface -> !SheetController.isPullPage(h.activePage)
            h.nightDrawer,h.notesDrawer -> surface.tag?.toString() !in h.visiblePullOrder()
            else -> h.sheetHistory.any{it.retainedSurface===surface&&!SheetController.isPullPage(it)}
        }
        var z=4
        fun place(surface:View){
            surface.elevation=dp(z).toFloat()
            for(page in h.sheetHistory)if(page.retainedSurface===surface)page.shield?.elevation=dp(z+1).toFloat()
            z+=3
        }
        for(surface in surfaces.filterNot(::regular).sortedBy(PullStackOrder::of)) place(surface)
        // Rail controls belong to the Grimoire, below independent tab-bar sheets.
        h.folderRail?.elevation=dp(z+1).toFloat()
        z+=3
        for(surface in surfaces.filter(::regular).sortedBy(PullStackOrder::of)) place(surface)
        h.dockTabs?.elevation=dp(z+2).toFloat();PersistentTabBar.syncDock(h.dockTabs)
    }
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.bg(fill:Int,stroke:Int,radius:Int)=bg(fill,stroke,radius.toFloat())
    fun tab(label:String,on:Runnable):TextView {
        val t=h.pill("",false,on);t.background=tabSurface(label,false);t.setPadding(dp(6),dp(5),dp(6),dp(5));decorate(t,label,false)
        if(h.physicalFolder(label)) h.bindFolderHandle(t,label,on) else bindLauncher(t,label)
        if(label=="Undo") { t.isEnabled=h.data.canUndoBoard();t.alpha=if(t.isEnabled) 1f else .48f }
        h.reserveTabEdge(t)
        t.accessibilityDelegate=object:View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(v:View,n:AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(v,n)
                val labels=arrayOf("Move to right edge","Move to left edge","Move to top edge","Move to bottom edge")
                for(e in labels.indices) n.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1022000+e,labels[e]))
            }
            override fun performAccessibilityAction(v:View,action:Int,b:Bundle?):Boolean {
                val e=action-0x1022000
                if(e in 0..3 && h.currentFolder()==null && !h.hasActiveSheet()) {
                    val anchor=FourEdgePacking.anchor(h.uiPersonalization.pullPositions().getOrDefault(label,500));val positions=LinkedHashMap(h.uiPersonalization.pullPositions());positions[label]=FourEdgePacking.pack(e,anchor)
                    h.uiPersonalization.applyPullLayout(h.uiPersonalization.pullOrder(),positions,true);h.markPullUsed();h.refreshPullSlots(true);h.board?.requestLayout();return true
                }
                return super.performAccessibilityAction(v,action,b)
            }
        };return t
    }
    fun bindLauncher(v:View,label:String) {
        v.setOnTouchListener(object:View.OnTouchListener {
            var x=0f;var y=0f;var moving=false;var hold:Runnable?=null
            override fun onTouch(t:View,e:MotionEvent):Boolean {
                when(e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        x=e.rawX;y=e.rawY;moving=false
                        hold=Runnable { if(h.currentFolder()==null && !h.hasActiveSheet()) { h.markPullUsed();moving=true;h.haptic();t.scaleX=.94f;t.scaleY=.94f;t.parent.requestDisallowInterceptTouchEvent(true);h.showPullHint(label,x,y) } }
                        t.postDelayed(hold,450)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if(moving) h.previewPullTab(label,e.rawX,e.rawY)
                        else if(hold!=null && kotlin.math.hypot(e.rawX-x,e.rawY-y)>dp(8)) { t.removeCallbacks(hold);hold=null }
                    }
                    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> {
                        hold?.let { t.removeCallbacks(it) };t.parent.requestDisallowInterceptTouchEvent(false);t.scaleX=1f;t.scaleY=1f
                        if(moving) {
                            if(e.actionMasked==MotionEvent.ACTION_UP) h.movePullTab(label,e.rawX,e.rawY) else { h.clearPullHint();h.refreshPullSlots(true) }
                        } else if(e.actionMasked==MotionEvent.ACTION_UP && kotlin.math.hypot(e.rawX-x,e.rawY-y)<dp(12)) t.performClick()
                    }
                };return true
            }
        })
    }
    fun popClose(close:TextView?,label:String,show:Boolean) {
        if(close==null)return
        val wasShown=close.visibility==View.VISIBLE
        if(show==wasShown) {
            if(show && closeSides[close]!=h.edgeFor(label)){stackGlyph(close,label,true);closeSides[close]=h.edgeFor(label)}
            return
        }
        close.animate().cancel();close.visibility=if(show) View.VISIBLE else View.INVISIBLE;close.importantForAccessibility=if(show) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        close.isClickable=show;close.isFocusable=show;if(!show) return
        stackGlyph(close,label,true);closeSides[close]=h.edgeFor(label)
        close.background=h.folderCloseSurface();close.contentDescription="Close "+h.quickToolLabel(label);close.elevation=dp(2).toFloat()
        if(!h.data.reduceMotion) { close.scaleX=.76f;close.scaleY=.76f;close.alpha=0f;close.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(145).start() }
        else { close.scaleX=1f;close.scaleY=1f;close.alpha=1f }
    }
    fun tabSurface(label:String,active:Boolean):Drawable {
        val surface=h.bg(if(active) PANEL else ((PANEL and 0xffffff) or 0x9a000000.toInt()),LINE,10)
        val r=h.dp(h.corner(10f)).toFloat()
        surface.cornerRadii=when(h.edgeFor(label)) {
            FourEdgePacking.RIGHT->floatArrayOf(r,r,0f,0f,0f,0f,r,r)
            FourEdgePacking.LEFT->floatArrayOf(0f,0f,r,r,r,r,0f,0f)
            FourEdgePacking.TOP->floatArrayOf(0f,0f,0f,0f,r,r,r,r)
            else->floatArrayOf(r,r,r,r,0f,0f,0f,0f)
        };return surface
    }
    fun stackGlyph(view:TextView,label:String,closing:Boolean=false) {
        val main=IconGlyph.drawable(h,h.folderGlyph(label),TEXT,if(closing)16 else 18) ?: return
        val arrow=IconGlyph.drawable(h,h.edgeArrow(label,closing),GOLD,if(closing)10 else 12) ?: return
        val side=h.edgeFor(label);val mw=main.bounds.width();val mh=main.bounds.height();val aw=arrow.bounds.width();val ah=arrow.bounds.height();val gap=dp(2)
        val row=FourEdgePacking.vertical(side);val arrowFirst=side==FourEdgePacking.RIGHT || side==FourEdgePacking.BOTTOM
        val width=if(row) mw+aw+gap else maxOf(mw,aw);val height=if(row) maxOf(mh,ah) else mh+ah+gap
        val stack=object:Drawable() {
            override fun draw(c:Canvas) {
                val b=bounds;val mx=b.left+(if(row) if(arrowFirst) aw+gap else 0 else (b.width()-mw)/2)
                val my=b.top+(if(row) (b.height()-mh)/2 else if(arrowFirst) ah+gap else 0)
                main.setBounds(mx,my,mx+mw,my+mh);main.draw(c)
                val ax=b.left+(if(row) if(arrowFirst) 0 else mw+gap else (b.width()-aw)/2)
                val ay=b.top+(if(row) (b.height()-ah)/2 else if(arrowFirst) 0 else mh+gap)
                arrow.setBounds(ax,ay,ax+aw,ay+ah);arrow.draw(c)
            }
            override fun setAlpha(a:Int){main.alpha=a;arrow.alpha=a}
            override fun setColorFilter(f:ColorFilter?){main.colorFilter=f;arrow.colorFilter=f}
            override fun getOpacity()=PixelFormat.TRANSLUCENT
        }
        stack.setBounds(0,0,width,height);val mark=SpannableString("?");mark.setSpan(ImageSpan(stack,ImageSpan.ALIGN_CENTER),0,1,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        view.setCompoundDrawables(null,null,null,null);view.includeFontPadding=false;view.text=mark;view.gravity=Gravity.CENTER
    }
    fun decorate(t:TextView?,label:String,open:Boolean) {
        if(t==null) return
        if(t.isSelected!=open) { t.isSelected=open;t.background=if(open) h.folderCloseSurface() else tabSurface(label,false) }
        flapArrows.remove(t);t.text="";stackGlyph(t,label,open)
        t.contentDescription=(if(open) "Close " else "Open ")+h.quickToolLabel(label)+(if(h.physicalFolder(label)) " drawer" else " panel")
    }
    private fun coverSettled():Boolean {
        if(!h.data.covered || h.board==null || h.board?.visibility==View.VISIBLE || h.folderDragActive || h.coverDrawer==null) return false
        val moving=h.movingFolder(h.coverDrawer) ?: return false
        return kotlin.math.abs(moving.translationX)<1f && kotlin.math.abs(moving.translationY)<1f
    }
    /** Identical mating silhouette clips the moving fill AND its child art. */
    private fun joinedPath(label:String,joinWidth:Int,b:Rect,panel:Path,flap:Path){
        panel.reset();flap.reset()
        if(label=="Cover"&&coverSettled()){panel.addRect(RectF(b),Path.Direction.CW);return}
        val half=maxOf(.5f,dp(1)*.5f);val radius=h.dp(h.corner(16f)).toFloat();val tabRadius=h.dp(h.corner(10f)).toFloat()
        val e=h.edgeFor(label);val q=h.edgeSlots[label]
        val join=if(q==null)0f else minOf(joinWidth.toFloat(),minOf(b.width(),b.height())*.45f)
        val cross=if(q==null)0f else maxOf(0,minOf((if(FourEdgePacking.vertical(e))b.height() else b.width())-q.size,if(FourEdgePacking.vertical(e))q.y else q.x)).toFloat()
        val extent=q?.size?.toFloat()?:join
        val body=RectF(b.left+half,b.top+half,b.right-half,b.bottom-half);val tab=RectF()
        if(join>0){
            when(e){
                FourEdgePacking.RIGHT->{body.left+=join;tab.set(b.left+half,b.top+cross+half,body.left+radius+dp(2),b.top+cross+extent-half)}
                FourEdgePacking.LEFT->{body.right-=join;tab.set(body.right-radius-dp(2),b.top+cross+half,b.right-half,b.top+cross+extent-half)}
                FourEdgePacking.BOTTOM->{body.top+=join;tab.set(b.left+cross+half,b.top+half,b.left+cross+extent-half,body.top+radius+dp(2))}
                else->{body.bottom-=join;tab.set(b.left+cross+half,body.bottom-radius-dp(2),b.left+cross+extent-half,b.bottom-half)}
            };flap.addRoundRect(tab,tabRadius,tabRadius,Path.Direction.CW)
        }
        panel.addRoundRect(body,radius,radius,Path.Direction.CW);if(join>0)panel.op(flap,Path.Op.UNION)
    }
    fun joinedSurface(label:String,joinWidth:Int):Drawable {
        val opaquePanel=PANEL or 0xff000000.toInt();val stock=h.MaterialSurface(opaquePanel,opaquePanel,0f);stock.setColor(opaquePanel)
        return object:Drawable() {
            val outline=Paint(Paint.ANTI_ALIAS_FLAG);val panel=Path();val flap=Path()
            override fun draw(c:Canvas) {
                val b=bounds
                if(label=="Cover"&&coverSettled()){stock.bounds=b;stock.draw(c);return}
                joinedPath(label,joinWidth,b,panel,flap)
                c.save();c.clipPath(panel);stock.bounds=b;stock.draw(c);c.restore();outline.color=LINE;outline.style=Paint.Style.STROKE;outline.strokeWidth=maxOf(1,dp(1)).toFloat();c.drawPath(panel,outline)
            }
            override fun setAlpha(a:Int){stock.alpha=a;outline.alpha=a;invalidateSelf()}
            override fun setColorFilter(f:ColorFilter?){stock.colorFilter=f;invalidateSelf()}
            override fun getOpacity()=PixelFormat.TRANSLUCENT
        }
    }
    fun mount(label:String,drawer:LinearLayout,dragClose:Runnable?):FrameLayout {
        PanelScrollbars.applyTree(drawer)
        if(h.adaptiveGrim() && label!="Cover") {
            h.focusGrimInspector(true);h.cancelClosingFolder(label);val viewport=FrameLayout(h);viewport.tag=label;PullStackOrder.register(viewport);viewport.background=h.bg(SURFACE,0,14);viewport.clipChildren=true
            val body=FrameLayout(h);drawer.setPadding(dp(10),dp(8),dp(10),dp(10));body.addView(drawer,FrameLayout.LayoutParams(-1,-1));viewport.addView(body,FrameLayout.LayoutParams(-1,-1));requireNotNull(h.grimPhysicalPane()).addView(viewport,FrameLayout.LayoutParams(-1,-1))
            if(!h.data.reduceMotion) { viewport.alpha=1f;viewport.translationY=dp(8).toFloat();viewport.animate().translationY(0f).setDuration(140).start() };return viewport
        }
        if(h.adaptiveGrim() && label=="Cover") {
            h.cancelClosingFolder(label);val viewport=FrameLayout(h);viewport.tag=label;viewport.clipChildren=true;h.clipCanvasCorners(viewport)
            val body=FrameLayout(h);body.setBackgroundColor(PANEL or 0xff000000.toInt());body.addView(drawer,FrameLayout.LayoutParams(-1,-1));viewport.addView(body,FrameLayout.LayoutParams(-1,-1))
            val f=FrameLayout.LayoutParams(-1,-1,Gravity.TOP or Gravity.LEFT);f.setMargins(h.canvasLeft(),h.canvasTop(),h.canvasRight(),h.canvasBottom());requireNotNull(h.boardFrame).addView(viewport,f);viewport.elevation=dp(2).toFloat();return viewport
        }
        h.cancelClosingFolder(label)
        val viewport=object:FrameLayout(h) {
            val cap=Path()
            override fun dispatchDraw(c:Canvas) { val save=c.save();c.clipRect(0,0,width,height);h.clipToGrimCanvas(c,this,cap);super.dispatchDraw(c);c.restoreToCount(save) }
        }
        viewport.tag=label;PullStackOrder.register(viewport);viewport.clipChildren=true;viewport.clipToPadding=true
        val e=h.edgeFor(label);val w=h.pullRailWidth();val height=h.pullRailHeight();val reserve=if(h.edgeSlots.containsKey(label)) h.pullExtent() else 0
        val vertical=FourEdgePacking.vertical(e);val full=label=="Cover" || h.compactHorizontalNight(label);val gutter=h.closeClearance(label)
        val panelW=if(full || !vertical) w else minOf(dp(440)+gutter,w);val panelH=height
        if(full) h.clipCanvasCorners(viewport)
        val body=if(label!="Cover")FrameLayout(h) else object:FrameLayout(h){
            val silhouette=Path();val flap=Path();val inkBounds=Rect()
            override fun dispatchDraw(c:Canvas){
                inkBounds.set(0,0,width,height);joinedPath(label,reserve,inkBounds,silhouette,flap)
                val save=c.save();c.clipPath(silhouette);super.dispatchDraw(c);c.restoreToCount(save)
            }
        }
        body.background=joinedSurface(label,reserve)
        val bodyFrame=FrameLayout.LayoutParams(if(full && vertical) panelW+reserve else -1,if(full && !vertical) panelH+reserve else -1,Gravity.TOP or Gravity.LEFT)
        if(full && e==FourEdgePacking.RIGHT) bodyFrame.leftMargin=-reserve;if(full && e==FourEdgePacking.BOTTOM) bodyFrame.topMargin=-reserve
        viewport.addView(body,bodyFrame)
        drawer.setPadding(dp(10)+(if(e==FourEdgePacking.RIGHT) reserve else if(e==FourEdgePacking.LEFT) gutter else 0),dp(8)+(if(e==FourEdgePacking.BOTTOM) reserve else if(e==FourEdgePacking.TOP) gutter else 0),dp(10)+(if(e==FourEdgePacking.LEFT) reserve else if(e==FourEdgePacking.RIGHT) gutter else 0),dp(8)+(if(e==FourEdgePacking.TOP) reserve else if(e==FourEdgePacking.BOTTOM) gutter else 0))
        body.addView(drawer,FrameLayout.LayoutParams(-1,-1));requireNotNull(h.boardFrame).addView(viewport,h.canvasPanelFrame(e,panelW,panelH));viewport.elevation=dp(2).toFloat()
        viewport.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_->if(viewport.width>0) h.updatePullOcclusion() };return viewport
    }
    fun refreshDockSelection() {
        if(!h.adaptiveGrim()) return
        val sheet=h.hasActiveSheet()
        for((key,button) in h.grimDockTools) {
            val selected=(h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary()!=false && when(key) {
                "Night"->h.nightDrawer!=null && currentPhysicalFolder()=="Night" && (!sheet || physicalAboveSheet())
                "Notes"->h.notesDrawer!=null && currentPhysicalFolder()=="Notes" && (!sheet || physicalAboveSheet())
                "Show"->sheet && !physicalAboveSheet() && (h.dockTool=="Info" || h.activePage?.caption=="Info")
                "More"->sheet && !physicalAboveSheet() && h.dockTool=="More"
                "Script"->sheet && !physicalAboveSheet() && h.dockTool=="Script"
                else->false
            }
            if(selected==button.isSelected) continue
            button.isSelected=selected;val ink=if(selected) ON_ACCENT else TEXT;button.setTextColor(ink);button.background=h.bg(if(selected) GOLD else RAISED,0,11)
            button.setCompoundDrawablesWithIntrinsicBounds(null,IconGlyph.drawable(h,h.quickToolIcon(key),ink,24),null,null)
        }
    }
    fun refreshFolders() {
        h.refreshGrimInspector();refreshDockSelection()
        val parked=(h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary()==false
        h.syncFolder(h.nightTab,h.nightClose,"Night",if(parked)null else h.nightDrawer,false);h.syncFolder(h.notesTab,h.notesClose,"Notes",if(parked)null else h.notesDrawer,false);h.syncFolder(h.coverTab,h.coverClose,"Cover",h.coverDrawer,true)
        val open=activeSurfaces()
        for((id,t) in h.extraPullTabs) { if(h.addStrip!=null && h.addStripPull && id=="Add") continue;decorate(t,id,open.containsKey(id)) }
        updateStackElevation()
        h.folderRail?.let { rail->rail.bringToFront();if(rail.width>0) updateOcclusion();rail.post { if(h.folderRail===rail) updateOcclusion() } }
        h.dockTabs?.bringToFront();PersistentTabBar.syncDock(h.dockTabs);h.updateBackRegistration()
    }
    fun updateOcclusion() {
        val railView=h.folderRail ?: return
        val opened=activeSurfaces(occlusionOpened)
        val rail=railLocation;railView.getLocationOnScreen(rail)
        val canvas=canvasRect;canvas.set(rail[0],rail[1],rail[0]+h.pullRailWidth(),rail[1]+h.pullRailHeight())
        for((id,q) in h.edgeSlots){
            val tab=h.tabFor(id) ?: continue;val pop=h.closeFor(id)
            if(h.addStrip!=null && h.addStripPull && id=="Add")continue
            val panel=opened[id] ?: h.closingFolders[id]
            val closing=opened[id]==null && panel!=null
            val face=if(panel is LinearLayout) panel else h.movingFolder(panel)
            var show=true
            if(face!=null && face.width>0 && face.height>0 && !h.adaptiveGrim()) {
                val loc=panelLocation;face.getLocationOnScreen(loc)
                val panelRect=panelBounds;panelRect.set(loc[0],loc[1],loc[0]+face.width,loc[1]+face.height)
                val offset=kotlin.math.abs(if(h.edgeVertical(id)) face.translationX else face.translationY)
                val ready=!closing && !h.folderDragActive && offset<=maxOf(dp(12).toFloat(),h.folderTravel(id,panel)*.11f)
                if(ready && pop!=null){
                    // Keep independent close buttons anchored to their own rail slots,
                    // so none is obscured by a later drawer.
                    popClose(pop,id,true)
                    var x=q.x;var y=q.y
                    when(q.side){FourEdgePacking.RIGHT->x=panelRect.left-rail[0];FourEdgePacking.LEFT->x=panelRect.right-rail[0]-q.size;FourEdgePacking.BOTTOM->y=panelRect.top-rail[1];else->y=panelRect.bottom-rail[1]-q.size}
                    val flap=flapBounds;flap.set(rail[0]+x,rail[1]+y,rail[0]+x+q.size,rail[1]+y+q.size)
                    val anchor=anchorBounds;anchor.set(q.x,q.y,q.x+q.size,q.y+q.size)
                    val candidate=candidateBounds;candidate.set(x,y,x+q.size,y+q.size)
                    show=Rect.intersects(canvas,flap)&&!Rect.intersects(anchor,candidate)
                    // Keep the identifying icon on the physical flap as well as the stationary close pop.
                    tab.x=x.toFloat();tab.y=y.toFloat()
                    if(show && flapArrows[tab]!=q.side){flapArrows[tab]=q.side;tab.background=h.folderCloseSurface();stackGlyph(tab,id,true)}
                }else{
                    popClose(pop,id,false)
                    if(flapArrows.remove(tab)!=null)stackGlyph(tab,id,opened.containsKey(id))
                    var x=q.x;var y=q.y
                    when(q.side){FourEdgePacking.RIGHT->x=panelRect.left-rail[0];FourEdgePacking.LEFT->x=panelRect.right-rail[0]-q.size;FourEdgePacking.BOTTOM->y=panelRect.top-rail[1];else->y=panelRect.bottom-rail[1]-q.size}
                    tab.x=x.toFloat();tab.y=y.toFloat();tab.background=null;tab.alpha=1f;tab.elevation=dp(1).toFloat()
                    val flap=flapBounds;flap.set(rail[0]+x,rail[1]+y,rail[0]+x+q.size,rail[1]+y+q.size)
                    show=h.folderDragActive || Rect.intersects(canvas,flap)
                }
            }else{
                if(flapArrows.remove(tab)!=null)stackGlyph(tab,id,opened.containsKey(id))
                if(h.movingPullHint==null){tab.x=q.x.toFloat();tab.y=q.y.toFloat();if(tab.background==null)tab.background=tabSurface(id,false)}
                val ready=panel!=null&&!closing&&pop!=null
                popClose(pop,id,ready);show=!ready
            }
            if(show&&panel==null&&tab.background==null)tab.background=tabSurface(id,false)
            tab.visibility=if(show) View.VISIBLE else View.INVISIBLE
            tab.importantForAccessibility=if(show) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }
    fun cancelClosing(label:String) {
        val closing=h.closingFolders.remove(label) ?: return
        h.movingFolder(closing)?.animate()?.cancel();(closing.parent as? ViewGroup)?.removeView(closing)
        h.tabFor(label)?.let { it.animate().cancel();it.alpha=1f;it.scaleX=1f;it.scaleY=1f }
    }
    fun close(view:View?,animate:Boolean) {
        if(view==null || h.boardFrame==null) return
        val parent=(view.parent as? FrameLayout) ?: h.boardFrame ?: return;val label=view.tag.toString()
        if(label=="Notes") {
            val input=view.findViewWithTag<View>("storyteller-note-editor")
            if(input is EditText && input.hasFocus()) {
                val keyboard=h.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                keyboard?.hideSoftInputFromWindow(input.windowToken,0);input.clearFocus()
            }
        }
        if(h.isGrimInspectorParent(parent)) {
            view.animate().cancel();parent.removeView(view);h.closingFolders.remove(label);h.refreshGrimInspector()
            if(animate && h.grimLayoutPlan?.sliding==true && !h.hasActiveSheet() && h.nightDrawer==null && h.notesDrawer==null) h.focusGrimInspector(false)
            return
        }
        val moving=h.movingFolder(view) ?: view
        if(animate && !h.data.reduceMotion) {
            h.closingFolders[label]=view;moving.animate().cancel()
            val travel=h.edgeSign(label)*h.folderTravel(label,view)
            moving.animate().translationX(if(h.edgeVertical(label)) travel else 0f).translationY(if(h.edgeVertical(label)) 0f else travel).setStartDelay(0).setDuration(220)
                .setUpdateListener { updateOcclusion() }.withEndAction { parent.removeView(view);if(h.closingFolders[label]===view) h.closingFolders.remove(label);if(h.boardFrame===parent) refreshFolders() }.start()
        } else { parent.removeView(view);if(h.closingFolders[label]===view) h.closingFolders.remove(label) }
    }
    fun toggleCover(animate:Boolean) {
        val old=h.coverDrawer
        if(old!=null) {
            h.coverDrawer=null;h.data.covered=false;h.data.save();h.hideGrimPrivacyOverlay();h.setCoverContentVisible(true)
            close(old,animate);refreshFolders();return
        };showCover(animate)
    }
    fun showCover(animate:Boolean) {
        val board=h.board ?: return
        board.dismissRadialMenu()
        if(h.boardFrame==null || h.coverDrawer!=null) return
        h.data.covered=true;h.data.save()
        // Keep the board physically visible under the sliding cover. Its accessibility is sealed immediately.
        board.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val face=GrimCoverArtwork.Face(h);face.gravity=Gravity.CENTER;face.contentDescription="Grimoire cover"
        val logo=NocturneWordmark(h);logo.tag="cover-wordmark";val caption=h.text("Grimoire Covered",15f,MUTED,false);caption.gravity=Gravity.CENTER
        val center=object:FrameLayout(h) {
            override fun onMeasure(ws:Int,hs:Int) {
                val w=MeasureSpec.getSize(ws);val height=MeasureSpec.getSize(hs);val ch=minOf(dp(30),maxOf(dp(18),height/5))
                val mh=maxOf(1,minOf(dp(if(h.landscape()) 86 else 116),height-2*(ch+dp(4))))
                setMeasuredDimension(w,height);logo.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(mh,MeasureSpec.EXACTLY));caption.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(ch,MeasureSpec.EXACTLY))
            }
            override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
                val w=r-l;val height=b-t;val lt=maxOf(0,(height-logo.measuredHeight-caption.measuredHeight-dp(4))/2)
                logo.layout(0,lt,w,lt+logo.measuredHeight);val ct=logo.bottom+dp(4);caption.layout(0,ct,w,ct+caption.measuredHeight)
            }
        }
        center.addView(logo);center.addView(caption);face.addView(center,LinearLayout.LayoutParams(-1,-1))
        val boundary=mount("Cover",face,Runnable { toggleCover(true) });val ce=h.edgeFor("Cover");val reserve=if(h.edgeSlots.containsKey("Cover")) h.pullExtent() else 0
        val horizontalCrop=if(!h.adaptiveGrim()&&h.edgeVertical("Cover"))reserve else 0
        val verticalCrop=if(!h.adaptiveGrim()&&!h.edgeVertical("Cover"))reserve else 0
        val px=dp(if(h.adaptiveGrim())16 else 10);val py=dp(if(h.adaptiveGrim())12 else 8)
        face.setPadding(px+(if(ce==FourEdgePacking.RIGHT) horizontalCrop else 0),py+(if(ce==FourEdgePacking.BOTTOM) verticalCrop else 0),px+(if(ce==FourEdgePacking.LEFT) horizontalCrop else 0),py+(if(ce==FourEdgePacking.TOP) verticalCrop else 0))
        boundary.isClickable=true;h.coverDrawer=boundary;val shutter=h.movingFolder(boundary) ?: boundary
        // Keep the setup action below the travelling opaque face, just like tokens.
        // Do not hide either before the face covers the board.
        h.setCoverContentVisible(h.folderDragActive || (animate && !h.data.reduceMotion))
        if(h.folderDragActive) {
            h.setMovingOffset("Cover",shutter,h.folderTravel("Cover",boundary))
        } else if(animate && !h.data.reduceMotion) {
            h.setMovingOffset("Cover",shutter,h.folderTravel("Cover",boundary))
            shutter.post {
                if(h.coverDrawer!==boundary) return@post
                h.setMovingOffset("Cover",shutter,h.folderTravel("Cover",boundary))
                shutter.animate().translationX(0f).translationY(0f).setDuration(220).setUpdateListener { updateOcclusion() }.withEndAction {
                    if(h.coverDrawer===boundary && !h.folderDragActive) { h.setCoverContentVisible(false);h.tabFor("Cover")?.let { it.visibility=View.INVISIBLE;it.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS };updateOcclusion() }
                }.start()
            }
        } else { h.setCoverContentVisible(false);h.tabFor("Cover")?.visibility=View.INVISIBLE }
        refreshFolders();updateOcclusion()
    }

}
