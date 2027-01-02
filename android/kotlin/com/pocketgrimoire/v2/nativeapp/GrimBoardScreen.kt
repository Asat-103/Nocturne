package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.view.*
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Assembles the board chrome and navigation without owning game state. */
internal class GrimBoardScreen(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())
    private fun outerHomeCount()=maxOf(2,1+GrimoireData.normalizeHomeTabs(h.data.homeTabOrder).count { val id=it.toInt();id!=2 && h.data.homeTabVisible(id) })
    fun dockButton(label:String,ink:Int,action:Runnable):TextView {
        val view=object:TextView(h) {
            override fun onMeasure(ws:Int,hs:Int) {
                val w=MeasureSpec.getSize(ws);val height=MeasureSpec.getSize(hs)
                val nominal=12*resources.displayMetrics.density*h.uiScale()
                val measure=Paint(paint);measure.textSize=nominal;val room=maxOf(1,w-2*dp(4))
                val size=if(MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED) nominal else minOf(nominal,nominal*room/maxOf(1f,measure.measureText(text.toString())))
                if(kotlin.math.abs(textSize-size)>.1f) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size)
                val top=compoundDrawables[1];val glyph=if(top==null) 0 else top.bounds.height()+compoundDrawablePadding
                val fm=paint.fontMetricsInt;val group=glyph+fm.descent-fm.ascent
                val extra=if(MeasureSpec.getMode(hs)==MeasureSpec.EXACTLY) maxOf(dp(3),(height-group)/2) else dp(5)
                setPadding(dp(3),extra,dp(3),extra);super.onMeasure(ws,hs)
            }
        }
        view.text=label;view.setTextColor(ink);view.typeface=AppTypography.body(h,h.data.bodyFont);view.includeFontPadding=false
        view.setSingleLine(true);view.setHorizontallyScrolling(false);view.ellipsize=null;view.gravity=Gravity.CENTER;view.isFocusable=true;view.isClickable=true;view.contentDescription=label
        view.setOnClickListener { h.haptic();action.run() };h.pressFeedback(view);return view
    }
    fun show() {
        val preserveCover=h.screen=="board" && h.data.covered
        h.playerManagerSeat=-1;h.closeSheet();h.data.covered=false;h.data.save();h.resetRoot("board")
        val chrome=h.vertical();h.chrome=chrome
        val initialWindow=AdaptiveWindow.of(h);val plan=AdaptiveGrimLayout.plan(initialWindow);h.grimLayoutPlan=plan
        val chromeRegion=FrameLayout.LayoutParams(-1,-1);chromeRegion.leftMargin=plan.railWidth;chromeRegion.bottomMargin=plan.bottomReserve;h.root!!.addView(chrome,chromeRegion)
        // Share the catalogue header baseline and right inset, including scaled
        // accessibility controls. The stationary Settings action reserves exactly
        // the same space as its neighbouring board tools.
        val control=h.catalogueControlHeightPx()
        val headerTop=AdaptiveHeaderChrome.actionTop(h,initialWindow)
        val top=h.row();top.tag="grim-header";top.gravity=Gravity.CENTER_VERTICAL;top.setPadding(dp(14),headerTop,dp(14),dp(4))
        val name=h.vertical();name.tag="grim-script-header-holder";val mark=ScriptIdentity.header(h,h.data.scriptName);mark.contentDescription=h.data.scriptName+", script options";name.addView(mark,LinearLayout.LayoutParams(-1,control))
        val headerWindow=AdaptiveWindow.of(h);val hinge=if(headerWindow.horizontalHinge()) null else headerWindow.separatingHinge()
        val n=LinearLayout.LayoutParams(if(hinge==null) 0 else maxOf(dp(160),hinge.left-plan.railWidth-dp(20)),-2,if(hinge==null) 1f else 0f);n.leftMargin=dp(2);top.addView(name,n)
        h.grimFocusToggle=null
        if(plan.sliding) {
            h.grimFocusToggle=h.vectorButton("columns-2","Focus Storyteller panels") { (h.grimWorkspace as? GrimFocusWorkspace)?.let { h.focusGrimInspector(!it.isInspectorPrimary()) } }
            val focusSize=LinearLayout.LayoutParams(control,control);focusSize.leftMargin=dp(6);top.addView(h.grimFocusToggle,focusSize)
        }
        if(hinge!=null) { top.addView(View(h),LinearLayout.LayoutParams(hinge.width()+dp(8),1));top.addView(View(h),LinearLayout.LayoutParams(0,1,1f)) }
        name.setOnClickListener {
            if(h.data.drawActive && h.data.manualDraw) h.manualSheet()
            else if(h.data.players.isEmpty()) h.showSetup(0)
            else h.openBottom("Script",440) { q ->
                h.add(q,h.pill("Token scale & arrangement",true,h::arrangeMenu),-1,48,8)
                h.add(q,h.pill("Script reference",false,h::reference),-1,48,8)
                if(h.officialWiki()) h.add(q,h.pill("Open in Wiki",false,h::openCurrentWiki),-1,48,8)
                h.add(q,h.pill("Share public script",false) { ScriptTools.share(h,h.data,h.data.publicScript) },-1,48,8)
                h.add(q,h.pill(if(h.data.players.isEmpty()) "Start new game" else "Start New",false,h::startSetup),-1,48,0)
            }
        }
        val settingsSize=LinearLayout.LayoutParams(control,control);settingsSize.leftMargin=dp(6)
        if(h.townUi?.linked()==true) { val townSize=LinearLayout.LayoutParams(control,control);townSize.leftMargin=dp(6);top.addView(h.vectorButton("users","Return to Town") { h.townUi?.openLinkedTown() },townSize) }
        val graySize=LinearLayout.LayoutParams(control,control);graySize.leftMargin=dp(6);top.addView(h.grayscaleButton { h.board?.reload() }.apply{tag="grim-grayscale-action"},graySize)
        top.addView(h.sharedSettingsButton(),settingsSize)
        chrome.addView(top,LinearLayout.LayoutParams(-1,headerTop+control+dp(4)))
        val frame=object:FrameLayout(h) {
            val sealedRim=Paint(Paint.ANTI_ALIAS_FLAG);val interior=Path();val pullClip=Path()
            override fun drawChild(c:Canvas,child:View,drawingTime:Long):Boolean {
                if(child.tag=="Cover"){
                    // Clip the complete moving surface, including its leaf artwork,
                    // to the same inset corner geometry as the gold board rim.
                    val save=c.save();pullClip.reset();val radius=h.canvasCorner()
                    pullClip.addRoundRect(h.canvasLeft().toFloat(),h.canvasTop().toFloat(),(width-h.canvasRight()).toFloat(),(height-h.canvasBottom()).toFloat(),radius,radius,Path.Direction.CW)
                    c.clipPath(pullClip);val result=super.drawChild(c,child,drawingTime);c.restoreToCount(save)
                    val board=h.board
                    if(h.data.covered&&board!=null&&board.parent===this&&board.visibility!=View.VISIBLE){
                        val density=resources.displayMetrics.density
                        val rim=GrimoireBoard.outlineRect(board.left.toFloat(),board.top.toFloat(),board.right.toFloat(),board.bottom.toFloat(),density)
                        GrimoireBoard.drawOutline(c,sealedRim,rim,GrimoireBoard.outlineRadius(h.data,density),density,GOLD)
                    }
                    return result
                }
                if(child.tag!="grim-pull-surface") return super.drawChild(c,child,drawingTime)
                val save=c.save();pullClip.reset();val radius=h.canvasCorner()
                pullClip.addRoundRect(h.canvasLeft().toFloat(),h.canvasTop().toFloat(),(width-h.canvasRight()).toFloat(),(height-h.canvasBottom()).toFloat(),radius,radius,Path.Direction.CW)
                c.clipPath(pullClip);val result=super.drawChild(c,child,drawingTime);c.restoreToCount(save);return result
            }
            override fun dispatchDraw(c:Canvas) {
                val board=h.board;val sealed=h.data!=null && h.data.covered && board!=null && board.parent===this && board.visibility!=View.VISIBLE
                val density=resources.displayMetrics.density;val radius=GrimoireBoard.outlineRadius(h.data,density)
                val gold=if(sealed && board!=null) GrimoireBoard.outlineRect(board.left.toFloat(),board.top.toFloat(),board.right.toFloat(),board.bottom.toFloat(),density) else null
                if(gold!=null && gold.width()>0 && gold.height()>0) {
                    val save=c.save();GrimoireBoard.outlinePath(interior,gold,radius);c.clipPath(interior);sealedRim.color=PANEL;sealedRim.style=Paint.Style.FILL;c.drawRect(gold,sealedRim);c.restoreToCount(save)
                }
                super.dispatchDraw(c)

            }
        }
        h.boardFrame=frame;h.mountGrimWorkspace();h.updateGrimFocusControl()
        frame.addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob ->
            val surface=h.dockSurface;val page=h.activePage
            if(surface!=null && b-t!=ob-ot && page!=null) {
                h.setSheetHeight(surface,null,minOf(if(page.fitHeight>0) page.fitHeight else dp(page.height),h.maxSheetHeight(true)),true)
            }
            if(r-l!=or-ol) {
                h.townControls?.let { if(it.parent===chrome && h.adaptiveGrim()) { val size=it.layoutParams;size.width=r-l;it.layoutParams=size } }
                h.folderRail?.post { h.refreshFolders() }
            }
        }
        val wide=h.grimBoardSideDock() || h.grimExternalDock() && plan.railWidth>0
        h.board=GrimoireBoard(h,h.data,h);val bp=FrameLayout.LayoutParams(-1,-1);bp.setMargins(dp(5),dp(5),h.boardRightMargin(),h.folderPanelBottomMargin());frame.addView(h.board,bp)
        mountDock(wide)
        mountRail()
        val boardStatus=h.text("",13,MUTED,false);h.boardStatus=boardStatus;boardStatus.gravity=Gravity.CENTER
        val status=FrameLayout.LayoutParams(-1,dp(31),Gravity.BOTTOM);status.leftMargin=dp(8);status.rightMargin=if(wide) h.boardRightMargin() else dp(8);status.bottomMargin=if(h.grimExternalDock() || wide) dp(1) else dp(82);frame.addView(boardStatus,status)
        h.mountTownControls();h.statusChanged()
        if(h.data.players.isEmpty()&&h.data.unseatedTokens.isEmpty()) h.mountEmptyBoardAction()
        if(preserveCover) h.showCoverDrawer(false)
        h.mountStationarySettingsAction();h.refreshGrimDockSelection();h.updateBackRegistration();h.refreshGameNotification(true)
    }
    private fun mountDock(wide:Boolean) {
        val plan=h.grimLayoutPlan?:return
        val dock=if(wide) h.vertical() else h.row();h.dockTabs=dock;dock.elevation=dp(9).toFloat()
        val outerCount=outerHomeCount();val density=h.resources.displayMetrics.density
        val physicalWidth=if(h.grimExternalDock()) Math.round(plan.dockWidth/density) else h.resources.configuration.screenWidthDp
        val dense=outerCount>=6 && physicalWidth<430;val compact=physicalWidth/maxOf(1f,h.uiScale())<365 && outerCount>=5
        val side=when { h.grimExternalDock() && plan.railWidth>0->Math.round(4*density);wide->dp(10);h.grimExternalDock() && plan.foldRightNav->Math.round(8*density);dense->Math.round(4*density);else->dp(14) }
        val inner=when { h.grimExternalDock() && wide->Math.round(3*density);wide->dp(4);h.grimExternalDock() && plan.foldRightNav->Math.round(4*density);dense->Math.round(2*density);else->dp(5) }
        val gap=when { wide->Math.round(4*density);h.grimExternalDock() && plan.foldRightNav->Math.round(density);dense->maxOf(0,Math.round(density));else->dp(if(compact) 1 else 2) }
        dock.setPadding(inner,if(h.grimExternalDock() && wide) inner else dp(4),inner,if(h.grimExternalDock() && wide) inner else dp(4));dock.background=h.bg(PANEL,LINE,15)
        val relocated=if(h.adaptiveGrim()) AdaptiveGrimNavigation.relocated(h.uiPersonalization.pullOrder(),h.visiblePullOrder(),h.data.quickTools) else emptyList()
        val quick=AdaptiveGrimNavigation.dock(h.data.quickTools,relocated,h.adaptiveGrim() && wide)
        val dockWidth=if(h.grimExternalDock()) plan.dockWidth else AdaptiveWindow.of(h).widthPx
        val navCount=if(h.grimExternalDock() && plan.foldRightNav) AdaptiveGrimLayout.rightNavCount(AdaptiveWindow.of(h),outerCount) else outerCount
        val homeCell=maxOf(Math.round(48*density),(dockWidth-2*side-2*inner-2*gap*navCount)/navCount)
        val overflow=!wide && dockWidth-2*side-2*inner-homeCell-2*gap<(quick.size-1)*(Math.round(48*density)+2*gap)
        var actions=dock
        if(wide && h.grimExternalDock()) {
            actions=h.vertical();actions.gravity=Gravity.BOTTOM;val railTools=h.scroll(actions);railTools.isFillViewport=true;dock.addView(railTools,LinearLayout.LayoutParams(-1,0,1f))
        }
        if(overflow) {
            val scroll=HorizontalScrollView(h);scroll.isHorizontalScrollBarEnabled=false;scroll.isFillViewport=false;actions=h.row();scroll.addView(actions,FrameLayout.LayoutParams(-2,-1));dock.addView(scroll,LinearLayout.LayoutParams(0,-1,1f))
        }
        for(label in quick) {
            val action:Runnable=when(label) {
                "Info","Show"->Runnable { h.openDock("Info",h::openInfo) }
                "Add"->Runnable(h::addMenu)
                "Notes","Night","Cover"->Runnable { h.launchGrimoireTool(label) }
                "Script"->Runnable { h.openDock("Script",h::reference) }
                "Undo"->Runnable { if(h.data.undoBoard()) h.showBoard() else h.toast("Nothing to undo") }
                "More"->Runnable { h.openDock("More",h::moreMenu) }
                "Home"->Runnable { h.closeSheet();h.currentHomeTab=0;h.showHome() }
                else->continue
            }
            val info=label=="Show" || label=="Info";val home=label=="Home";val highlighted=info && !h.adaptiveGrim()
            val button=dockButton(if(info) "Info" else label,if(highlighted) ON_ACCENT else TEXT,action)
            if(h.adaptiveGrim()) { h.grimDockTools[AdaptiveGrimNavigation.canonical(label)]=button;if(label in relocated) button.tag="grim-panel-"+label }
            val iconName=h.quickToolIcon(if(info) "Show" else label);button.text=h.quickToolLabel(label);button.setSingleLine(label!="Night")
            if(label=="Night") { button.maxLines=2;button.includeFontPadding=false };button.contentDescription=h.quickToolLabel(label)
            if(label=="Add") { button.tag="dock-add";h.bindAddHold(button) };if(home) button.tag="dock-home"
            if(label=="Undo") { button.tag="dock-undo";button.isEnabled=h.data.canUndoBoard();button.alpha=if(button.isEnabled) 1f else .45f }
            button.setCompoundDrawablesWithIntrinsicBounds(null,IconGlyph.drawable(h,iconName,if(highlighted) ON_ACCENT else TEXT,24),null,null);button.compoundDrawablePadding=dp(2);button.textSize=if(label=="Night") 10f else 12f
            button.minHeight=h.touchSize();button.background=h.bg(if(highlighted) GOLD else RAISED,0,11);button.setHorizontallyScrolling(false);button.gravity=Gravity.CENTER;button.scrollTo(0,0)
            if(wide) {
                button.minHeight=dp(42);val railHeight=if(h.grimExternalDock()) AdaptiveGrimLayout.railCellHeight(AdaptiveWindow.of(h),h.visibleHomeRoutes().size) else 0
                val wp=LinearLayout.LayoutParams(-1,if(h.grimExternalDock()) railHeight else 0,if(h.grimExternalDock()) 0f else 1f);wp.topMargin=if(h.grimExternalDock()) gap else 0;wp.bottomMargin=if(h.grimExternalDock()) 0 else gap
                (if(h.grimExternalDock() && !home) actions else dock).addView(button,wp)
            } else {
                val target=if(home) dock else actions;val width=if(home) homeCell else if(overflow) Math.round(48*density) else 0
                val wp=LinearLayout.LayoutParams(width,-1,if(width==0) 1f else 0f);wp.leftMargin=gap;wp.rightMargin=gap;target.addView(button,wp)
            }
        }
        if(h.grimExternalDock()) {
            val dd=if(wide) {
                val window=AdaptiveWindow.of(h);val railHeight=AdaptiveGrimLayout.railCellHeight(window,h.visibleHomeRoutes().size);val anchor=HomeNavigationUi.railLastCenterPx(window,h.visibleHomeRoutes().size)
                val lower=maxOf(inner,window.heightPx-anchor-railHeight/2-side);dock.setPadding(inner,inner,inner,lower)
                FrameLayout.LayoutParams(plan.railWidth-2*side,-1,Gravity.LEFT or Gravity.TOP).also { it.setMargins(side,side,0,side) }
            } else FrameLayout.LayoutParams(maxOf(dp(180),dockWidth-2*side),dp(70),Gravity.BOTTOM or Gravity.RIGHT).also { it.setMargins(0,0,side,plan.dockBottomOffset+dp(9)) }
            h.root?.addView(dock,dd)
        } else {
            val dd=FrameLayout.LayoutParams(if(wide) dp(82) else -1,if(wide) -1 else dp(70),if(wide) Gravity.RIGHT else Gravity.BOTTOM)
            dd.setMargins(side,dp(6),side,if(wide) dp(6) else dp(9));h.boardFrame?.addView(dock,dd)
        }
        h.mountGrimNavigation(dock)
    }
    private fun mountRail() {
        val frame=h.boardFrame?:return
        val rail=object:FrameLayout(h) {
            val clip=Path()
            override fun dispatchDraw(c:Canvas) {
                clip.reset();clip.addRoundRect(RectF(0f,0f,width.toFloat(),height.toFloat()),h.canvasCorner(),h.canvasCorner(),Path.Direction.CW)
                val saved=c.save();c.clipPath(clip);super.dispatchDraw(c);c.restoreToCount(saved)
            }
        }
        h.folderRail=rail;rail.clipChildren=true;rail.clipToPadding=true;frame.clipChildren=false;frame.clipToPadding=false
        val railP=FrameLayout.LayoutParams(-1,-1,Gravity.TOP or Gravity.LEFT);railP.setMargins(h.canvasLeft(),h.canvasTop(),h.canvasRight(),h.canvasBottom());h.clipCanvasCorners(rail);frame.addView(rail,railP)
        h.extraPullTabs.clear();h.extraPullCloses.clear();h.edgeSlots.clear();h.coverTab=null;h.nightTab=null;h.notesTab=null;h.coverClose=null;h.nightClose=null;h.notesClose=null
        for(id in h.visiblePullOrder()) {
            val tab=h.folderTab(id) { h.launchPullFolder(id) };if(h.grimLayoutPlan?.sliding==true && (id=="Night" || id=="Notes")) tab.tag="grim-panel-"+id
            when(id) { "Cover"->h.coverTab=tab;"Night"->h.nightTab=tab;"Notes"->h.notesTab=tab;else->h.extraPullTabs[id]=tab }
            val close=h.vectorButton(h.edgeArrow(id,true),"Close "+h.quickToolLabel(id)) { h.closePullFolder(id) }
            close.setPadding(0,0,0,0);close.background=h.folderCloseSurface();close.visibility=View.INVISIBLE;close.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            when(id) { "Cover"->h.coverClose=close;"Night"->h.nightClose=close;"Notes"->h.notesClose=close;else->h.extraPullCloses[id]=close }
            h.addFolderSlot(tab,close,h.folderSlotIndex(id))
        }
        rail.viewTreeObserver.addOnPreDrawListener { if(h.currentFolder()!=null || !h.closingFolders.isEmpty() || h.dockSurface!=null) h.updatePullOcclusion();true }
        rail.addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob -> if(b-t!=ob-ot || r-l!=or-ol) { h.refreshPullSlots(false);h.resizePullSlotBounds();h.resizeNotesDrawer();h.updatePullOcclusion() } }
        h.pullHintActive=false;h.refreshPullSlots(false);h.pullPeek()
    }
}
