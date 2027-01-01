package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.text.InputType
import android.view.inputmethod.InputMethodManager
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import java.util.Locale

/** Private note editing and public script reference use existing shared character surfaces. */
internal class GrimReferencePanels(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    fun resizeNotes() {
        val viewport=h.notesDrawer as? FrameLayout ?: return
        if(h.folderRail==null || viewport.parent!==h.boardFrame) return
        val face=h.movingFolder(viewport) as? FrameLayout ?: return
        if(face.childCount==0) return
        val drawer=face.getChildAt(0) as LinearLayout
        val edge=h.edgeFor("Notes");val w=h.pullRailWidth();val height=h.pullRailHeight();val reserve=if(h.edgeSlots.containsKey("Notes")) h.pullExtent() else 0;val gutter=h.closeClearance("Notes")
        val side=h.edgeVertical("Notes");val width=if(side) minOf(dp(440)+gutter,w) else w
        var left=dp(10)+(if(edge==FourEdgePacking.RIGHT) reserve else if(edge==FourEdgePacking.LEFT) gutter else 0)
        var right=dp(10)+(if(edge==FourEdgePacking.LEFT) reserve else if(edge==FourEdgePacking.RIGHT) gutter else 0)
        var top=dp(8)+(if(edge==FourEdgePacking.BOTTOM) reserve else if(edge==FourEdgePacking.TOP) gutter else 0)
        var bottom=dp(8)+(if(edge==FourEdgePacking.TOP) reserve else if(edge==FourEdgePacking.BOTTOM) gutter else 0)
        val compact=!side && height-top-bottom<dp(64);val slot=h.edgeSlots["Notes"]
        if(compact && slot!=null) {
            top=dp(8);bottom=top
            if(slot.x>=w-slot.x-slot.size) { left=dp(10);right=w-slot.x+dp(5) }
            else { left=slot.x+slot.size+dp(5);right=dp(10) }
        }
        val wasCompact=face.tag=="notes-compact-surface"
        if(compact!=wasCompact) { face.tag=if(compact) "notes-compact-surface" else null;face.background=h.joinedFolderSurface("Notes",if(compact) 0 else reserve) }
        if(drawer.paddingLeft!=left || drawer.paddingTop!=top || drawer.paddingRight!=right || drawer.paddingBottom!=bottom) drawer.setPadding(left,top,right,bottom)
        val room=maxOf(0,height-top-bottom)
        drawer.findViewWithTag<View>("notes-drawer-header")?.visibility=if(room>=dp(125)) View.VISIBLE else View.GONE
        drawer.findViewWithTag<View>("notes-phase-label")?.visibility=if(room>=dp(195)) View.VISIBLE else View.GONE
        val old=viewport.layoutParams as FrameLayout.LayoutParams
        if(old.width!=width || old.height!=height) {
            val priorTravel=h.folderTravel("Notes",viewport);val offset=kotlin.math.abs(if(side) face.translationX else face.translationY);val fraction=if(priorTravel>0) offset/priorTravel else 0f
            viewport.layoutParams=h.canvasPanelFrame(edge,width,height);if(offset>.5f) h.setMovingOffset("Notes",face,maxOf(0,(if(side) width else height)-reserve)*minOf(1f,fraction))
        }
        viewport.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
        val x=if(edge==FourEdgePacking.RIGHT) (h.boardFrame?.width ?: 0)-h.canvasRight()-width else h.canvasLeft();val y=if(edge==FourEdgePacking.BOTTOM) (h.boardFrame?.height ?: 0)-h.canvasBottom()-height else h.canvasTop()
        viewport.layout(x,y,x+width,y+height);viewport.invalidate()
        val input=drawer.findViewWithTag<View>("storyteller-note-editor");if(input is EditText) input.post { keepCaret(input) }
    }
    fun keepCaret(e:EditText) {
        val layout=e.layout ?: return
        if(!e.hasFocus() || e.selectionEnd<0) return
        val line=layout.getLineForOffset(minOf(e.selectionEnd,e.text.length));val room=e.height-e.totalPaddingTop-e.totalPaddingBottom
        if(room<=0) return
        var scroll=e.scrollY;val top=layout.getLineTop(line);val bottom=layout.getLineBottom(line)
        if(top<scroll) scroll=top else if(bottom>scroll+room) scroll=bottom-room
        e.scrollTo(0,scroll.coerceIn(0,maxOf(0,layout.height-room)))
    }
    fun openNotes() {
        if(h.screen!="board") h.showBoard()
        h.notesDrawer?.let { old -> h.notesDrawer=null;h.closeFolder(old,true);h.refreshFolders();return }
        val drawer=h.vertical();drawer.setPadding(dp(12),dp(8),h.folderContentRightInset(),dp(10))
        val viewport=h.mountFolder("Notes",drawer,Runnable { openNotes() });h.notesDrawer=viewport;val moving=h.movingFolder(viewport);val width=h.folderTravel("Notes",viewport)
        val header=h.row();header.tag="notes-drawer-header";val title=h.title("Storyteller notes",18f);header.addView(title,LinearLayout.LayoutParams(0,-2,1f));h.bindFolderHandle(title,"Notes",Runnable { openNotes() })
        if(h.adaptiveGrim() || !h.edgeSlots.containsKey("Notes")) h.appendControl(header,h.vectorButton(if(h.adaptiveGrim()) "x" else h.edgeArrow("Notes",true),"Close Storyteller notes",Runnable { openNotes() }),48,48,0)
        h.add(drawer,header,-1,48,6)
        val e=h.edit("Private notes",h.data.notes);e.tag="storyteller-note-editor";e.contentDescription="Private notes";e.setSingleLine(false);e.gravity=Gravity.TOP;e.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE;e.imeOptions=EditorInfo.IME_FLAG_NO_EXTRACT_UI;e.setHorizontallyScrolling(false);e.isVerticalScrollBarEnabled=false
        val editor=h.vertical();editor.isFocusableInTouchMode=true
        val toolbar=h.row();toolbar.tag="notes-edit-actions";toolbar.gravity=Gravity.CENTER_VERTICAL
        val target=maxOf(dp(48),h.touchSize())
        val phase=h.text((if(h.data.phase=="day") "Day " else "Night ")+h.data.day,14,MUTED,false);phase.gravity=Gravity.START or Gravity.CENTER_VERTICAL;phase.tag="notes-phase-label"
        val phaseSpace=h.row();phaseSpace.addView(phase,LinearLayout.LayoutParams(-1,-1));toolbar.addView(phaseSpace,LinearLayout.LayoutParams(0,target,1f))
        var editStart=e.text.toString()
        fun finish(cancel:Boolean){
            if(cancel){e.setText(editStart);e.setSelection(e.length())}
            val keyboard=h.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            keyboard?.hideSoftInputFromWindow(e.windowToken,0);e.clearFocus();editor.requestFocus()
        }
        val cancel=h.vectorButton("x","Cancel editing Storyteller notes",Runnable{finish(true)});cancel.tag="keyboard-cancel-tick"
        val tick=h.vectorButton("check","Finish editing Storyteller notes",Runnable{finish(false)});tick.tag="keyboard-done-tick"
        for(button in listOf(cancel,tick)){button.setBackgroundColor(Color.TRANSPARENT);button.setPadding(dp(4),dp(4),dp(4),dp(4));toolbar.addView(button,LinearLayout.LayoutParams(target,target))}
        IconGlyph.apply(tick,"check",GOLD,22,false)
        fun showActions(active:Boolean){cancel.visibility=if(active)View.VISIBLE else View.INVISIBLE;tick.visibility=cancel.visibility}
        var seenKeyboard=false
        val previous=e.onFocusChangeListener
        e.setOnFocusChangeListener{v,focused->previous?.onFocusChange(v,focused);if(focused){editStart=e.text.toString();seenKeyboard=false};showActions(focused)}
        if(Build.VERSION.SDK_INT>=30) editor.setOnApplyWindowInsetsListener{_,insets->if(e.hasFocus()){
            if(insets.isVisible(WindowInsets.Type.ime())){seenKeyboard=true;showActions(true)}
            else if(seenKeyboard)showActions(false)
        };insets}
        h.watch(e) { text->h.data.notes=text;h.data.save();e.post { keepCaret(e) } }
        editor.addView(toolbar,LinearLayout.LayoutParams(-1,target));editor.addView(e,LinearLayout.LayoutParams(-1,0,1f));showActions(e.hasFocus())
        drawer.addView(editor,LinearLayout.LayoutParams(-1,0,1f))
        if(h.adaptiveGrim()) h.resizeInspectorNotes() else resizeNotes()
        h.setMovingOffset("Notes",moving,width)
        if(h.folderDragActive) h.setMovingOffset("Notes",moving,width)
        else if(h.data.reduceMotion) h.setMovingOffset("Notes",moving,0f)
        else (moving ?: viewport).animate().translationX(0f).translationY(0f).setDuration(220).setUpdateListener { h.updatePullOcclusion() }.withEndAction(h::updatePullOcclusion).start()
        h.refreshFolders()
    }
    fun reference() {
        h.openBottom("Script reference",780) { l ->
            val compact=h.activePage?.let { h.compactHorizontalSheet(it.edgePullKey) }==true
            val searchHeight=if(compact) h.touchSize() else dp(48);val controls=h.row();val search=h.edit(if(h.sheetWidthEstimateDp()<340) "Find role" else "Find character","");search.contentDescription="Find character"
            controls.addView(search,LinearLayout.LayoutParams(0,searchHeight,1f));val list=h.vertical();val viewer=CharacterViewer(h,"reference",CharacterViewer.SINGLE,false)
            val publicRoles=LinkedHashMap<String,GrimoireData.Role>()
            for(line in ScriptTools.roleLines(h.data,h.data.publicScript)) { val role=ScriptTools.publicRole(h.data,line);publicRoles[role.id]=role }
            val render=Runnable {
                list.removeAllViews();val q=search.text.toString().lowercase(Locale.US);val m=GrimoireData.meta(h.data.publicScript)
                if(m.has("author")) h.add(list,h.text("By "+m.optString("author"),12,MUTED,false),-1,-2,5)
                val br=m.optJSONArray("bootlegger")
                if(br!=null && q.isEmpty()) { h.section(list,"Bootlegger rules");for(i in 0 until br.length()) h.add(list,h.text(br.optString(i),13,GOLD,false),-1,-2,6) }
                for(i in ScriptTools.TEAMS.indices) {
                    val roles=publicRoles.values.filter { it.team==ScriptTools.TEAMS[i] && it.name.lowercase(Locale.US).contains(q) }
                    if(roles.isEmpty()) continue
                    if(compact) h.add(list,h.text(ScriptTools.LABELS[i],12,GOLD,true),-1,-2,2) else h.section(list,ScriptTools.LABELS[i])
                    viewer.rows(list,roles,true,viewer.abilities,{ r->CharacterPanel.show(h,r) },null,null)
                }
                if(q.isEmpty()) {
                    val jinxGroup=h.vertical()
                    for(i in 0 until h.data.jinxes.length()) {
                        val entry=h.data.jinxes.optJSONObject(i) ?: continue;val first=publicRoles[entry.optString("id")] ?: continue
                        val j=entry.optJSONArray("jinx") ?: continue
                        for(k in 0 until j.length()) {
                            val x=j.optJSONObject(k) ?: continue;val second=publicRoles[x.optString("id")] ?: continue
                            val jinx=h.card();jinx.setPadding(dp(8),dp(7),dp(8),dp(7));val pair=h.row();pair.gravity=Gravity.CENTER_VERTICAL
                            for(r in listOf(first,second)) {
                                val art=ImageView(h);CharacterPanel.bindArt(h,r,art,dp(39));art.scaleType=ImageView.ScaleType.FIT_CENTER;art.contentDescription="Read "+r.name+" character";art.isFocusable=true;art.isClickable=true;art.setOnClickListener { CharacterPanel.show(h,r) };if(h.data.grayscaleIcons) art.colorFilter=GrimoireBoard.MONO;pair.addView(art,h.lp(48,48))
                            }
                            val names=h.text(first.name+" x "+second.name,13,GOLD,true);val nameP=LinearLayout.LayoutParams(0,-2,1f);nameP.leftMargin=dp(5);pair.addView(names,nameP);h.add(jinx,pair,-1,-2,3);h.insetDivider(jinx,4);h.add(jinx,h.text(x.optString("reason"),13,TEXT,false),-1,-2,0);h.add(jinxGroup,jinx,-1,-2,6)
                        }
                    }
                    if(jinxGroup.childCount>0) { h.sectionLine(list,"Jinxes","triangle-alert",6);h.add(list,jinxGroup,-1,-2,0) }
                }
            }
            val toolsWidth=CharacterViewer.compactWidth(h);val splitTools=h.sheetWidthEstimateDp()<265;val tools=if(splitTools) h.row() else controls;tools.gravity=Gravity.CENTER_VERTICAL or Gravity.END
            tools.addView(viewer.controls { render.run();viewer.animate(list) },LinearLayout.LayoutParams(toolsWidth,searchHeight))
            if(compact) { val share=h.vectorButton("share-2","Share public script") { ScriptTools.share(h,h.data,h.data.publicScript) };val sp=LinearLayout.LayoutParams(searchHeight,searchHeight);sp.leftMargin=dp(4);tools.addView(share,sp) }
            val searchBar=LinearLayout.LayoutParams(-1,searchHeight);searchBar.bottomMargin=dp(3);l.addView(controls,searchBar);if(splitTools) l.addView(tools,LinearLayout.LayoutParams(-1,searchHeight))
            h.watch(search) { render.run() };render.run();l.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f))
            if(!compact) { val share=h.pill(if(splitTools) "Share" else "Share script",true) { ScriptTools.share(h,h.data,h.data.publicScript) };share.contentDescription="Share public script";h.fitLine(share,10f,14f);h.add(l,share,-1,48,4) }
        }
    }
}
