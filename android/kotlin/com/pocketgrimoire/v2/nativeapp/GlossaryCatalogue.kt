package com.pocketgrimoire.v2.nativeapp

import android.graphics.drawable.ColorDrawable
import android.graphics.Color
import android.text.InputFilter
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.net.URI
import java.util.Locale
import java.util.Collections

/**
 * Native public glossary/creator selection controller. Owns the complete
 * mounted toolbar, virtual list, search/filter/order/selection lifecycle.
 * The legacy CharactersUi entry still owns its creator/import/detail workflows
 * and existing nested ABI names; no duplicate viewer or role data model.
 */
internal open class GlossaryCatalogue(
    @JvmField val ui:CharactersUi,
    @JvmField val host:LinearLayout,
    @JvmField val options:CharactersUi.CatalogState,
    @JvmField val picking:Boolean,
    @JvmField val changed:Runnable?
) {
    private val a=ui.a
    private val data=ui.data
    private val state=ui.state
    private val localWidth=if(AdaptiveWindow.of(a).widthDp>=600&&!picking)
        AdaptiveCataloguePane.width(host,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28)) else a.resources.displayMetrics.widthPixels
    private val wideSingle=!picking&&ui.pane==null&&AdaptiveWindow.of(a).widthDp>=600&&localWidth>=dp(480)
    @JvmField val viewer=CharacterViewer(a,if(picking)"creator" else if(wideSingle)"glossary-tablet-gallery" else "glossary",if(wideSingle)CharacterViewer.DOUBLE else CharacterViewer.SINGLE,false)
    @JvmField val compactControls=localWidth.toFloat()/maxOf(1,dp(100))*100<365
    @JvmField val compactToolbar=localWidth.toFloat()/maxOf(1,dp(100))*100<460
    @JvmField val search:EditText
    @JvmField val filter:TextView
    @JvmField val order:TextView
    @JvmField val count:TextView
    private var draftButton:TextView?=null
    @JvmField var homebrewScope:TextView?=null
    @JvmField val list:ListView
    @JvmField val adapter:CharactersUi.CatalogAdapter
    @JvmField var favouriteIds:Set<String> = emptySet()
    @JvmField val favouritePaint:Runnable

    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun row()=ui.row()
    private fun text(s:String,n:Int,color:Int,bold:Boolean)=ui.text(s,n.toFloat(),color,bold)
    private fun button(glyph:String,label:String,action:Runnable)=ui.icon(glyph,label,action)
    private fun add(parent:LinearLayout,child:View,height:Int,gap:Int)=ui.add(parent,child,height,gap)
    private fun action(s:String,glyph:String?,primary:Boolean,callback:Runnable)=ui.action(s,glyph,primary,callback)
    private fun weight(parent:LinearLayout,v:View,height:Int,gap:Int)=ui.weight(parent,v,height,gap)

    init {
        val searchRow=row()
        search=ui.field("Search Characters",options.query){s->options.query=s;options.first=0;refresh(false)}
        search.contentDescription="Search names or abilities"
        search.background=a.bg(MainActivity.PANEL,MainActivity.GOLD,10f)
        search.setCompoundDrawables(IconGlyph.drawable(a,"search",MainActivity.MUTED,19),null,null,null)
        search.compoundDrawablePadding=dp(7)
        search.filters=arrayOf(InputFilter.LengthFilter(160));search.setSingleLine(true)
        search.imeOptions=EditorInfo.IME_ACTION_SEARCH
        search.setOnEditorActionListener{_,_,_->ui.hideKeyboard(search);true}
        searchRow.addView(ScriptTools.clearableField(a,search),LinearLayout.LayoutParams(0,touch(),1f))
        val favourites=button("material:favorite_border","Show favourite characters",Runnable{})
        favouritePaint=Runnable{
            val selected=options.source==3
            favourites.isSelected=selected
            favourites.contentDescription=if(selected)"Show all characters" else "Show favourite characters"
            IconGlyph.apply(favourites,if(selected)"material:favorite" else "material:favorite_border",if(selected)MainActivity.GOLD else MainActivity.TEXT,21,false)
            favourites.background=a.bg(if(selected)MainActivity.RAISED else MainActivity.PANEL,if(selected)MainActivity.GOLD else MainActivity.LINE,10f)
        }
        favouritePaint.run()
        favourites.setOnClickListener{setSource(if(options.source==3)options.lastSource else 3);options.first=0;favouritePaint.run();refresh(false)}
        val tap=ExpressiveChoices.touch(a)
        searchRow.addView(favourites,LinearLayout.LayoutParams(tap,touch()).apply{leftMargin=dp(3)})
        filter=button("material:filter_list","Character Filters",Runnable(::filters))
        searchRow.addView(filter,LinearLayout.LayoutParams(tap,touch()).apply{leftMargin=maxOf(2,dp(3))})

        val toolbar=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(3),0,dp(3))}
        val savedHomebrew=!picking&&state.tab==1
        if(!picking&&!savedHomebrew){
            val create=a.pill(if(ui.model.selected().isNotEmpty())"Open Draft" else "Make Script",true){ui.hideKeyboard(search);ui.beginCreator()}
            draftButton=create
            create.setPadding(dp(2),0,dp(2),0);create.setSingleLine(true)
            create.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,TypedValue.COMPLEX_UNIT_SP)
            if(wideSingle){
                toolbar.addView(create,LinearLayout.LayoutParams(dp(160),touch()).apply{rightMargin=dp(6)})
                toolbar.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
            }else toolbar.addView(create,LinearLayout.LayoutParams(0,touch(),1f).apply{rightMargin=dp(6)})
        }
        count=text("",11,MainActivity.MUTED,false).apply{setPadding(dp(2),0,dp(2),0);maxLines=1;ellipsize=TextUtils.TruncateAt.END}
        val group=row().apply{gravity=Gravity.CENTER_VERTICAL;background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f);setPadding(dp(3),dp(3),dp(3),dp(3))}
        order=button("material:sort_by_alpha","Character Order",Runnable(::sort))
        order.background=a.innerBg(MainActivity.PANEL,MainActivity.LINE,12f,3f)
        group.addView(order,LinearLayout.LayoutParams(tap,touch()))
        val layout=viewer.controls(12f,3f){refreshViewOptions();animateList()}
        // The shared chooser includes an unscaled physical gap; use its exact measured width.
        // Reconstructing this width with dp(14) clips its left edge at fractional UI scales.
        group.addView(layout,LinearLayout.LayoutParams(CharacterViewer.compactWidth(a),touch()).apply{leftMargin=dp(4)})
        toolbar.addView(group,LinearLayout.LayoutParams(-2,-2))
        if(savedHomebrew){
            val extraCount=if(data.homebrewDiscovery)2 else 1
            val groupWidth=tap+CharacterViewer.compactWidth(a)+dp(4)+dp(3)*2
            val actions=if(groupWidth+extraCount*(tap+dp(5))>localWidth-dp(28))row().apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL;setPadding(0,0,0,dp(3))}else toolbar
            actions.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
            if(data.homebrewDiscovery){
                val browse=button("external-link","Browse public Homebrew Wiki",Runnable(::browseWikiMenu))
                actions.addView(browse,LinearLayout.LayoutParams(tap,touch()).apply{leftMargin=dp(5)})
            }
            val importRole=button("file-up","Import homebrew characters",Runnable{
                ui.showHomebrewImport{
                    ui.reloadCatalogue();setSource(1)
                    options.editions.clear();options.editions.addAll(CharactersUi.EDITIONS)
                    options.teams.clear();options.teams.addAll(CharactersUi.TEAMS)
                    options.query="";search.setText("");refresh(false)
                }
            })
            actions.addView(importRole,LinearLayout.LayoutParams(tap,touch()).apply{leftMargin=dp(5)})
            if(actions!==toolbar){add(host,toolbar,-2,2);add(host,actions,-2,4)}
        }else if(picking)toolbar.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
        if(toolbar.parent==null)add(host,toolbar,-2,4);add(host,count,-2,3)
        list=if(picking)ListView(a) else CharactersUi.CatalogueList(ui)
        list.divider=null;list.dividerHeight=0;list.selector=ColorDrawable(Color.TRANSPARENT)
        PanelScrollbars.style(list);list.isVerticalScrollBarEnabled=false;list.isHorizontalScrollBarEnabled=false
        // Keep top breathing room outside ListView. On its very first layout
        // setSelectionFromTop uses the as-yet unresolved native list padding;
        // an inner top inset would manufacture a few pixels of scroll.
        list.clipToPadding=false;list.setPadding(0,0,0,dp(4))
        // Java nested adapter is an ABI-compatible constructor boundary only.
        adapter=ui.CatalogAdapter(this as CharactersUi.Catalog)
        list.adapter=adapter
        host.addView(list,LinearLayout.LayoutParams(-1,0,1f).apply{topMargin=dp(6)})
        list.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(v:AbsListView,s:Int){}
            override fun onScroll(v:AbsListView,first:Int,visible:Int,total:Int){
                if(total>0){options.first=first;options.offset=(list.getChildAt(0)?.top?:list.paddingTop)-list.paddingTop;if(!picking)ui.catalogueScrollOffset(list,first,options.offset)}
            }
        })
        if(!picking&&AdaptiveCataloguePane.tablet(a))AdaptiveCataloguePane.controlRow(a,host,searchRow,560,4)else add(host,searchRow,-2,4)
        if(picking)add(host,action("Done","check",true,Runnable{ui.hideKeyboard(search);a.dismissUserSheet();changed?.run()}),touch(),6)
        refresh(true)
        if(picking){host.isFocusableInTouchMode=true;host.requestFocus()}
    }

    fun animateList(){viewer.animate(list)}
    /** The mounted view chooser must not reset a browsing gesture or expand
     * the shared header. Restore the first visible semantic role after a
     * column/size change, not the previous row index (which may now differ). */
    fun refreshViewOptions(){
        val oldIndex=list.firstVisiblePosition.coerceAtLeast(0)
        // ListView.setSelectionFromTop takes an offset relative to its padding,
        // not the absolute child top. Never replace a visible group heading
        // with its first role: that silently scrolls a whole heading away.
        val oldTop=list.getChildAt(0)?.top?:list.paddingTop
        options.first=oldIndex;options.offset=oldTop-list.paddingTop
        refresh(true,adapter.entries.getOrNull(oldIndex))
    }
    fun refresh(keep:Boolean)=refresh(keep,null)
    private fun refresh(keep:Boolean,anchor:CharactersUi.Entry?){
        paintHomebrewScope()
        favouriteIds=if(options.source==3)FavoriteRoles.ids(a) else emptySet()
        favouritePaint.run()
        val first=if(keep)options.first else 0
        val offset=if(keep)options.offset else 0
        val result=GlossaryQuery.select(ui,options,picking,favouriteIds)
        (list as? CharactersUi.CatalogueList)?.resetMotionMetrics()
        adapter.replace(result);setCount(result.size)
        restoreDetail()
        val n=(if(options.teams.size==CharactersUi.TEAMS.size)0 else 1)+(if(options.editions.size==CharactersUi.EDITIONS.size)0 else 1)+(if(options.source==0)0 else 1)
        filter.text="";filter.contentDescription=if(n==0)"Character Filters" else "Character Filters, $n active"
        IconGlyph.apply(filter,"filter-funnel",if(n>0)MainActivity.GOLD else MainActivity.TEXT,22,false)
        order.text="";order.contentDescription="Character order: "+CharactersUi.GROUPS[options.grouping]+", "+CharactersUi.ORDERS[options.order]
        IconGlyph.apply(order,"material:sort_by_alpha",MainActivity.TEXT,22,false)
        if(adapter.entries.isNotEmpty()){
            val index=anchor?.let{entry->
                if(entry.header!=null)adapter.entries.indexOfFirst{it.header==entry.header}
                else adapter.entries.indexOfFirst{row->row.roles.any{it.id==entry.roles.firstOrNull()?.id}}
            }?.takeIf{it>=0}?:minOf(first,adapter.entries.size-1)
            list.setSelectionFromTop(index,offset)
        }
    }
    private fun restoreDetail(){
        if(picking||state.mode!=0)return
        val channel=if(state.tab==1)"glossary:saved" else "glossary:official"
        val pane=ui.pane
        val chosen=pane?.selected()?:AdaptiveCataloguePane.remembered(a,channel)
        val restore=when {
            chosen.startsWith("role:")->ui.byId[chosen.substring(5)]?.let{role->Runnable{ui.detailRole(role){refresh(true)}}}
            chosen.startsWith("article:")&&state.tab==1->ui.importedById.values.firstOrNull {
                try{chosen=="article:"+URI.create(it.sourceUrl()).path}catch(_:RuntimeException){false}
            }?.let{entry->Runnable{HomebrewArticleUi(ui).openImported(entry){refresh(true)}}}
            else->null
        }
        if(restore!=null){if(pane!=null)pane.restore(chosen,restore) else AdaptiveCataloguePane.restoreCompact(a,list,channel,chosen,restore)}
    }
    fun paintHomebrewScope(){
        val b=homebrewScope?:return;val on=options.source==1
        b.text="Homebrew";b.isSelected=on;b.setTextColor(if(on)MainActivity.ON_ACCENT else MainActivity.TEXT)
        b.background=a.bg(if(on)MainActivity.GOLD else MainActivity.PANEL,if(on)0 else MainActivity.LINE,10f)
        if(compactToolbar){b.setTextSize(TypedValue.COMPLEX_UNIT_PX,11*a.resources.displayMetrics.density);b.setCompoundDrawables(null,null,null,null)}
        else IconGlyph.apply(b,"book-open",if(on)MainActivity.ON_ACCENT else MainActivity.TEXT,17,true)
        b.contentDescription=if(on)"Show official characters" else "Show homebrew characters"
    }
    fun setSource(source:Int){
        if(source==3&&options.source!=3)options.lastSource=options.source else if(source!=3)options.lastSource=source
        options.source=source
    }
    fun sourceMatches(role:GrimoireData.Role)=GlossaryQuery.sourceMatches(ui,options,picking,favouriteIds,role)
    fun iconColumns():Int {
        val d=a.resources.displayMetrics.density
        return ((a.resources.displayMetrics.widthPixels-dp(28))/maxOf(60*d,dp(52).toFloat())).toInt().coerceIn(3,8)
    }
    fun setCount(n:Int){
        val total=ui.all.count{sourceMatches(it)&&(!picking||it.id in ui.playableIds)}
        val source=when(options.source){0->"Official";1->"Saved Homebrew";3->"Favourites";else->"All Sources"}
        val selected=ui.model.selected().size
        draftButton?.let{val label=if(selected>0)"Open Draft" else "Make Script";it.text=label;it.contentDescription=label}
        count.text="$source · $n / $total"+if(picking)" · $selected selected" else ""
        count.contentDescription="$source: $n of $total characters"+if(picking)", $selected selected" else ""
    }
    fun toggle(r:GrimoireData.Role){
        if(ui.model.contains(r.id))ui.model.remove(r.id) else ui.model.add(r.id)
        a.haptic()
        val first=list.firstVisiblePosition;val off=(list.getChildAt(0)?.top?:list.paddingTop)-list.paddingTop
        adapter.notifyDataSetChanged();list.setSelectionFromTop(first,off);setCount(adapter.roleCount);changed?.run()
    }
    fun filters(){
        ui.hideKeyboard(search)
        a.openBottom("Character Filters",560){l->
            val sc=PanelScrollbars.create(a);val panel=ui.column();sc.addView(panel);l.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
            val reset=Runnable{
                options.teams.clear();options.teams.addAll(CharactersUi.TEAMS)
                options.editions.clear();options.editions.addAll(CharactersUi.EDITIONS)
                setSource(if(!picking&&state.tab==1)1 else 0);refresh(false);a.dismissUserSheet()
            }
            if(picking)ui.optionSection(panel,"Source",arrayOf("Official","Homebrew","All Sources","Favourites"),options.source){i->setSource(i);refresh(false)}
            ui.multiOptionSection(panel,"Team","All Teams",CharactersUi.TEAMS,CharactersUi.TEAM_LABELS,options.teams){refresh(false)}
            if(picking||state.tab==0)ui.multiOptionSection(panel,"Edition","All Editions",CharactersUi.EDITIONS,CharactersUi.EDITION_LABELS,options.editions){refresh(false)}
            val done=row()
            weight(done,action("Reset","rotate-cw",false,reset),touch(),6)
            weight(done,action("Done","check",true,Runnable{a.dismissUserSheet()}),touch(),6)
            add(l,done,-2,8)
        }
    }
    fun browseWikiMenu(){
        a.openBottom("Homebrew Wiki",460){l->
            add(l,text("Use the Homebrew Wiki for more filters, then import the characters you want.",12,MainActivity.MUTED,false),-2,4)
            val links=row()
            weight(links,action("All characters","external-link",true,Runnable{a.openSite(HomebrewCatalog.WIKI+"all-characters")}),touch(),4)
            weight(links,action("Creators","users",false,Runnable{a.openSite(HomebrewCatalog.WIKI+"creators")}),touch(),4)
            add(l,links,-2,6)
            val more=row()
            weight(more,action("Tags","tag",false,Runnable{a.openSite(HomebrewCatalog.WIKI+"tags")}),touch(),4)
            weight(more,action("Scripts","book-open",false,Runnable{a.openSite(HomebrewCatalog.WIKI+"script")}),touch(),4)
            add(l,more,-2,5)
            for(i in CharactersUi.TEAMS.indices step 2){
                val rr=row()
                for(j in i until minOf(i+2,CharactersUi.TEAMS.size)){
                    val team=CharactersUi.TEAMS[j]
                    weight(rr,action(CharactersUi.TEAM_LABELS[j],null,false,Runnable{a.openSite(HomebrewCatalog.WIKI+"team?t="+team)}),touch(),4)
                }
                add(l,rr,-2,4)
            }
        }
    }
    fun sort(){
        ui.hideKeyboard(search);val pop=ExpressiveChoices.Floating(a,order,dp(262),"Character Order")
        val group=action("Group · "+CharactersUi.GROUPS[options.grouping],"refresh-cw",false,Runnable{})
        group.contentDescription="Group By: "+CharactersUi.GROUPS[options.grouping]+", tap to cycle"
        group.setOnClickListener{
            options.grouping=ExpressiveChoices.next(options.grouping,CharactersUi.GROUPS.size)
            group.text="Group · "+CharactersUi.GROUPS[options.grouping]
            group.contentDescription="Group By: "+CharactersUi.GROUPS[options.grouping]+", tap to cycle";refresh(false)
        }
        group.background=CornerSurface.concentric(group.background)
        pop.body.addView(group,LinearLayout.LayoutParams(-1,touch()));pop.divider()
        val heading=text("Sort By",12,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER}
        pop.body.addView(heading,LinearLayout.LayoutParams(-1,-2))
        ExpressiveChoices.floatingOptions(pop,CharactersUi.ORDERS,null,options.order){i->options.order=i;refresh(false)}
        pop.show()
    }
}

