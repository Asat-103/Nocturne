package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONArray
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * Native collection and script directory. Browse cards are read-only source
 * summaries; only the explicitly opened card requests its export. UI state,
 * selected reference, artwork, and cancellation are session-local.
 */
internal class HomebrewBrowseUi(
    @JvmField val a:MainActivity,@JvmField val characters:CharactersUi?,parent:LinearLayout,
    @JvmField val kind:HomebrewBrowseIndex.Kind,@JvmField val session:Session,
    @JvmField val onScroll:IntConsumer?,@JvmField val loader:Loader
) {
    fun interface Loader {@Throws(Exception::class) fun load(kind:HomebrewBrowseIndex.Kind):List<HomebrewBrowseIndex.Card>}
    class Session {
        @JvmField var rows:List<HomebrewBrowseIndex.Card>?=null
        @JvmField val filter=HomebrewBrowseIndex.Filter()
        @JvmField var page=1
        @JvmField var scrollY=0
        @JvmField var selectedSource=""
        @JvmField var selectedScript:JSONArray?=null
        @JvmField var selectedCollection:HomebrewCatalog.Preview?=null
        internal fun restart(){page=1;scrollY=0}
    }
    companion object {
        @JvmField val SCRIPTS=WeakHashMap<MainActivity,Session>()
        private val io=Executors.newFixedThreadPool(2){r->Thread(r,"Nocturne-homebrew-browse").apply{isDaemon=true}}
        @JvmStatic fun saveAdaptiveState(a:MainActivity,out:Bundle){
            val s=SCRIPTS[a]?:return
            out.putBundle("nocturne.catalogue.homebrewscripts",Bundle().apply{
                putString("query",s.filter.query);putBoolean("curated",s.filter.curated);putInt("scroll",s.scrollY)
                putInt("sort",s.filter.sort);putInt("size",s.filter.size);putInt("page",s.page)
            })
        }
        @JvmStatic fun restoreAdaptiveState(a:MainActivity,input:Bundle){
            val b=input.getBundle("nocturne.catalogue.homebrewscripts")?:return
            val s=SCRIPTS.getOrPut(a){Session().apply{filter.curated=false}}
            s.filter.query=b.getString("query","")
            s.filter.curated=b.getBoolean("curated",false)
            s.scrollY=maxOf(0,b.getInt("scroll",0));s.filter.sort=b.getInt("sort")
            s.filter.size=b.getInt("size").coerceIn(0,3)
            s.page=maxOf(1,b.getInt("page",1))
        }
        @JvmStatic fun scripts(a:MainActivity,host:LinearLayout){
            val pane=AdaptiveCataloguePane.mount(a,host,"scripts:homebrew","Homebrew script reference")
            val session=SCRIPTS.getOrPut(a){Session().apply{filter.curated=false}}
            HomebrewBrowseUi(a,null,pane?.list?:host,HomebrewBrowseIndex.Kind.SCRIPTS,session,a::scriptsScrollOffset)
        }
    }

    constructor(a:MainActivity,chars:CharactersUi?,parent:LinearLayout,kind:HomebrewBrowseIndex.Kind,session:Session,onScroll:IntConsumer?):
        this(a,chars,parent,kind,session,onScroll,Loader{HomebrewBrowseIndex.fetch(it)})

    @JvmField val art=HomebrewArtCache.Page(HomebrewArtCache.get(a))
    @JvmField val root=a.vertical()
    @JvmField val cards=a.vertical()
    @JvmField val scroll=HeroScrollView.catalogue(a,onScroll!=null,characters!=null)
    @JvmField val main=Handler(Looper.getMainLooper())
    @JvmField var compact=false
    @JvmField var filtered:List<HomebrewBrowseIndex.Card> = emptyList()
    @JvmField var request:Future<*>?=null
    @JvmField var generation=0
    @JvmField var loading=false
    @JvmField var restoringPosition=false
    lateinit var count:TextView
    lateinit var sort:TextView
    private var viewButton:TextView?=null
    private var offlinePanel:OfflineCatalogueState?=null
    lateinit var refresh:TextView
    lateinit var previous:TextView
    lateinit var next:TextView
    lateinit var pages:TextView
    lateinit var query:EditText

    init {
        parent.addView(root,LinearLayout.LayoutParams(-1,0,1f))
        mountToolbar(parent)
        count=a.text("Loading…",12f,MainActivity.MUTED,false).apply{setSingleLine(true);ellipsize=TextUtils.TruncateAt.END}
        a.add(root,count,-1,-2,3)
        mountContent()
        compact=(ScriptTools.shortLandscape(a)||AdaptiveCataloguePane.tablet(a))&&AdaptiveCataloguePane.width(parent,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28))>=3*touch()+dp(188)
        mountPaginationAndSearch()
        root.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){art.activate();if(session.rows==null)load(false)else render(false)}
            override fun onViewDetachedFromWindow(v:View){generation++;request?.cancel(true);loading=false;art.detach()}
        })
        paint()
        if(root.isAttachedToWindow)art.activate()
        if(session.rows!=null)render(false)else {
            setPageEnabled(false,false,false)
            if(root.isAttachedToWindow)load(false)
        }
    }
    private fun dp(n:Int)=a.dp(n.toFloat())
    fun touch()=ScriptTools.touch(a)
    fun addIcon(p:LinearLayout,v:View){
        p.addView(v,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(4)})
    }
    private fun mountToolbar(parent:LinearLayout){
        val width=AdaptiveCataloguePane.width(parent,a,maxOf(0,AdaptiveWindow.of(a).contentWidthPx()-dp(28)))
        val spacious=width>=Math.round(440*a.resources.displayMetrics.density)
        val controlWidth=maxOf(touch(),Math.round(120*a.resources.displayMetrics.density))
        val toolbar=a.row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(3),0,dp(3))}
        if(kind==HomebrewBrowseIndex.Kind.SCRIPTS){
            val size=a.pill("All sizes",false){}
            val sizes=arrayOf("All sizes","Teensy","Standard","Large")
            session.filter.size=session.filter.size.coerceIn(0,sizes.lastIndex)
            size.setOnClickListener{
                ExpressiveChoices.chooseFloating(a,size,"Script size",sizes,null,session.filter.size){i->
                    session.filter.size=i;size.text=sizes[i];changed()
                }
            }
            size.text=sizes[session.filter.size];a.fitLine(size,10f,13f)
            val p=if(spacious)LinearLayout.LayoutParams(controlWidth,touch())else LinearLayout.LayoutParams(0,touch(),1f)
            p.leftMargin=dp(4);toolbar.addView(size,p)
        }
        toolbar.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
        if(kind==HomebrewBrowseIndex.Kind.SCRIPTS){
            val button=a.vectorButton("layout-grid","Script view"){
                a.data.exploreView=ExpressiveChoices.next(a.data.exploreView,3)
                a.data.save();paint();render(false)
            }
            viewButton=button;addIcon(toolbar,button)
        }
        sort=a.vectorButton("material:sort_by_alpha","Sort Directory",::sortPopup);addIcon(toolbar,sort)
        refresh=a.vectorButton("refresh-cw","Refresh Homebrew directory"){load(true)};addIcon(toolbar,refresh)
        a.add(root,toolbar,-1,-2,3)
    }
    private fun mountContent(){
        scroll.isFillViewport=false;scroll.clipToPadding=false;scroll.isVerticalScrollBarEnabled=false
        scroll.addView(cards,android.widget.FrameLayout.LayoutParams(-1,-2))
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        scroll.setOnScrollChangeListener { _,_,y,_,_->
            if(!restoringPosition)session.scrollY=maxOf(0,y)
            onScroll?.accept(y)
        }
    }
    private fun mountPaginationAndSearch(){
        val pager=a.row()
        previous=a.vectorButton("chevron-left","Previous directory page"){gotoPage(session.page-1)}
        next=a.vectorButton("chevron-right","Next directory page"){gotoPage(session.page+1)}
        pages=a.pill("Page 1 / 1",false,::jump)
        pager.addView(previous,LinearLayout.LayoutParams(touch(),touch()))
        pager.addView(pages,LinearLayout.LayoutParams(0,touch(),1f).apply{setMargins(dp(4),0,dp(4),0)})
        pager.addView(next,LinearLayout.LayoutParams(touch(),touch()))
        if(!compact){if(AdaptiveCataloguePane.tablet(a))AdaptiveCataloguePane.controlRow(a,root,pager,288,4)else a.add(root,pager,-1,-2,4)}
        query=ScriptTools.field(a,if(kind==HomebrewBrowseIndex.Kind.COLLECTIONS)"Search collections" else "Search Homebrew Scripts").apply{
            setSingleLine(true);setText(session.filter.query)
            if(AdaptiveCataloguePane.tablet(a)){setCompoundDrawables(IconGlyph.drawable(a,"search",MainActivity.MUTED,19),null,null,null);compoundDrawablePadding=dp(7)}
        }
        a.watch(query){q->session.filter.query=q;changed()}
        val field=ScriptTools.clearableField(a,query)
        if(compact){
            val combined=a.row()
            combined.addView(field,LinearLayout.LayoutParams(0,touch(),1f))
            combined.addView(pager,LinearLayout.LayoutParams(3*touch()+dp(38),touch()).apply{leftMargin=dp(5)})
            if(AdaptiveCataloguePane.tablet(a))AdaptiveCataloguePane.controlRow(a,root,combined,560,4)else a.add(root,combined,-1,-2,4)
        }else if(AdaptiveCataloguePane.tablet(a)){val holder=a.vertical();holder.addView(field,LinearLayout.LayoutParams(-1,touch()));AdaptiveCataloguePane.controlRow(a,root,holder,560,4)}else root.addView(field,LinearLayout.LayoutParams(-1,touch()))
    }
    private fun setPageEnabled(prev:Boolean,following:Boolean,jump:Boolean){
        previous.isEnabled=prev;next.isEnabled=following;pages.isEnabled=jump
    }

    fun sortLabels()=if(kind==HomebrewBrowseIndex.Kind.COLLECTIONS)
        arrayOf("Name A–Z","Name Z–A","Source Order")else arrayOf("Name A–Z","Name Z–A","Newest","Most Characters")
    fun sortPopup(){
        val glyphs=if(kind==HomebrewBrowseIndex.Kind.COLLECTIONS)
            arrayOf("material:sort_by_alpha","material:sort_by_alpha","list")
            else arrayOf("material:sort_by_alpha","material:sort_by_alpha","material:arrow_downward","users")
        CatalogueSortPopup.show(a,sort,"Sort Directory",arrayOf("Curata","All"),if(session.filter.curated)0 else 1,
            {i->session.filter.curated=i==0;changed()},sortLabels(),glyphs,session.filter.sort,
            {i->session.filter.sort=i;changed()})
    }
    fun paint(){
        viewButton?.let{button->
            val mode=a.data.exploreView.coerceIn(0,2)
            IconGlyph.apply(button,arrayOf("layout-grid","list","image")[mode],MainActivity.TEXT,21,false)
            button.contentDescription="Script view: "+arrayOf("Two-column cards","Horizontal rows","Logo gallery")[mode]+", tap to cycle"
        }
        val options=sortLabels()
        session.filter.sort=session.filter.sort.coerceIn(0,options.lastIndex)
        sort.contentDescription="Sort Directory: "+(if(session.filter.curated)"Curata" else "All")+", "+options[session.filter.sort]
    }
    fun load(explicit:Boolean){
        if(!a.data.homebrewDiscovery||loading&&!explicit)return
        request?.cancel(true);val ticket=++generation
        if(ScriptTools.definitelyOffline(a)){
            loading=false;refresh.isEnabled=true
            if(session.rows==null){
                if(offlinePanel==null)offlinePanel=OfflineCatalogueState(a,root,Runnable{load(true)},Runnable{
                    if(characters!=null){characters.state.homebrewTab=2;characters.renderMode()}
                    else{a.scriptsSaved=true;a.scriptsHomebrew=false;a.showHome()}
                },if(characters!=null)"Open Saved Characters" else "Open Saved Scripts")
                offlinePanel?.show()
            }else {offlinePanel?.hide();count.text="Offline · Cached for this session";art.retry(false)}
            return
        }
        offlinePanel?.hide()
        loading=true;refresh.isEnabled=false;count.text="Loading botchomebrew.wiki…"
        request=io.submit{
            val result=try{loader.load(kind)}catch(_:Exception){null}
            main.post{
                if(ticket!=generation||!root.isAttachedToWindow||!a.data.homebrewDiscovery)return@post
                loading=false;refresh.isEnabled=true
                if(result==null){
                    if(session.rows==null)empty("Directory unavailable · Refresh to retry")
                    else count.text="Refresh unavailable · cached for this session"
                    return@post
                }
                session.rows=result
                if(explicit)session.page=1
                render(explicit)
            }
        }
    }
    fun empty(s:String){
        count.text=s;cards.removeAllViews()
        val message=a.text(s,16f,MainActivity.MUTED,false).apply{
            gravity=Gravity.CENTER;setPadding(dp(8),dp(30),dp(8),dp(30))
        }
        a.add(cards,message,-1,-2,5);setPageEnabled(false,false,false)
    }
    fun changed(){session.restart();render(true)}
    fun gotoPage(p:Int){session.page=p.coerceIn(1,HomebrewBrowseIndex.pages(filtered.size));render(true)}
    fun jump(){
        val n=HomebrewBrowseIndex.pages(filtered.size)
        if(n<=1)return
        a.openBottom("Jump to page",250){l->
            val bar=SliderStyle.create(a).apply{max=n-1;progress=session.page-1}
            val value=a.text("Page ${session.page} / $n",14f,MainActivity.GOLD,true)
            a.add(l,value,-1,-2,4)
            bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(b:SeekBar,p:Int,u:Boolean){value.text="Page ${p+1} / $n"}
                override fun onStartTrackingTouch(b:SeekBar){}
                override fun onStopTrackingTouch(b:SeekBar){}
            })
            a.add(l,bar,-1,48,4)
            a.add(l,a.pill("Go to page",true){a.dismissUserSheet();gotoPage(bar.progress+1)},-1,48,4)
        }
    }

    fun render(top:Boolean){
        paint();val all=session.rows?:return
        filtered=HomebrewBrowseIndex.select(all,session.filter)
        val n=HomebrewBrowseIndex.pages(filtered.size)
        session.page=session.page.coerceIn(1,n)
        val rows=HomebrewBrowseIndex.page(filtered,session.page)
        count.text=if(ScriptTools.definitelyOffline(a))"Offline · Cached for this session" else String.format(Locale.getDefault(),"botchomebrew.wiki · %,d of %,d",filtered.size,all.size)
        setPageEnabled((session.page>1),(session.page<n),(n>1))
        pages.text=if(compact)"${session.page} / $n" else "Page ${session.page} / $n"
        if(compact){pages.setSingleLine(true);pages.contentDescription="Jump to page ${session.page} of $n"}
        val restore=if(top)0 else session.scrollY
        restoringPosition=true;cards.removeAllViews()
        art.pageKeys(if(kind==HomebrewBrowseIndex.Kind.COLLECTIONS)rows.map{it.art}else emptyList(),!ScriptTools.definitelyOffline(a))
        val cols=scriptColumns()
        for(start in rows.indices step cols){
            if(cols==1){card(rows[start],start,rows.size,cards);continue}
            val line=a.row().apply{gravity=Gravity.TOP}
            for(i in start until minOf(start+cols,rows.size))card(rows[i],i,rows.size,line)
            repeat(cols-minOf(cols,rows.size-start)){line.addView(View(a),LinearLayout.LayoutParams(0,1,1f))}
            a.add(cards,line,-1,-2,5)
        }
        if(rows.isEmpty())empty("No results match these filters")
        if(top){session.scrollY=0;scroll.scrollTo(0,0)}
        else scroll.post{scroll.scrollTo(0,restore)}
        scroll.post{restoringPosition=false}
    }

    private fun channel()=if(kind==HomebrewBrowseIndex.Kind.SCRIPTS)"scripts:homebrew" else "glossary:collections"
    private fun scriptColumns():Int{
        if(kind!=HomebrewBrowseIndex.Kind.SCRIPTS||a.data.exploreView!=0)return 1
        val px=AdaptiveCataloguePane.width(root,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28))
        val width=Math.round(px*100f/maxOf(1,dp(100)))
        return when(width){in 810..Int.MAX_VALUE->4;in 570..809->3;else->2}
    }
    fun card(c:HomebrewBrowseIndex.Card,index:Int,pageCount:Int,parent:LinearLayout=cards){
        val row=ScriptTools.SavedCatalogueRow(a).apply{
            inlineList=AdaptiveCataloguePane.of(root)!=null
            gravity=Gravity.CENTER_VERTICAL;setPadding(dp(7),dp(6),dp(7),dp(6))
            background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f)
        }
        val script=c.kind==HomebrewBrowseIndex.Kind.SCRIPTS
        val mode=if(script)a.data.exploreView else 1
        val vertical=script&&mode!=1
        if(vertical){row.orientation=LinearLayout.VERTICAL;row.gravity=Gravity.TOP}
        if(c.kind==HomebrewBrowseIndex.Kind.SCRIPTS){
            val logo=AsyncCatalogueLogo(a,c.name,false,Color.red(MainActivity.BG)>160,a.data.reduceMotion,index)
            logo.prewarmPage(pageCount);logo.setVisibilityAnchor(row);logo.useReadablePlaceholder()
            val width=AdaptiveCataloguePane.width(root,a,AdaptiveWindow.of(a).contentWidthPx()-dp(28))
            val logical=Math.round(width*100f/maxOf(1,dp(100)))
            val logoHeight=if(mode==0)(logical/scriptColumns()-16).coerceIn(74,132) else (logical/3).coerceIn(94,180)
            row.addView(logo,if(vertical)LinearLayout.LayoutParams(-1,dp(logoHeight))else LinearLayout.LayoutParams(dp(88),dp(76)))
        }else{
            val preview=HomebrewArtCache.Preview(a);row.addView(preview,LinearLayout.LayoutParams(dp(66),dp(66)));art.bind(preview,c.art)
        }
        val copy=a.vertical()
        val name=a.text(c.name,15f,MainActivity.GOLD,true).apply{maxLines=2}
        a.add(copy,name,-1,-2,0)
        val type=if(c.kind==HomebrewBrowseIndex.Kind.SCRIPTS)"${c.characters.size} characters" else "Collection"
        val meta=type+(if(c.curata)" · Curata" else "")+(if(c.author.isEmpty())"" else " · "+c.author)
        val line=a.text(meta,11f,MainActivity.MUTED,false).apply{maxLines=2};a.add(copy,line,-1,-2,3)
        if(c.description.isNotEmpty()&&mode==1){
            val d=a.text(c.description,12f,MainActivity.TEXT,false).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END}
            a.add(copy,d,-1,-2,3)
        }
        if(vertical){
            name.maxLines=if(mode==0)2 else 1
            name.ellipsize=TextUtils.TruncateAt.END
            line.maxLines=1;line.ellipsize=TextUtils.TruncateAt.END
            row.addView(copy,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(5)})
        }else{
            row.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(6)})
            if(!row.inlineList)addIcon(row,a.vectorButton("external-link","View "+c.name+" on source website"){a.openSite(c.page)})
        }
        row.contentDescription="Open "+c.name+", "+meta;row.isFocusable=true;row.setOnClickListener{open(c)}
        a.pressFeedback(row)
        if(parent===cards)a.add(cards,row,-1,-2,5)
        else parent.addView(row,LinearLayout.LayoutParams(0,-1,1f).apply{if(index%scriptColumns()>0)leftMargin=dp(7)})
        val pane=AdaptiveCataloguePane.of(root);val key="browse:"+c.id
        if(pane!=null){pane.register(key,row);pane.restore(key){open(c)}}
        else AdaptiveCataloguePane.restoreCompact(a,row,channel(),key){open(c)}
    }

    fun open(c:HomebrewBrowseIndex.Card){
        if(!a.data.homebrewDiscovery)return
        val pane=AdaptiveCataloguePane.of(root);val key="browse:"+c.id;val channel=channel()
        val ticket=AdaptiveCataloguePane.compactTicket(a,channel,key)
        val builder=Consumer<LinearLayout>{l->
            var handoff=false
            if(pane==null)l.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){}
                override fun onViewDetachedFromWindow(v:View){if(!handoff)AdaptiveCataloguePane.closeCompact(a,channel,key,ticket)}
            })
            val status=a.text("Loading export…",14f,MainActivity.MUTED,false)
            a.add(l,status,-1,-2,4);a.add(l,a.pill("Open source website",false){a.openSite(c.page)},-1,48,6)
            val store=HomebrewCatalog(a.data)
            // Replacement must be synchronous. Animated dismissal leaves the loading
            // sheet as the active parent until its animation completes; opening
            // detail in that interval resurrects the obsolete loading sheet.
            val closeForHandoff={if(pane==null){handoff=true;a.closeSheet()}}
            l.post{
                if(c.kind==HomebrewBrowseIndex.Kind.COLLECTIONS)fetchCollection(c,l,status,store,pane,key,closeForHandoff)
                else fetchScript(c,l,status,store,pane,key,closeForHandoff)
            }
        }
        if(pane!=null)pane.page(key,c.name,builder)
        else a.openBottom(c.name,290,builder)
    }
    private fun fetchCollection(c:HomebrewBrowseIndex.Card,l:LinearLayout,status:TextView,store:HomebrewCatalog,
                                pane:AdaptiveCataloguePane?,key:String,closeForHandoff:()->Unit){
        val cached=session.selectedCollection
        val request=if(session.selectedSource==c.page&&cached!=null)CompletableFuture.completedFuture(cached)
            else store.previewPublicExport(c.page)
        request.whenComplete{preview,error->a.runOnUiThread{
            if(!l.isAttachedToWindow)return@runOnUiThread
            if(error!=null||preview==null){status.text="Export unavailable · Open the source page";return@runOnUiThread}
            session.selectedSource=c.page;session.selectedCollection=preview;session.selectedScript=null
            val ui=characters?:CharactersUi(a)
            closeForHandoff()
            ui.showExportPreview(preview,{ui.reloadCatalogue()},pane,key,c.name)
        }}
    }
    private fun fetchScript(c:HomebrewBrowseIndex.Card,l:LinearLayout,status:TextView,store:HomebrewCatalog,
                            pane:AdaptiveCataloguePane?,key:String,closeForHandoff:()->Unit){
        val cached=session.selectedScript
        val request=if(session.selectedSource==c.page&&cached!=null)CompletableFuture.completedFuture(cached)
            else store.fetchSelectedScript(c.page)
        request.whenComplete{script,error->a.runOnUiThread{
            if(!l.isAttachedToWindow)return@runOnUiThread
            if(error!=null||script==null){status.text="Script export unavailable · Open the source page";return@runOnUiThread}
            try{
                session.selectedSource=c.page;session.selectedScript=script;session.selectedCollection=null
                val normalized=a.data.normalizePublic(script)
                val m=GrimoireData.meta(normalized)
                if(c.description.isNotEmpty()&&m.optString("notes").isEmpty())GrimoireData.put(m,"notes",c.description)
                if(m.optString("author").isEmpty()&&c.author.isNotEmpty())GrimoireData.put(m,"author",c.author)
                closeForHandoff()
                ScriptTools.detail(a,a.data,ScriptTools.localItem(a.data,normalized),normalized,"",
                    a::useCatalogueScript,a::savePublicScript,{},null,pane,key)
            }catch(_:RuntimeException){status.text="This script has unsupported or incomplete character definitions."}
        }}
    }
}

