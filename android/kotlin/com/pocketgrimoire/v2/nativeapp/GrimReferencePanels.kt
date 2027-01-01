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
        val e=h.edit("Private Notes",h.data.notes);e.tag="storyteller-note-editor";e.contentDescription="Private Notes";e.setSingleLine(false);e.gravity=Gravity.TOP;e.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE;e.imeOptions=EditorInfo.IME_FLAG_NO_EXTRACT_UI;e.setHorizontallyScrolling(false);e.isVerticalScrollBarEnabled=false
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
            val page=h.activePage
            val compact=page?.let { h.compactHorizontalSheet(it.edgePullKey) }==true
            val searchHeight=if(compact) h.touchSize() else dp(48)
            val controls=h.row()
            val available=dp(h.sheetWidthEstimateDp())
            val search=h.edit(if(available<dp(340)) "Find Role" else "Find Character","")
            search.contentDescription="Find character";search.tag="grim-script-reference-search"
            controls.addView(search,LinearLayout.LayoutParams(0,searchHeight,1f))
            val viewer=CharacterViewer(h,"reference",CharacterViewer.SINGLE,false)
            val publicRoles=LinkedHashMap<String,GrimoireData.Role>()
            for(line in ScriptTools.roleLines(h.data,h.data.publicScript)) {
                val role=ScriptTools.publicRole(h.data,line)
                publicRoles[role.id]=role
            }
            // Project stable script metadata and relations once. The virtual roster only
            // inflates visible rows, so opening the sheet never lays out the full script.
            val meta=GrimoireData.meta(h.data.publicScript)
            val author=meta.optString("author")
            val rules=meta.optJSONArray("bootlegger")
            val groups=ScriptTools.TEAMS.map { team -> publicRoles.values.filter { it.team==team } }
            val jinxes=ArrayList<ReferenceItem.Jinx>()
            for(i in 0 until h.data.jinxes.length()){
                val entry=h.data.jinxes.optJSONObject(i)?:continue
                val first=publicRoles[entry.optString("id")]?:continue
                val links=entry.optJSONArray("jinx")?:continue
                for(k in 0 until links.length()){
                    val link=links.optJSONObject(k)?:continue
                    val second=publicRoles[link.optString("id")]?:continue
                    jinxes.add(ReferenceItem.Jinx(first,second,link.optString("reason")))
                }
            }
            val rosterAdapter=ReferenceAdapter(h,viewer,compact)
            val list=object:ListView(h){
                override fun onSizeChanged(w:Int,height:Int,oldw:Int,oldh:Int){
                    super.onSizeChanged(w,height,oldw,oldh)
                    if(w>0&&w!=oldw)post{if(isAttachedToWindow&&h.activePage===page) redrawReference()}
                }
                fun redrawReference(){
                    val q=search.text.toString().trim().lowercase(Locale.US)
                    val cols=viewer.columns(maxOf(dp(180),width.takeIf{it>0}?:available),true)
                    val items=ArrayList<ReferenceItem>()
                    if(author.isNotEmpty())items.add(ReferenceItem.Copy("By $author",false))
                    if(rules!=null&&q.isEmpty()&&rules.length()>0){
                        items.add(ReferenceItem.Heading("Bootlegger Rules"))
                        for(i in 0 until rules.length())items.add(ReferenceItem.Copy(rules.optString(i),true))
                    }
                    for(i in groups.indices){
                        val roles=groups[i].filter{it.name.lowercase(Locale.US).contains(q)}
                        if(roles.isEmpty())continue
                        items.add(ReferenceItem.Heading(ScriptTools.LABELS[i]))
                        roles.chunked(cols).forEach{items.add(ReferenceItem.Roles(it,cols))}
                    }
                    if(q.isEmpty()&&jinxes.isNotEmpty()){
                        items.add(ReferenceItem.Heading("Jinxes"))
                        items.addAll(jinxes)
                    }
                    rosterAdapter.update(items)
                }
            }
            list.apply{
                tag="grim-script-reference-list"
                setAdapter(rosterAdapter)
                divider=null
                dividerHeight=dp(5)
                isFocusable=true
                itemsCanFocus=true
                setSelector(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                PanelScrollbars.style(this)
            }
            val toolsWidth=CharacterViewer.compactWidth(h)
            val shareWidth=if(compact)searchHeight+dp(4) else 0
            // Preserve a usable search field even with the compact share icon.
            val splitTools=available<toolsWidth+shareWidth+dp(125)
            val tools=if(splitTools)h.row()else controls
            tools.gravity=Gravity.CENTER_VERTICAL or Gravity.END
            tools.addView(viewer.controls{list.redrawReference()},LinearLayout.LayoutParams(toolsWidth,searchHeight))
            var sharing=false
            fun share(){
                // A retained page remains mounted behind its modal. Ignore extra
                // presses during transitions instead of opening duplicate sheets.
                if(sharing||h.activePage!==page||!l.isShown||h.sheetSurface?.importantForAccessibility==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)return
                sharing=true
                try{ScriptTools.share(h,h.data,h.data.publicScript)}
                finally{sharing=false}
            }
            if(compact){
                val action=h.vectorButton("share-2","Share public script",::share)
                action.tag="grim-script-reference-share"
                tools.addView(action,LinearLayout.LayoutParams(searchHeight,searchHeight).apply{leftMargin=dp(4)})
            }
            l.addView(controls,LinearLayout.LayoutParams(-1,searchHeight).apply{bottomMargin=dp(3)})
            if(splitTools)l.addView(tools,LinearLayout.LayoutParams(-1,searchHeight))
            l.addView(list,LinearLayout.LayoutParams(-1,0,1f))
            if(!compact){
                val action=h.pill(if(splitTools)"Share" else "Share Script",true,::share)
                action.tag="grim-script-reference-share"
                action.contentDescription="Share public script"
                h.fitLine(action,10f,14f)
                // A stationary footer has the same height during open/close.
                l.addView(action,LinearLayout.LayoutParams(-1,searchHeight).apply{topMargin=dp(4)})
            }
            // Coalesce fast typing rather than rebuilding the roster for each key.
            val refresh=Runnable{if(h.activePage===page&&list.isAttachedToWindow)list.redrawReference()}
            h.watch(search){list.removeCallbacks(refresh);list.postDelayed(refresh,70)}
            list.redrawReference()
        }
    }

    private sealed class ReferenceItem {
        data class Heading(val text:String):ReferenceItem()
        data class Copy(val text:String,val accent:Boolean):ReferenceItem()
        data class Roles(val roles:List<GrimoireData.Role>,val columns:Int):ReferenceItem()
        data class Jinx(val first:GrimoireData.Role,val second:GrimoireData.Role,val reason:String):ReferenceItem()
    }

    private class ReferenceAdapter(
        private val h:MainActivity,private val viewer:CharacterViewer,private val compact:Boolean
    ):BaseAdapter(){
        private var rows:List<ReferenceItem> = emptyList()
        private var displayKey=""
        fun update(next:List<ReferenceItem>){
            val key="${viewer.mode}:${viewer.zoom}:${viewer.abilities}:${h.data.grayscaleIcons}"
            if(next==rows&&key==displayKey)return
            rows=next;displayKey=key;notifyDataSetChanged()
        }
        override fun getCount()=rows.size
        override fun getItem(position:Int)=rows[position]
        override fun getItemId(position:Int)=position.toLong()
        override fun areAllItemsEnabled()=false
        override fun isEnabled(position:Int)=rows[position] is ReferenceItem.Roles||rows[position] is ReferenceItem.Jinx
        override fun getViewTypeCount()=4
        override fun getItemViewType(position:Int)=when(rows[position]){
            is ReferenceItem.Heading->0
            is ReferenceItem.Copy->1
            is ReferenceItem.Roles->2
            is ReferenceItem.Jinx->3
        }
        private data class RoleRow(val key:String,val cards:MutableList<CharacterViewer.Card?>)
        override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
            val item=rows[position]
            return when(item){
                is ReferenceItem.Heading->{
                    val view=(convertView as? TextView)?:if(compact)h.text("",12f,GOLD,true)else h.title("",16f)
                    view.text=item.text;view.setCompoundDrawables(null,null,null,null)
                    if(CharacterTypeArtwork.applyHeader(view,item.text,h.dp(if(compact)23f else 30f),h.dp(6f)))view.gravity=Gravity.CENTER_VERTICAL
                    view.setPadding(0,h.dp(if(compact)2f else 8f),0,h.dp(3f));view
                }
                is ReferenceItem.Copy->{
                    val view=(convertView as? TextView)?:h.text("",13f,MUTED,false)
                    view.text=item.text;view.setTextColor(if(item.accent)GOLD else MUTED);view
                }
                is ReferenceItem.Roles->{
                    val key="${viewer.mode}:${viewer.zoom}:${item.columns}"
                    val old=convertView as? LinearLayout
                    val existing=old?.tag as? RoleRow
                    val row=if(existing?.key==key)old!! else h.row().apply{gravity=Gravity.TOP;tag=RoleRow(key,MutableList(item.columns){null})}
                    val holder=row.tag as RoleRow
                    if(row.childCount!=item.columns){
                        row.removeAllViews()
                        repeat(item.columns){col->
                            val cell=FrameLayout(h)
                            row.addView(cell,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=if(col>0)h.dp(5f)else 0})
                        }
                    }
                    repeat(item.columns){col->
                        val cell=row.getChildAt(col) as FrameLayout
                        val role=item.roles.getOrNull(col)
                        if(role==null){
                            holder.cards[col]?.let(viewer::recycleBare)
                            cell.visibility=View.INVISIBLE
                        }else{
                            cell.visibility=View.VISIBLE
                            var card=holder.cards[col]
                            val activate=Runnable{CharacterPanel.show(h,role)}
                            if(card==null){
                                card=viewer.card(role,true,activate,null,viewer.abilities)
                                holder.cards[col]=card
                                cell.addView(card.view,FrameLayout.LayoutParams(-1,-2))
                            }else viewer.rebindBare(card,role,activate,null,viewer.abilities,role.name,null,role.name+if(viewer.abilities)", "+role.ability else "")
                        }
                    }
                    row
                }
                is ReferenceItem.Jinx->{
                    // Jinx cards are relatively uncommon and have two distinct art
                    // subscriptions. Only instantiate the currently displayed pair.
                    val jinx=h.card();jinx.setPadding(h.dp(8f),h.dp(7f),h.dp(8f),h.dp(7f))
                    val pair=h.row();pair.gravity=Gravity.CENTER_VERTICAL
                    for(r in listOf(item.first,item.second)){
                        val art=ImageView(h);CharacterPanel.bindArt(h,r,art,h.dp(39f))
                        art.scaleType=ImageView.ScaleType.FIT_CENTER;art.contentDescription="Read "+r.name+" character"
                        art.isFocusable=true;art.isClickable=true;art.setOnClickListener{CharacterPanel.show(h,r)}
                        ArtworkDesaturation.apply(art,h.data.grayscaleIcons)
                        pair.addView(art,h.lp(48,48))
                    }
                    val names=h.text(item.first.name+" x "+item.second.name,13f,GOLD,true)
                    pair.addView(names,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(5f)})
                    h.add(jinx,pair,-1,-2,3);h.insetDivider(jinx,4)
                    h.add(jinx,h.text(item.reason,13f,TEXT,false),-1,-2,0);jinx
                }
            }
        }
    }
}