internal object GlossaryQuery {
    fun sourceMatches(ui:CharactersUi,options:CharactersUi.CatalogState,picking:Boolean,favourites:Set<String>,role:GrimoireData.Role):Boolean =
        when(options.source){
            3->role.id in favourites&&(picking||ui.isHomebrew(role)==(ui.state.tab==1))
            2->true
            1->ui.isHomebrew(role)
            0->!ui.isHomebrew(role)
            else->false
        }
    fun select(ui:CharactersUi,options:CharactersUi.CatalogState,picking:Boolean,favourites:Set<String>):ArrayList<GrimoireData.Role>{
        // Tokenize once (legacy Java used String.split per candidate). Java's
        // ASCII whitespace and trim contract are retained by the source helper.
        val q=CharactersUi.fold(options.query)
        val terms=if(q.isEmpty())emptyList()else q.split(Regex("\\s+"))
        val result=ArrayList<GrimoireData.Role>()
        for(i in ui.all.indices){
            val r=ui.all[i]
            if(!sourceMatches(ui,options,picking,favourites,r)||picking&&r.id !in ui.playableIds||r.team !in options.teams||ui.roleEdition(r) !in options.editions)continue
            if(terms.any{it !in ui.searchText[i]})continue
            result.add(r)
        }
        val alphabetical=compareBy<GrimoireData.Role>{CharactersUi.fold(it.name)}
        val byTeam=compareBy<GrimoireData.Role>{CharactersUi.rank(it.team,CharactersUi.TEAMS)}
        val byEdition=compareBy<GrimoireData.Role>{CharactersUi.rank(ui.roleEdition(it),CharactersUi.EDITIONS)}
        var ordered=when(options.order){1->alphabetical.reversed();2->byTeam.then(alphabetical);3->byEdition.then(alphabetical);else->alphabetical}
        ordered=when(options.grouping){0->byTeam.then(ordered);1->byEdition.then(ordered);else->ordered}
        result.sortWith(ordered);return result
    }
}

