package com.pocketgrimoire.v2.nativeapp

import android.os.Bundle
import android.graphics.RectF
import android.view.*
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

/** Expanded board workspace and its independent Storyteller inspector. */
internal class GrimWorkspaceController(private val h:MainActivity) {
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.title(value:String,size:Int)=title(value,size.toFloat())
    private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())

    private fun dp(n:Int)=h.dp(n.toFloat())
    fun adaptiveGrim()=h.screen=="board" && h.grimWorkspace!=null && h.grimWorkspaceStage!=null && h.grimWorkspace?.parent===h.grimWorkspaceStage && h.grimWorkspaceStage?.parent===h.chrome && h.grimInspectorBody!=null
    fun adaptiveSeatObstacles(width:Int,height:Int):List<RectF> {
        val inset=h.canvasStrokeInset();val w=maxOf(1,width-2*inset);val heightPx=maxOf(1,height-2*inset)
        val slots=FourEdgePacking.layout(h.visiblePullOrder(),h.uiPersonalization.pullPositions(),w,heightPx,h.pullExtent(),dp(4),null,null)
        return slots.values.map { q -> RectF((inset+q.x-dp(3)).toFloat(),(inset+q.y-dp(3)).toFloat(),(inset+q.x+q.size+dp(3)).toFloat(),(inset+q.y+q.size+dp(3)).toFloat()) }
    }
    fun mount() {
        h.grimWorkspace=null;h.grimInspector=null;h.grimInspectorBody=null;h.grimInspectorAux=null;h.grimWorkspaceStage=null;h.grimPrivacyOverlay=null
        h.grimInspectorEmpty=null;h.grimAuxEmpty=null;h.grimStackedPortrait=false;h.grimRoster=null;h.grimRosterTitle=null;h.grimRosterToggle=null;h.grimRosterVisible=false;h.grimRosterSignature=""
        h.grimInspectorTools.clear();h.grimDockTools.clear();h.grimBoardPlannedWidth=0;h.grimPanePlannedWidth=0
        val window=AdaptiveWindow.of(h)
        val chrome=h.chrome ?: return;val boardFrame=h.boardFrame ?: return
        if(!window.workspace()) { chrome.addView(boardFrame,LinearLayout.LayoutParams(-1,0,1f));return }
        val plan=h.grimLayoutPlan ?: return;h.grimStackedPortrait=plan.stacked;h.grimBoardPlannedWidth=plan.boardWidth;h.grimPanePlannedWidth=plan.inspectorWidth
        val workspace=if(h.grimStackedPortrait) h.vertical() else if(plan.sliding) GrimFocusWorkspace(h) else h.row()
        h.grimWorkspace=workspace;workspace.tag="grim-expanded-workspace";workspace.clipChildren=true
        if(plan.horizontalFold) {
            val header=maxOf(dp(60),h.touchSize()+dp(12));val topHeight=maxOf(dp(140),window.topPanePx()-header-plan.topDockReserve)
            workspace.addView(boardFrame,LinearLayout.LayoutParams(-1,topHeight))
            if(plan.topDockReserve>0) workspace.addView(View(h),LinearLayout.LayoutParams(-1,plan.topDockReserve))
            val hingeSpacer=View(h);hingeSpacer.tag="grim-horizontal-hinge-gap";workspace.addView(hingeSpacer,LinearLayout.LayoutParams(-1,window.hingeGapPx()))
        } else if(h.grimStackedPortrait) workspace.addView(boardFrame,LinearLayout.LayoutParams(-1,0,plan.boardWeight))
        else workspace.addView(boardFrame,LinearLayout.LayoutParams(h.grimBoardPlannedWidth,-1))
        val inspector=h.vertical();h.grimInspector=inspector;inspector.tag="grim-inspector";inspector.background=h.bg(PANEL,LINE,18);inspector.setPadding(dp(4),dp(4),dp(4),dp(4));inspector.clipToOutline=true
        val pane=if(h.grimStackedPortrait) LinearLayout.LayoutParams(-1,0,1f) else LinearLayout.LayoutParams(0,-1,1f)
        pane.leftMargin=if(h.grimStackedPortrait) dp(5) else plan.gap;pane.rightMargin=dp(5);pane.topMargin=if(h.grimStackedPortrait) 0 else dp(5);pane.bottomMargin=dp(5)
        if(h.grimStackedPortrait && !plan.horizontalFold) workspace.addView(GrimPaneDivider(h,boardFrame,inspector,plan.boardWeight),LinearLayout.LayoutParams(-1,dp(21)))
        workspace.addView(inspector,pane)
        if(workspace is GrimFocusWorkspace) workspace.bind(boardFrame,inspector,h.grimInspectorFocused) { h.grimInspectorFocused=workspace.isInspectorPrimary();refreshInspector();updateFocusControl() }
        val stage=FrameLayout(h);h.grimWorkspaceStage=stage;stage.tag="grim-workspace-stage";stage.addView(workspace,FrameLayout.LayoutParams(-1,-1));chrome.addView(stage,LinearLayout.LayoutParams(-1,0,1f))
        val tools=h.row();tools.gravity=Gravity.CENTER_VERTICAL
        val relocated=AdaptiveGrimNavigation.relocated(h.uiPersonalization.pullOrder(),h.visiblePullOrder(),h.data.quickTools)
        val keys=if(plan.railWidth>0 || plan.sliding) emptyList() else relocated
        for((i,key) in keys.withIndex()) {
            val label=h.quickToolLabel(key);val glyph=if(key=="Night") "moon-star" else "notebook-pen"
            val b=h.playerPanel.centeredGlyph(glyph,label) { h.launchGrimoireTool(key) };b.tag="grim-panel-"+key;b.contentDescription="Open "+toolDescription(key)
            val q=LinearLayout.LayoutParams(0,maxOf(dp(48),h.touchSize()),1f);if(i!=0) q.leftMargin=dp(5);tools.addView(b,q);h.grimInspectorTools[key]=b
        }
        val body=FrameLayout(h);h.grimInspectorBody=body;body.tag="grim-inspector-body";body.clipChildren=true;body.clipToPadding=true
        inspector.addView(body,LinearLayout.LayoutParams(-1,0,1f));body.addOnLayoutChangeListener { _,_,t,_,b,_,ot,_,ob -> if(b-t!=ob-ot) resizeNotes() }
        val footer=LinearLayout.LayoutParams(-1,maxOf(dp(48),h.touchSize()));footer.topMargin=dp(4)
        if(tools.childCount>0) inspector.addView(tools,footer)
        h.grimInspectorEmpty=dashboard();body.addView(h.grimInspectorEmpty,FrameLayout.LayoutParams(-1,-1));refreshInspector()
    }
    fun focus(value:Boolean) {
        val workspace=h.grimWorkspace
        if(workspace is GrimFocusWorkspace) { h.grimInspectorFocused=value;workspace.focusInspector(value,true);updateFocusControl() }
    }
    fun updateFocusControl() {
        val workspace=h.grimWorkspace
        if(workspace is GrimFocusWorkspace) h.grimFocusToggle?.let { toggle ->
            val inspect=workspace.isInspectorPrimary();toggle.contentDescription=if(inspect) "Focus grimoire board" else "Focus Storyteller panels";toggle.isSelected=inspect
            toggle.background=h.bg(if(inspect) PANEL else RAISED,if(inspect) GOLD else LINE,11)
        }
    }
    private fun toolDescription(key:String)=when(key){ "Night"->"Night order";"Notes"->"Storyteller notes";else->"Info" }
    private fun dashboard():View {
        val column=h.vertical();column.setPadding(dp(12),dp(10),dp(12),dp(12))
        val quick=h.row();val labels=arrayOf("Script","Reminders");val glyphs=arrayOf("file-text","plus")
        val actions=arrayOf<Runnable>(Runnable { h.reference() },Runnable { h.reminderPicker(-1) })
        for(i in labels.indices) {
            val action=h.pill(labels[i],false,actions[i]);action.contentDescription=if(i==0) "Script reference" else "Reminder tokens"
            action.setCompoundDrawablesWithIntrinsicBounds(IconGlyph.drawable(h,glyphs[i],TEXT,18),null,null,null)
            action.compoundDrawablePadding=dp(7);action.setPadding(dp(12),dp(3),dp(8),dp(3));action.gravity=Gravity.CENTER_VERTICAL or Gravity.LEFT;h.fitLine(action,10f,13f)
            val z=LinearLayout.LayoutParams(0,maxOf(dp(48),h.touchSize()),1f);if(i>0) z.leftMargin=dp(6);quick.addView(action,z)
        }
        val inlineQuick=h.grimInspectorWidth()>=dp(590)
        if(!inlineQuick) h.add(column,quick,-1,maxOf(dp(48),h.touchSize()),6)
        val head=h.row();head.gravity=Gravity.CENTER_VERTICAL
        h.grimRosterTitle=h.title("Players · "+h.data.players.size,16);head.addView(h.grimRosterTitle,LinearLayout.LayoutParams(0,dp(48),1f))
        if(inlineQuick) { val q=LinearLayout.LayoutParams(dp(292),maxOf(dp(48),h.touchSize()));q.rightMargin=dp(8);head.addView(quick,q) }
        h.grimRosterToggle=h.vectorButton("eye","Reveal character roles") { h.grimRosterVisible=!h.grimRosterVisible;refreshRosterVisibility() }
        h.grimRosterToggle?.tag="grim-roster-toggle";head.addView(h.grimRosterToggle,h.lp(48,48));h.add(column,head,-1,48,6)
        h.grimRoster=h.vertical();h.grimRoster?.let { h.add(column,it,-1,-2,0) };h.grimRosterVisible=false;refreshRosterVisibility()
        return h.scroll(column).also { it.isFillViewport=false }
    }
    fun refreshRosterVisibility() {
        val roster=h.grimRoster ?: return;val toggle=h.grimRosterToggle ?: return;val reveal=h.grimRosterVisible
        roster.visibility=View.VISIBLE;roster.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        toggle.isSelected=reveal;toggle.contentDescription=if(reveal) "Hide character roles" else "Reveal character roles"
        IconGlyph.apply(toggle,if(reveal) "eye-off" else "eye",if(reveal) GOLD else TEXT,18,false);toggle.background=h.bg(if(reveal) PANEL else RAISED,if(reveal) GOLD else LINE,9)
        refreshRoster()
    }
    fun refreshRoster() {
        val roster=h.grimRoster ?: return;val title=h.grimRosterTitle ?: return
        val reveal=h.grimRosterVisible;val columns=if(h.grimInspectorWidth()>=dp(590)) 2 else 1
        val signature=StringBuilder().append(reveal).append(':').append(columns).append(':')
        for(p in h.data.players) signature.append(p.name).append('|').append(if(reveal) p.roleId else "").append('|').append(if(reveal) p.perceived else "").append('|').append(p.dead).append('|').append(p.ghost).append('|').append(if(reveal) p.alignment else "").append(';')
        val current=signature.toString()
        if(current==h.grimRosterSignature && roster.childCount>0) return
        h.grimRosterSignature=current;title.text="Players · "+h.data.players.size;roster.removeAllViews()
        if(h.data.players.isEmpty()) { h.add(roster,h.text("No players seated yet.",13,MUTED,false),-1,-2,6);return }
        var rosterRow:LinearLayout?=null
        val rowHeight=maxOf(48,Math.round(h.touchSize()/h.resources.displayMetrics.density/h.layoutScale()))
        for((i,p) in h.data.players.withIndex()) {
            val role=if(reveal) h.data.displayRole(p) else null
            val tile=h.row();tile.gravity=Gravity.CENTER_VERTICAL;tile.setPadding(dp(8),dp(4),dp(6),dp(4));tile.background=h.bg(SURFACE,LINE,10)
            if(role!=null) tile.addView(GrimoireBoard.TokenView(h,h.data,role,p.alignment,p.dead,p.ghost,0),h.lp(38,38))
            else {
                val number=h.text((i+1).toString(),14,if(p.dead) MUTED else GOLD,false);number.gravity=Gravity.CENTER;number.background=h.bg(PANEL,if(p.dead) LINE else GOLD,18);number.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;tile.addView(number,h.lp(34,34))
            }
            val copy=h.vertical();copy.gravity=Gravity.CENTER_VERTICAL;val name=h.text(p.name,13,TEXT,false);h.fitLine(name,10f,13f);h.add(copy,name,-1,-2,0)
            val seatStatus=if(p.dead) if(p.ghost) "Dead · Ghost vote" else "Dead · Vote used" else "Alive"
            val sub=h.text(if(role!=null) role.name+" · "+seatStatus else seatStatus,11,MUTED,false);h.fitLine(sub,9f,11f);h.add(copy,sub,-1,-2,0)
            val fill=LinearLayout.LayoutParams(0,-1,1f);fill.leftMargin=dp(8);tile.addView(copy,fill)
            val arrow=h.vectorButton("chevron-right","Manage "+p.name) { h.select(i) };arrow.background=null;arrow.isClickable=false;arrow.isFocusable=false;arrow.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;tile.addView(arrow,h.lp(36,42))
            tile.contentDescription="Manage player "+(i+1)+", "+p.name+", "+seatStatus+(if(role!=null) ", "+role.name else "");tile.tag="grim-roster-"+i;tile.isFocusable=true;tile.setOnClickListener { h.select(i) };h.pressFeedback(tile)
            if(columns==1) h.add(roster,tile,-1,rowHeight,5)
            else {
                if(i%columns==0) { rosterRow=h.row();h.add(roster,rosterRow,-1,rowHeight,5) }
                val cell=LinearLayout.LayoutParams(0,-1,1f);if(i%columns>0) cell.leftMargin=dp(5);rosterRow!!.addView(tile,cell)
                if(i==h.data.players.size-1 && i%columns==0) { val gap=LinearLayout.LayoutParams(0,1,1f);gap.leftMargin=dp(5);rosterRow.addView(View(h),gap) }
            }
        }
    }
    fun refreshInspector() {
        if(!adaptiveGrim()) return
        val sheet=h.dockSurface?.takeIf{it.parent===h.grimInspectorBody}
        val physical=listOfNotNull(h.nightDrawer,h.notesDrawer).filter{it.parent===h.grimInspectorBody}
        val contenders=physical+listOfNotNull(sheet)
        val top=if(sheet!=null && !SheetController.isPullPage(h.activePage)) sheet else contenders.maxByOrNull(PullStackOrder::of)
        h.grimInspectorBody?.visibility=View.VISIBLE;h.grimInspectorBody?.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        h.grimInspectorEmpty?.let { it.visibility=if(top==null) View.VISIBLE else View.GONE;if(top==null) refreshRosterVisibility() }
        for(surface in contenders){surface.visibility=if(surface===top) View.VISIBLE else View.INVISIBLE;surface.importantForAccessibility=if(surface===top) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
        for((key,b) in h.grimInspectorTools) {
            val active=if(key=="Show") top===sheet && sheet!=null && h.activePage?.caption=="Info" else top!=null && top===(if(key=="Night") h.nightDrawer else h.notesDrawer)
            b.isEnabled=true;b.alpha=1f;b.isSelected=active;b.contentDescription=(if(active) "Hide " else "Open ")+toolDescription(key)
            b.background=h.bg(if(active) GOLD else RAISED,if(active) 0 else LINE,10)
            val icon=when(key) { "Night"->"moon-star";"Notes"->"notebook-pen";else->"info" };b.setGlyph(icon,h.quickToolLabel(key),if(active) ON_ACCENT else TEXT)
        }
    }
    fun resizeNotes() {
        val drawer=h.notesDrawer ?: return
        if(!adaptiveGrim() || drawer.parent!==h.grimInspectorBody) return
        val height=h.grimInspectorBody?.height ?: return
        drawer.findViewWithTag<View>("notes-drawer-header")?.visibility=View.VISIBLE
        drawer.findViewWithTag<View>("notes-phase-label")?.visibility=if(height>=dp(220)) View.VISIBLE else View.GONE
        val edit=drawer.findViewWithTag<View>("storyteller-note-editor")
        if(edit is EditText) edit.post { h.keepNoteCaretVisible(edit) }
    }
    fun capture(out:Bundle?) {
        val d=h.data
        if(out==null || h.screen!="board" || d==null || d.drawActive || h.privateOverlayView!=null) return
        out.putBoolean("nocturne-grim-board",true);out.putBoolean("nocturne-grim-covered",d.covered)
        out.putBoolean("nocturne-grim-inspector-focused",(h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary() ?: h.grimInspectorFocused)
        if(h.nightDrawer!=null) { out.putString("nocturne-grim-base","Night");out.putBoolean("nocturne-grim-first",h.nightReferenceFirst);out.putInt("nocturne-grim-night-scroll",h.nightScroll?.scrollY ?: 0) }
        else if(h.notesDrawer!=null) out.putString("nocturne-grim-base","Notes")
        val stack=linkedMapOf<String,View>()
        h.nightDrawer?.let{stack["Night"]=it};h.notesDrawer?.let{stack["Notes"]=it}
        for(page in h.sheetHistory)page.edgePullKey?.let{key->page.retainedSurface?.let{stack[key]=it}}
        h.activePage?.edgePullKey?.let{key->h.dockSurface?.let{stack[key]=it}}
        out.putStringArrayList("nocturne-grim-stack",ArrayList(stack.entries.sortedBy{PullStackOrder.of(it.value)}.map{it.key}))
        if(h.nightDrawer!=null){out.putBoolean("nocturne-grim-first",h.nightReferenceFirst);out.putInt("nocturne-grim-night-scroll",h.nightScroll?.scrollY ?: 0)}
        var route=h.activePage?.caption ?: ""
        if(route=="Grimoire tools") route="More"
        if(h.playerManagerSeat>=0 && route.startsWith("Seat ")) { out.putString("nocturne-grim-pane","Player");out.putInt("nocturne-grim-seat",h.playerManagerSeat) }
        else if(route in listOf("Info","Script","Script reference","More","Players • clockwise")) out.putString("nocturne-grim-pane",route)
    }
    fun restore(state:Bundle?):Boolean {
        if(state==null || !state.getBoolean("nocturne-grim-board") || h.data.drawActive || !h.data.hasActiveSession()) return false
        h.grimInspectorFocused=state.getBoolean("nocturne-grim-inspector-focused",false);h.showBoard()
        if(state.getBoolean("nocturne-grim-covered") && h.coverDrawer==null) h.showCoverDrawer(false)
        val base=state.getString("nocturne-grim-base","");val route=state.getString("nocturne-grim-pane","")
        val stack=state.getStringArrayList("nocturne-grim-stack")
        if(stack!=null){
            for(key in stack){
                when(key){
                    "Night"->if(h.nightDrawer==null)h.openNight()
                    "Notes"->if(h.notesDrawer==null)h.openNotes()
                    else->if(h.activePage?.edgePullKey!=key)h.launchPullFolder(key)
                }
            }
        }else if(base=="Night"){
            if(h.nightDrawer==null)h.openNight()
        }else if(base=="Notes")h.openNotes()
        else if(h.grimPortraitWorkspace()&&h.nightDrawer!=null)h.openNight()
        if(h.nightDrawer!=null){h.nightReferenceFirst=state.getBoolean("nocturne-grim-first",h.data.day==1);h.renderNightDrawer(false);h.nightScroll?.post{h.nightScroll?.scrollTo(0,state.getInt("nocturne-grim-night-scroll",0))}}
        when(route) {
            "Player"->{val seat=state.getInt("nocturne-grim-seat",-1);if(seat>=0 && seat<h.data.players.size) h.openPlayer(seat)}
            "Script reference"->if(h.activePage?.caption!="Script reference")h.reference()
            "Players • clockwise"->h.openPlayers()
            "Info","Script","More"->if(h.activePage?.caption!=route && h.activePage?.edgePullKey!=route)h.launchGrimoireTool(if(route=="Info") "Show" else route)
        }
        focus(state.getBoolean("nocturne-grim-inspector-focused",false));return true
    }
}
