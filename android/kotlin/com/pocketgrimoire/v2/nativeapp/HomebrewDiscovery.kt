package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.net.URI
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Session-only native Homebrew directory. The public summary is not a role
 * definition: only an explicitly requested export can enter the offline store.
 * The controller shares query, pagination, scroll and artwork infrastructure. */
internal class HomebrewDiscovery(
    @JvmField val ui:CharactersUi,parent:LinearLayout,
    @JvmField val session:Session,@JvmField val loader:Loader,cache:HomebrewArtCache
) {
    fun interface Loader {@Throws(Exception::class) fun load():HomebrewIndex.Directory}
    class Session {
        @JvmField var directory:HomebrewIndex.Directory?=null
        @JvmField val filter=HomebrewIndex.Filter()
        @JvmField var page=1
        @JvmField var first=0
        @JvmField var top=0
        @JvmField var grid=false
        @JvmField val saving:MutableSet<String> = HashSet()
        internal fun resetPosition(){first=0;top=0}
        internal fun restart(){page=1;resetPosition()}
    }

    companion object {
        private val indexIO=Executors.newSingleThreadExecutor{r->Thread(r,"Nocturne-homebrew-index").apply{isDaemon=true}}
        private val scopes=arrayOf("Curata","All","Partial")
        private val sortGlyphs=arrayOf("users","material:arrow_downward","material:arrow_upward","material:sort_by_alpha","material:sort_by_alpha","list","list")
        @JvmStatic fun articleKey(c:HomebrewIndex.Card)="article:"+URI.create(c.page).path
    }

    constructor(ui:CharactersUi,parent:LinearLayout,state:Session):
        this(ui,parent,state,Loader{HomebrewIndex.fetchWithUsage()})
    constructor(ui:CharactersUi,parent:LinearLayout,state:Session,loader:Loader):
        this(ui,parent,state,loader,HomebrewArtCache.get(ui.a))

    @JvmField val a=ui.a
    @JvmField val host=ui.column()
    @JvmField val art=HomebrewArtCache.Page(cache)
    @JvmField val handler=Handler(Looper.getMainLooper())
    @JvmField var request:Future<*>?=null
    @JvmField var generation=0
    @JvmField var loading=false
    @JvmField var filtered:List<HomebrewIndex.Card> = emptyList()
    @JvmField var pageRows:List<HomebrewIndex.Card> = emptyList()
    @JvmField var compact=(ScriptTools.shortLandscape(a)||AdaptiveCataloguePane.tablet(a))&&AdaptiveCataloguePane.width(parent,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28))>=3*ui.touch()+dp(188)
    @JvmField var restoringPosition=false

    lateinit var list:ListView
    lateinit var count:TextView
    lateinit var prev:TextView
    lateinit var next:TextView
    lateinit var pageButton:TextView
    lateinit var sort:TextView
    lateinit var filter:TextView
    lateinit var refresh:TextView
    lateinit var viewMode:TextView
    lateinit var search:EditText
    lateinit var adapter:PageAdapter
    private var artworkEpoch=0
    private var offlinePanel:OfflineCatalogueState?=null
    private val positionObserver=ViewTreeObserver.OnPreDrawListener{capturePosition();true}

    init {
        parent.addView(host,LinearLayout.LayoutParams(-1,0,1f))
        mountToolbar()
        count=ui.text("Homebrew Wiki · Loading…",12f,MainActivity.MUTED,false).apply{
            setSingleLine(true);ellipsize=TextUtils.TruncateAt.END
        }
        ui.add(host,count,-2,3)
        mountList()
        mountPaginationAndSearch()
        host.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:View){
                art.activate()
                if(session.directory==null)load(false)else render(false)
            }
            override fun onViewDetachedFromWindow(v:View){
                capturePosition();generation++;request?.cancel(true);loading=false;art.detach()
            }
        })
        paintToolbar()
        if(host.isAttachedToWindow)art.activate()
        if(session.directory!=null)render(false)else {
            setPageEnabled(false,false,false)
            if(host.isAttachedToWindow)load(false)
        }
    }

    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun controls(margin:Int=0)=LinearLayout.LayoutParams(ui.touch(),ui.touch()).apply{leftMargin=dp(margin)}

    private fun mountToolbar() {
        val toolbar=ui.row().apply{setPadding(0,dp(3),0,dp(3))}
        val group=ui.row().apply{
            background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f)
            setPadding(dp(3),dp(3),dp(3),dp(3))
        }
        viewMode=ui.icon(if(session.grid)"layout-grid" else "list","Homebrew view"){
            session.grid=!session.grid
            paintToolbar();(list as CharactersUi.CatalogueList).resetMotionMetrics()
            adapter.notifyDataSetChanged();session.resetPosition();list.setSelection(0)
        }
        group.addView(viewMode,controls())
        sort=ui.icon("sort-relevance","Sort Homebrew",::sortPopup)
        group.addView(sort,controls(3))
        toolbar.addView(group,LinearLayout.LayoutParams(-2,-2))

        filter=ui.icon("filter-funnel","Homebrew filters",::filters)
        toolbar.addView(filter,controls(5))
        refresh=ui.icon("refresh-cw","Refresh Homebrew Wiki"){load(true)}
        toolbar.addView(refresh,controls(5))
        toolbar.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
        val importButton=ui.icon("file-up","Import Homebrew export"){
            ui.showHomebrewImport{ui.reloadCatalogue();adapter.notifyDataSetChanged()}
        }
        toolbar.addView(importButton,controls());ui.add(host,toolbar,-2,3)
    }

    private fun mountList() {
        list=CharactersUi.CatalogueList(ui).apply {
            divider=null;dividerHeight=dp(4);isVerticalScrollBarEnabled=false
            selector=ColorDrawable(Color.TRANSPARENT)
        }
        adapter=PageAdapter()
        list.adapter=adapter
        host.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        list.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(v:AbsListView,state:Int){}
            override fun onScroll(v:AbsListView,first:Int,visible:Int,total:Int){
                val child=v.getChildAt(0)
                val top=child?.top?:0
                if(total>0)capturePosition()
                ui.catalogueScrollOffset(v,first,top)
            }
        })
        // ListView can lay out a new visible anchor without emitting onScroll
        // (programmatic restoration, viewport reflow and some native adapters).
        // Capture the actual laid-out row; this costs O(1) only when visible.
        list.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){v.viewTreeObserver.addOnPreDrawListener(positionObserver)}
            override fun onViewDetachedFromWindow(v:View){
                capturePosition()
                if(v.viewTreeObserver.isAlive)v.viewTreeObserver.removeOnPreDrawListener(positionObserver)
            }
        })
        if(list.isAttachedToWindow)list.viewTreeObserver.addOnPreDrawListener(positionObserver)
    }
    private fun capturePosition(){
        if(restoringPosition||!::list.isInitialized||pageRows.isEmpty())return
        val child=list.getChildAt(0)?:return
        if(list.count>0){
            session.first=list.firstVisiblePosition
            session.top=child.top
        }
    }

    private fun mountPaginationAndSearch() {
        val pager=ui.row()
        prev=ui.icon("chevron-left","Previous Homebrew page"){gotoPage(session.page-1)}
        next=ui.icon("chevron-right","Next Homebrew page"){gotoPage(session.page+1)}
        pageButton=ui.action("Page 1 / 1","ellipsis",false,::jump)
        pager.addView(prev,controls())
        pager.addView(pageButton,LinearLayout.LayoutParams(0,ui.touch(),1f).apply{leftMargin=dp(4);rightMargin=dp(4)})
        pager.addView(next,controls())
        if(!compact){if(AdaptiveCataloguePane.tablet(a))AdaptiveCataloguePane.controlRow(a,host,pager,288,3)else ui.add(host,pager,ui.touch(),3)}
        search=ui.field("Search Homebrew",session.filter.search){q->session.filter.search=q;changed()}.apply{
            contentDescription="Search names, abilities, creators or tags"
            setSingleLine(true);background=a.bg(MainActivity.PANEL,MainActivity.GOLD,10f)
            if(AdaptiveCataloguePane.tablet(a)){setCompoundDrawables(IconGlyph.drawable(a,"search",MainActivity.MUTED,19),null,null,null);compoundDrawablePadding=dp(7)}
        }
        val field=ScriptTools.clearableField(a,search)
        if(compact){
            val combined=ui.row()
            combined.addView(field,LinearLayout.LayoutParams(0,ui.touch(),1f))
            combined.addView(pager,LinearLayout.LayoutParams(3*ui.touch()+dp(38),ui.touch()).apply{leftMargin=dp(5)})
            if(AdaptiveCataloguePane.tablet(a))AdaptiveCataloguePane.controlRow(a,host,combined,560,3)else ui.add(host,combined,ui.touch(),3)
        }else if(AdaptiveCataloguePane.tablet(a)){val holder=ui.column();holder.addView(field,LinearLayout.LayoutParams(-1,ui.touch()));AdaptiveCataloguePane.controlRow(a,host,holder,560,4)}else ui.add(host,field,ui.touch(),4)
    }

    private fun setPageEnabled(previous:Boolean,following:Boolean,jump:Boolean){
        prev.isEnabled=previous;next.isEnabled=following;pageButton.isEnabled=jump
    }

    /** Cancel stale work when a directory refresh or host transition replaces it. */
    fun load(explicit:Boolean){
        if(loading&&!explicit)return
        request?.cancel(true)
        val ticket=++generation
        if(ScriptTools.definitelyOffline(a)){
            loading=false;refresh.isEnabled=true
            if(session.directory==null){
                pageRows=emptyList();setPageEnabled(false,false,false);adapter.notifyDataSetChanged()
                if(offlinePanel==null)offlinePanel=OfflineCatalogueState(a,host,Runnable{load(true)},Runnable{
                    ui.state.homebrewTab=2;ui.renderMode()
                },"Open Saved Characters")
                offlinePanel?.show()
            }else{offlinePanel?.hide();count.text="Offline · Cached for this session";art.retry(false)}
            return
        }
        offlinePanel?.hide()
        if(explicit)art.retry(true)
        loading=true;count.text="Homebrew Wiki · Loading…";refresh.isEnabled=false
        request=indexIO.submit{
            val found=try { loader.load() }catch(_:Exception){null}
            handler.post{
                if(ticket!=generation||!host.isAttachedToWindow)return@post
                loading=false;refresh.isEnabled=true
                if(found==null){
                    count.text=if(session.directory==null)"Homebrew Wiki unavailable · Retry" else "Cached for this session · Refresh unavailable"
                    adapter.notifyDataSetChanged();return@post
                }
                session.directory=found
                if(explicit)session.page=1
                render(explicit)
            }
        }
    }
    fun changed(){session.restart();render(true)}
    fun sortPopup(){
        CatalogueSortPopup.show(a,sort,"Sort Homebrew",scopes,session.filter.status,
            {x->session.filter.status=x;changed()},sortLabels(),sortGlyphs,session.filter.sort,
            {x->session.filter.sort=x;changed()})
    }
    fun gotoPage(n:Int){
        if(session.directory==null)return
        session.page=n.coerceIn(1,HomebrewIndex.pages(filtered.size));renderPage(true)
    }
    fun sortLabels()=HomebrewIndex.SORTS.clone().apply {
        if(session.directory?.usageAvailable!=true)this[0]="A–Z (no counts)"
    }
    fun paintToolbar(){
        if(::viewMode.isInitialized){
            viewMode.contentDescription=if(session.grid)"Homebrew view: Two columns, switch to list" else "Homebrew view: List, switch to two columns"
            IconGlyph.apply(viewMode,if(session.grid)"layout-grid" else "list",MainActivity.TEXT,22,false)
        }
        if(::sort.isInitialized){
            // Clamp corrupt transient selection safely instead of crashing in an accessibility description.
            session.filter.status=session.filter.status.coerceIn(0,scopes.lastIndex)
            session.filter.sort=session.filter.sort.coerceIn(0,HomebrewIndex.SORTS.lastIndex)
            sort.contentDescription="Sort Homebrew: "+scopes[session.filter.status]+", "+sortLabels()[session.filter.sort]
            IconGlyph.apply(sort,"sort-relevance",MainActivity.TEXT,21,false)
        }
        if(::filter.isInitialized){
            val f=session.filter
            val n=(if(f.teams.size==HomebrewIndex.TEAMS.size)0 else 1)+f.tags.size+
                (if(f.creator.isEmpty())0 else 1)+(if(f.collection.isEmpty())0 else 1)
            filter.contentDescription="Homebrew filters"+if(n==0)"" else ", $n active"
            IconGlyph.apply(filter,"filter-funnel",if(n==0)MainActivity.TEXT else MainActivity.GOLD,21,false)
        }
    }
    fun render(top:Boolean){
        paintToolbar()
        val directory=session.directory
        if(directory==null){adapter.notifyDataSetChanged();return}
        filtered=HomebrewIndex.select(directory,session.filter)
        renderPage(top)
    }
    fun renderPage(top:Boolean){
        val directory=session.directory?:return
        val total=HomebrewIndex.pages(filtered.size)
        session.page=session.page.coerceIn(1,total)
        pageRows=HomebrewIndex.page(filtered,session.page)
        artworkEpoch++
        art.page(pageRows,!ScriptTools.definitelyOffline(a))
        count.text=if(ScriptTools.definitelyOffline(a))"Offline · Cached for this session" else String.format(Locale.getDefault(),"Homebrew Wiki · %,d of %,d",filtered.size,directory.cards.size)
        setPageEnabled((session.page > 1),(session.page < total),(total > 1))
        pageButton.text=if(compact)"${session.page} / $total" else "Page ${session.page} / $total"
        if(compact){
            pageButton.setCompoundDrawables(null,null,null,null);pageButton.setSingleLine(true)
            pageButton.contentDescription="Jump to page ${session.page} of $total"
        }else IconGlyph.apply(pageButton,"ellipsis",MainActivity.TEXT,16,true)
        restoreListPosition(top)
        restoreSelectedDetail()
    }
    private fun restoreListPosition(top:Boolean){
        val first=if(top)0 else session.first;val offset=if(top)0 else session.top
        restoringPosition=true
        (list as CharactersUi.CatalogueList).resetMotionMetrics()
        adapter.notifyDataSetChanged()
        if(top){session.resetPosition();list.setSelection(0)}
        else if(adapter.count>0)list.setSelectionFromTop(minOf(first,adapter.count-1),offset)
        list.post{restoringPosition=false}
    }
    private fun restoreSelectedDetail(){
        val pane=AdaptiveCataloguePane.of(host)
        for(c in pageRows){
            val key=articleKey(c)
            if(pane!=null&&pane.selected(key))pane.restore(key){detail(c)}
            else if(pane==null&&key==AdaptiveCataloguePane.remembered(a,"glossary:discover"))
                AdaptiveCataloguePane.restoreCompact(a,list,"glossary:discover",key){detail(c)}
        }
    }

    fun jump(){
        val total=HomebrewIndex.pages(filtered.size)
        if(total<=1)return
        a.openBottom("Jump to page",300){l->
            val input=ui.field("Page 1–$total",session.page.toString()){}.apply{inputType=InputType.TYPE_CLASS_NUMBER}
            ui.add(l,input,ui.touch(),6)
            val slider=SliderStyle.create(a).apply{
                max=total-1;progress=session.page-1;contentDescription="Homebrew page number"
                setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                    override fun onProgressChanged(s:SeekBar,v:Int,user:Boolean){if(user)input.setText((v+1).toString())}
                    override fun onStartTrackingTouch(s:SeekBar){}
                    override fun onStopTrackingTouch(s:SeekBar){}
                })
            }
            ui.add(l,slider,ui.touch(),4)
            ui.add(l,ui.action("Go to page","check",true){
                val n=input.text.toString().toIntOrNull()
                if(n==null||n !in 1..total)input.error="Enter 1–$total"
                else {a.dismissUserSheet();gotoPage(n)}
            },ui.touch(),5)
        }
    }
    fun filters(){
        ui.hideKeyboard(search)
        a.openBottom("Homebrew filters",650){l->
            val scroll=PanelScrollbars.create(a);val page=ui.column()
            scroll.addView(page);l.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            val f=session.filter
            ui.multiOptionSection(page,"Team","All teams",CharactersUi.TEAMS,CharactersUi.TEAM_LABELS,f.teams,::changed)
            ui.add(page,ui.section("Creator or collection","users"),-2,5)
            ui.add(page,ui.field("Creator",f.creator){x->f.creator=x;changed()},ui.touch(),3)
            ui.add(page,ui.field("Collection or script",f.collection){x->f.collection=x;changed()},ui.touch(),3)
            session.directory?.let{directory->
                ui.add(page,ui.section("Tags (all selected)","tag"),-2,6)
                val tags=ui.column()
                for(i in directory.tags.indices step 2){
                    val row=ui.row()
                    for(j in i until minOf(i+2,directory.tags.size)){
                        val name=directory.tags[j]
                        val b=ui.action(name,null,name in f.tags,Runnable{}).apply{
                            contentDescription=name+if(name in f.tags)", selected" else ""
                            setOnClickListener{
                                val selected=!f.tags.remove(name)
                                if(selected)f.tags.add(name)
                                background=a.bg(if(selected)MainActivity.GOLD else MainActivity.PANEL,if(selected)0 else MainActivity.LINE,10f)
                                setTextColor(if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT)
                                contentDescription=name+if(selected)", selected" else ""
                                changed()
                            }
                        }
                        ui.weight(row,b,ui.touch(),4)
                    }
                    ui.add(tags,row,-2,4)
                }
                ui.add(page,tags,-2,3)
            }
            val footer=ui.row()
            ui.weight(footer,ui.action("Reset","rotate-cw",false){
                f.teams.clear();f.teams.addAll(HomebrewIndex.TEAMS);f.tags.clear();f.creator="";f.collection=""
                changed();a.dismissUserSheet()
            },ui.touch(),4)
            ui.weight(footer,ui.action("Done","check",true,a::dismissUserSheet),ui.touch(),4)
            ui.add(l,footer,ui.touch(),5)
        }
    }

    fun saved(card:HomebrewIndex.Card):Boolean{
        val path=URI.create(card.page).path
        return ui.importedById.values.any{entry->try{path==URI.create(entry.sourceUrl()).path}catch(_:RuntimeException){false}}
    }
    fun save(c:HomebrewIndex.Card){
        if(saved(c)||!session.saving.add(c.page))return
        adapter.notifyDataSetChanged()
        ui.homebrew.fetchArticle(c.page).thenCompose{article->ui.homebrew.saveArticle(article)}
            .whenComplete{result,error->a.runOnUiThread{
                session.saving.remove(c.page)
                if(!host.isAttachedToWindow)return@runOnUiThread
                if(error!=null||result==null)a.toast("Character export unavailable")
                else {
                    ui.reloadCatalogue()
                    a.toast(when {
                        result.errors().isNotEmpty()->"Character saved; some content isn't available offline."
                        result.imported().isNotEmpty()->"Homebrew character saved offline"
                        result.duplicates().isEmpty()->"Character ID conflict"
                        else->"Already saved"
                    })
                }
                adapter.notifyDataSetChanged()
            }}
    }
    fun pageColumns():Int{
        if(!session.grid)return 1
        val w=AdaptiveWindow.of(a)
        val width=if(w.widthDp>=600)AdaptiveCataloguePane.width(host,a,w.contentWidthPx()-dp(28))else 0
        return if(width>=dp(570))3 else 2
    }
    fun detail(c:HomebrewIndex.Card){
        HomebrewArticleUi(ui).open(c,art){ui.reloadCatalogue();if(host.isAttachedToWindow)adapter.notifyDataSetChanged()}
    }

    /** Reusable visible-row pool. Public summary objects never cross into the
     * offline role store; recycling changes only view bindings. */
    private inner class DirectoryRow(val cols:Int,val grid:Boolean):LinearLayout(a){
        val cells=arrayOfNulls<DirectoryCard>(cols)
        val blanks=Array(cols){View(a)}
        init {orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;for(i in 0 until cols)addView(blanks[i],params(i))}
        fun params(i:Int)=LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)leftMargin=dp(5)}
        fun place(i:Int,child:View){if(getChildAt(i)===child)return;removeViewAt(i);addView(child,i,params(i))}
    }
    inner class PageAdapter:BaseAdapter(){
        override fun getCount()=if(pageRows.isEmpty())1 else (pageRows.size+pageColumns()-1)/pageColumns()
        override fun getItem(p:Int):Any=p
        override fun getItemId(p:Int)=p.toLong()
        override fun getViewTypeCount()=2
        override fun getItemViewType(pos:Int)=if(pageRows.isEmpty())0 else 1
        override fun getView(pos:Int,old:View?,parent:ViewGroup):View {
            if(pageRows.isEmpty()){
                val message=when{
                    loading->"Loading characters…"
                    session.directory!=null->"No characters match these filters"
                    ScriptTools.definitelyOffline(a)->"Offline · Saved characters are available"
                    else->"Refresh to load Homebrew Wiki"
                }
                return (old as? TextView ?: ui.text(message,15f,MainActivity.MUTED,false).apply {
                    gravity=Gravity.CENTER;setPadding(dp(8),dp(30),dp(8),dp(30))
                }).also {if(it.text.toString()!=message)it.text=message}
            }
            val cols=pageColumns()
            val row=(old as? DirectoryRow)?.takeIf{it.cols==cols&&it.grid==session.grid}?:DirectoryRow(cols,session.grid)
            for(col in 0 until cols){
                val i=pos*cols+col
                if(i>=pageRows.size){row.cells[col]?.recycle();row.place(col,row.blanks[col]);continue}
                val card=row.cells[col]?:DirectoryCard(session.grid).also{row.cells[col]=it}
                card.bind(pageRows[i]);row.place(col,card)
            }
            return row
        }
    }

    private inner class CardSkeleton:View(a){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas:Canvas){
            val p=dp(8).toFloat();val w=width.toFloat();val h=height.toFloat();val r=dp(5).toFloat()
            paint.color=MainActivity.LINE
            val icon=if(session.grid)minOf(dp(54).toFloat(),w-p*2)else dp(42).toFloat()
            val left=if(session.grid)(w-icon)/2 else p
            val top=if(session.grid)p else maxOf(p,(h-icon)/2)
            canvas.drawRoundRect(left,top,left+icon,top+icon,r,r,paint)
            val x=if(session.grid)p else left+icon+p
            val y=if(session.grid)minOf(h-36,top+icon+p)else maxOf(p,h*.21f)
            val right=w-p-dp(45)
            if(right>x){
                canvas.drawRoundRect(x,y,right,y+dp(10),r,r,paint)
                canvas.drawRoundRect(x,y+dp(19),x+(right-x)*.66f,y+dp(27),r,r,paint)
            }
        }
    }

    fun card(c:HomebrewIndex.Card):View = DirectoryCard(session.grid).also{it.bind(c)}

    /** Stable row subtree with a generation-scoped reveal. The cache already
     * verifies preview.url on delivery; this further prevents an old timeout
     * or state callback revealing a different role's recycled row. */
    private inner class DirectoryCard(val grid:Boolean):FrameLayout(a){
        val surface=if(grid)ui.column()else ui.row()
        val image=HomebrewArtCache.Preview(a)
        val name=ui.text("",14f,MainActivity.GOLD,true).apply{maxLines=2}
        val meta=ui.text("",11f,MainActivity.MUTED,false).apply{maxLines=2}
        val ability=ui.text("",12f,MainActivity.TEXT,false).apply{maxLines=if(grid)5 else 3;ellipsize=TextUtils.TruncateAt.END}
        private var bound:HomebrewIndex.Card?=null
        private var ticket=0
        private var boundArtworkEpoch=-1
        private var release:Runnable?=null
        val mark=ui.icon("bookmark","Save character"){bound?.let{save(it)}}
        val skeleton=CardSkeleton().apply{
            background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;isClickable=true
        }
        init{
            surface.setPadding(dp(8),dp(7),dp(8),dp(7))
            surface.background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f)
            surface.gravity=Gravity.CENTER_VERTICAL
            val size=dp(if(grid)62 else 50)
            surface.addView(image,LinearLayout.LayoutParams(size,size).apply{gravity=Gravity.CENTER})
            val copy=ui.column()
            ui.add(copy,name,-2,0);ui.add(copy,meta,-2,2);ui.add(copy,ability,-2,3)
            if(grid)surface.addView(copy,LinearLayout.LayoutParams(-1,-2))
            else surface.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(7)})
            surface.addView(mark,controls().apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL})
            surface.setOnClickListener{bound?.let{detail(it)}};surface.isFocusable=true;a.pressFeedback(surface)
            addView(surface,FrameLayout.LayoutParams(-1,-2));addView(skeleton,FrameLayout.LayoutParams(-1,-1))
        }
        private fun cancelReveal(){
            ticket++;release?.let{removeCallbacks(it)};release=null
            image.onState(null);surface.animate().cancel()
        }
        fun recycle(){cancelReveal();bound=null;boundArtworkEpoch=-1;image.url="";image.pending()}
        fun bind(c:HomebrewIndex.Card){
            val prior=bound
            bound=c
            val roleChanged=prior?.page!=c.page||prior?.thumb!=c.thumb
            name.text=TravellerInk.text(c.name,c.team,android.graphics.Color.red(MainActivity.BG)>160)
            name.setTextColor(when(c.team){"loric"->TravellerInk.loricColor();"demon","minion"->0xffef9d9f.toInt();else->MainActivity.GOLD})
            val category=when{c.curata->" · Curata";c.partial->" · Partial";else->""}
            val creator=if(c.creator.isEmpty())"" else " · "+c.creator
            val metadata=CharactersUi.teamLabel(c.team)+category+creator
            if(meta.text.toString()!=metadata)meta.text=metadata
            if(ability.text.toString()!=c.ability)ability.text=c.ability
            val saved=saved(c);val busy=c.page in session.saving
            IconGlyph.apply(mark,if(saved)"bookmark-check" else "bookmark",MainActivity.TEXT,22,false)
            mark.contentDescription=when{saved->c.name+" saved";busy->"Saving "+c.name;else->"Save "+c.name}
            mark.isEnabled=!saved&&!busy
            surface.contentDescription="View "+c.name+", "+CharactersUi.teamLabel(c.team)
            if(roleChanged||boundArtworkEpoch!=artworkEpoch&&image.state!="ready"){
                cancelReveal();val epoch=ticket
                skeleton.visibility=View.VISIBLE;surface.alpha=0f
                surface.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                art.bind(image,c.thumb)
                val reveal=Runnable{
                    if(ticket!=epoch)return@Runnable
                    release?.let{removeCallbacks(it)};release=null;image.onState(null)
                    skeleton.visibility=View.GONE
                    surface.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;surface.alpha=1f
                    if(!a.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()){
                        surface.alpha=.15f;surface.animate().alpha(1f).setDuration(130).start()
                    }
                }
                release=reveal
                if(image.state=="pending"&&c.thumb.isNotEmpty()){
                    image.onState{if(image.state!="pending")reveal.run()}
                    postDelayed(reveal,2600)
                }else reveal.run()
            }
            boundArtworkEpoch=artworkEpoch
            AdaptiveCataloguePane.of(host)?.register(articleKey(c),this)
        }
    }

}