/** Virtual native row adapter. Binding is public-data-only and uses the same
 * CharacterViewer recycling path from the preceding tested slice. */
internal open class GlossaryCatalogueAdapter(
    @JvmField val ui:CharactersUi,
    @JvmField val catalog:CharactersUi.Catalog
):BaseAdapter(){
    @JvmField val entries=ArrayList<CharactersUi.Entry>()
    @JvmField var roleCount=0
    private val a=ui.a
    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun columns():Int {
        val width=if(AdaptiveWindow.of(a).widthDp>=600&&!catalog.picking)
            AdaptiveCataloguePane.width(catalog.host,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28))
        else a.resources.displayMetrics.widthPixels-dp(28)
        return catalog.viewer.columns(maxOf(dp(180),width),true)
    }
    fun featureSaved(i:Int):Boolean{
        val path=URI.create(CharactersUi.FEATURES[i][3]).path
        return ui.importedById.values.any{try{URI.create(it.sourceUrl()).path==path}catch(_:RuntimeException){false}}
    }
    fun replace(roles:List<GrimoireData.Role>){
        entries.clear();roleCount=roles.size
        if(roles.isEmpty()){
            entries.add(CharactersUi.Entry(if(catalog.options.source==1&&ui.importedById.isEmpty())"No saved homebrew characters. Open Discover to browse the catalogue." else "No characters match"))
            notifyDataSetChanged();return
        }
        var group:String?=null;val batch=ArrayList<GrimoireData.Role>()
        for(r in roles){
            val g=when(catalog.options.grouping){0->CharactersUi.teamLabel(r.team);1->CharactersUi.editionLabel(ui.roleEdition(r));else->""}
            if(g!=group){flush(batch);group=g;if(g.isNotEmpty())entries.add(CharactersUi.Entry(g))}
            if(g.isEmpty()||"${catalog.options.grouping}:$g" !in catalog.options.collapsedGroups)batch.add(r)
        }
        flush(batch);notifyDataSetChanged()
    }
    fun flush(batch:ArrayList<GrimoireData.Role>){
        val cols=columns()
        for(i in batch.indices step cols)entries.add(CharactersUi.Entry(batch.subList(i,minOf(batch.size,i+cols))))
        batch.clear()
    }
    override fun getCount()=entries.size
    override fun getItem(i:Int):Any=entries[i]
    override fun getItemId(i:Int)=i.toLong()
    override fun getViewTypeCount()=3
    override fun getItemViewType(pos:Int)=when{entries[pos].header?.startsWith("FEATURE:")==true->2;entries[pos].header!=null->0;else->1}
    override fun areAllItemsEnabled()=false
    override fun isEnabled(pos:Int)=entries[pos].header.let{it==null||!it.startsWith("No ")}
    override fun getView(pos:Int,convert:View?,parent:ViewGroup):View{
        val entry=entries[pos]
        val header=entry.header
        if(header!=null)return if(header.startsWith("FEATURE:"))feature(header.substring(8).toInt())else heading(header,convert)
        val cols=columns()
        val line=(convert as? CharactersUi.CatalogRow)?.takeIf{it.columns==cols&&it.mode==catalog.viewer.mode&&it.zoom==catalog.viewer.zoom}
            ?:ui.CatalogRow(cols,catalog.viewer.mode,catalog.viewer.zoom)
        for(i in 0 until cols){
            if(i>=entry.roles.size){
                line.cells[i]?.let{if(line.getChildAt(i)!==line.blanks[i])catalog.viewer.recycleBare(it)}
                line.place(i,line.blanks[i]);continue
            }
            val r=entry.roles[i]
            val reference=Runnable{ui.detailRole(r){catalog.refresh(true)}}
            val action=if(catalog.picking)Runnable{catalog.toggle(r)} else reference
            val selected=catalog.picking&&ui.model.contains(r.id)
            val homebrew=ui.isHomebrew(r)
            val display=r.name+(if(homebrew)" · Homebrew" else "")+(if(catalog.picking&&selected)" ✓" else "")
            val description=r.name+", "+CharactersUi.teamLabel(r.team)+(if(homebrew)", Homebrew" else "")+
                if(catalog.picking){if(selected)", selected, remove" else ", add"}else if(catalog.viewer.abilities)", "+r.ability else ""
            val card=line.cells[i]?:catalog.viewer.card(r,true,action,if(catalog.picking)reference else null,catalog.viewer.abilities).also{line.cells[i]=it}
            catalog.viewer.rebindBare(card,r,action,if(catalog.picking)reference else null,catalog.viewer.abilities,display,if(catalog.picking)selected else null,description)
            line.place(i,card.view)
            if(!catalog.picking)ui.pane?.let{pane->
                val key="role:"+r.id
                val alias=ui.importedById[r.id]?.let{try{"article:"+URI.create(it.sourceUrl()).path}catch(_:RuntimeException){""}}?:""
                pane.register(key,alias,card.view);pane.restore(key){ui.detailRole(r){catalog.refresh(true)}}
            }
        }
        return line
    }
    private fun heading(header:String,convert:View?):View{
        if(header.startsWith("No ")){
            val empty=convert as? TextView?:ui.text("",14f,MainActivity.MUTED,false)
            empty.text=header;empty.setPadding(dp(2),dp(10),dp(2),dp(8));empty.layoutParams=AbsListView.LayoutParams(-1,-2);return empty
        }
        val h=convert as? ScriptTools.SectionHeading?:ScriptTools.SectionHeading(a)
        h.bind(header,ui.groupGlyph(header),"",MainActivity.GOLD)
        val key="${catalog.options.grouping}:$header"
        val collapsed=key in catalog.options.collapsedGroups
        h.count.visibility=View.VISIBLE
        h.count.contentDescription=null
        IconGlyph.apply(h.count,if(collapsed)"chevron-right" else "chevron-down",MainActivity.MUTED,18,false)
        h.contentDescription=(if(collapsed) "Expand " else "Collapse ")+header
        h.isFocusable=true;h.minimumHeight=touch()
        h.setPadding(dp(2),dp(5),dp(2),dp(5));h.layoutParams=AbsListView.LayoutParams(-1,-2)
        h.setOnClickListener{
            catalog.options.first=catalog.list.firstVisiblePosition
            catalog.options.offset=(catalog.list.getChildAt(0)?.top?:catalog.list.paddingTop)-catalog.list.paddingTop
            if(!catalog.options.collapsedGroups.add(key))catalog.options.collapsedGroups.remove(key)
            catalog.refresh(true)
        }
        return h
    }
    // Kept for existing feature rows; directory discovery remains the normal
    // route. No implicit role imports or public-to-private state conversion.
    private fun feature(index:Int):View{
        val item=CharactersUi.FEATURES[index]
        val panel=ui.row().apply{setPadding(dp(7),dp(6),dp(7),dp(6));background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f)}
        val copy=ui.column();ui.add(copy,ui.text(item[0],15f,MainActivity.GOLD,true),-2,0)
        ui.add(copy,ui.text(item[1]+" · "+CharactersUi.teamLabel(CharactersUi.FEATURE_TEAMS[index]),12f,MainActivity.MUTED,false),-2,2)
        panel.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
        val see=ui.icon("external-link","Open "+item[0]+" on Homebrew Wiki"){a.openSite(item[3])}
        panel.addView(see,LinearLayout.LayoutParams(touch(),touch()))
        if(item[4]=="import"){
            val save=ui.icon("bookmark","Save "+item[0]+" with icon"){}
            save.setOnClickListener{
                save.isEnabled=false;save.contentDescription="Importing "+item[0]
                ui.homebrew.fetchCharacter(item[3]).thenCompose(ui.homebrew::withArt).whenComplete{r,error->a.runOnUiThread{
                    if(!catalog.host.isAttachedToWindow)return@runOnUiThread
                    if(error==null&&r!=null){a.toast(ui.importSummary(r));ui.reloadCatalogue();catalog.refresh(false)}
                    else{save.isEnabled=true;save.contentDescription="Save "+item[0]+" with icon";a.toast("Public export unavailable")}
                }}
            }
            panel.addView(save,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(4)})
        }
        panel.layoutParams=AbsListView.LayoutParams(-1,-2);return panel
    }
}

/** Public catalogue row presentation data, separate from the native view pool. */
internal open class GlossaryEntry{
    @JvmField val header:String?
    @JvmField val first:GrimoireData.Role?
    @JvmField val second:GrimoireData.Role?
    @JvmField val roles:List<GrimoireData.Role>
    constructor(h:String){header=h;first=null;second=null;roles=emptyList()}
    constructor(values:List<GrimoireData.Role>){header=null;roles=ArrayList(values);first=roles[0];second=roles.getOrNull(1)}
}
internal open class GlossaryRow(
    private val owner:CharactersUi,
    @JvmField val columns:Int,
    @JvmField val mode:Int,
    @JvmField val zoom:Int
):LinearLayout(owner.a){
    @JvmField val cells=arrayOfNulls<CharacterViewer.Card>(columns)
    @JvmField val blanks=Array(columns){View(owner.a)}
    init{
        orientation=HORIZONTAL;gravity=Gravity.TOP;setPadding(0,0,0,owner.dp(5f))
        layoutParams=AbsListView.LayoutParams(-1,-2)
        for(i in 0 until columns)addView(blanks[i],cellParams(i))
    }
    fun cellParams(index:Int)=LinearLayout.LayoutParams(0,-2,1f).apply{if(index>0)leftMargin=owner.dp(5f)}
    fun place(index:Int,child:View){if(getChildAt(index)===child)return;removeViewAt(index);addView(child,index,cellParams(index))}
}
