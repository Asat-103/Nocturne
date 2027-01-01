package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.IO
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CATALOGUE_CACHE
import com.pocketgrimoire.v2.nativeapp.ScriptTools.recentInlineExplorer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.ORIGIN
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CARD_PAD
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CARD_GAP
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CARD_ROW_GAP
import com.pocketgrimoire.v2.nativeapp.ScriptTools.definitelyOffline
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dp
import com.pocketgrimoire.v2.nativeapp.ScriptTools.touch
import com.pocketgrimoire.v2.nativeapp.ScriptTools.space
import com.pocketgrimoire.v2.nativeapp.ScriptTools.logoHeightForWidth
import com.pocketgrimoire.v2.nativeapp.ScriptTools.footerHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.animateSheetIn
import com.pocketgrimoire.v2.nativeapp.ScriptTools.t
import com.pocketgrimoire.v2.nativeapp.ScriptTools.button
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.watchText
import com.pocketgrimoire.v2.nativeapp.ScriptTools.clearableField
import com.pocketgrimoire.v2.nativeapp.ScriptTools.titleHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.cardHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.ScriptCard
import com.pocketgrimoire.v2.nativeapp.ScriptTools.catalogueScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialEdition
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sameOfficial
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.styleSave
import com.pocketgrimoire.v2.nativeapp.ScriptTools.localItem
import com.pocketgrimoire.v2.nativeapp.ScriptTools.column
import com.pocketgrimoire.v2.nativeapp.ScriptTools.row
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sectionHeading
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.pair
import com.pocketgrimoire.v2.nativeapp.ScriptTools.field
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dragHandle
import com.pocketgrimoire.v2.nativeapp.ScriptTools.bindSheetGesture
import com.pocketgrimoire.v2.nativeapp.ScriptTools.Toggle
import com.pocketgrimoire.v2.nativeapp.ScriptTools.enc
import com.pocketgrimoire.v2.nativeapp.ScriptTools.get
import com.pocketgrimoire.v2.nativeapp.ScriptTools.toast
import com.pocketgrimoire.v2.nativeapp.ScriptTools.open
import com.pocketgrimoire.v2.nativeapp.ScriptTools.Window
import com.pocketgrimoire.v2.nativeapp.ScriptTools.ExplorerState
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CatalogueLoader
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detail
import com.pocketgrimoire.v2.nativeapp.ScriptTools.meta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.roleLines

/** Discover catalogue controller. Owns query generation, bounded public HTTP,
 * cancellation, page state and stable viewport-prioritized native card bindings.
 * A fresh network response never discards an unchanged cached row.
 */
internal open class NativeCatalogueExplorer(
    private val a:Activity,
    private val data:GrimoireData,
    private val use:Consumer<JSONArray>,
    private val save:Consumer<JSONArray>,
    private val host:LinearLayout?,
    private val importAction:Runnable?,
    suppliedLoader:CatalogueLoader?
){
    private val loader=suppliedLoader?:CatalogueLoader(::downloadCatalogue)
    private val disk=if(suppliedLoader==null)ScriptCatalogueDiskCache(a)else null
    @JvmField var authorPage:String?=null
    private var w:Window?=null
    private lateinit var body:LinearLayout
    private lateinit var search:EditText
    private lateinit var author:EditText
    private lateinit var include:EditText
    private lateinit var exclude:EditText
    private lateinit var mono:Toggle
    private lateinit var homebrew:Toggle
    private lateinit var filters:LinearLayout
    private lateinit var results:LinearLayout
    private lateinit var defaults:LinearLayout
    private lateinit var catalogueScroll:ScrollView
    private lateinit var prev:Button
    private lateinit var next:Button
    private lateinit var filterButton:Button
    private lateinit var status:TextView
    private lateinit var pageText:TextView
    private var offlinePanel:LinearLayout?=null
    private lateinit var layoutButton:TextView
    private lateinit var sortButton:TextView
    private lateinit var pageNumbers:LinearLayout
    private var totalPages=1
    private var layoutEpoch=0
    private var bindEpoch=0
    private var displayed:List<JSONObject> = emptyList()
    private var generation=0
    private var page=1
    private var typeIndex=0
    private var sortIndex=data.exploreSort
    private var previousUrl:String?=null
    private var nextUrl:String?=null
    private var query=""
    private var currentUrl=""
    private var committed:ExplorerState?=null
    private var restoreOnStart:ExplorerState?=null
    private var requestedScroll=0
    private var touchedDuringLoad=false
    private val ui=Handler(Looper.getMainLooper())
    private val scheduledSearch=Runnable(::runSearch)
    private var pendingRequest:Future<*>?=null
    private val sortLabels=arrayOf("Best match","Most voted","Newest","Oldest")
    private val sortIcons=arrayOf("sort-relevance","material:trending_up","material:arrow_downward","material:arrow_upward")

    fun active():Boolean=w?.d?.isShowing?: (::body.isInitialized&&body.isAttachedToWindow)
    fun start(){
        restoreOnStart=if(host==null||authorPage!=null)null else recentInlineExplorer
        restoreOnStart?.let{typeIndex=it.type;sortIndex=data.exploreSort}
        if(host==null){
            val window=Window(a,authorPage?:"botcscripts.com");w=window;window.root.removeView(window.scroll)
            body=column(a);body.setPadding(dp(a,12f),dp(a,6f),dp(a,12f),dp(a,8f));window.root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        }else body=host
        val typeSelector=AnimatedSegments(a,arrayOf("All","Full","Teensy"),null,typeIndex){i->typeIndex=i;scheduleSearch()}
        val touch=touch(a);val physical=Math.round(a.resources.configuration.screenWidthDp*a.resources.displayMetrics.density)
        var available=physical-dp(a,if(host==null)36f else 28f)
        if(a is MainActivity&&AdaptiveWindow.of(a).widthDp>=600)available=AdaptiveCataloguePane.width(body,a,if(host==null)a.adaptiveDialogWidthPx()-dp(a,24f) else AdaptiveWindow.of(a).contentWidthPx()-dp(a,28f))
        val pane=AdaptiveCataloguePane.of(host)
        val adaptive=pane!=null||(host==null&&a is MainActivity&&AdaptiveWindow.of(a).widthDp>=600)
        val oneLine=available>=6*touch+dp(a,32f)
        val tablet=a is MainActivity&&AdaptiveCataloguePane.tablet(a)
        val toolbar=row(a);toolbar.gravity=Gravity.END or Gravity.CENTER_VERTICAL;toolbar.setPadding(0,dp(a,3f),0,dp(a,3f))
        val grouped=row(a);grouped.setPadding(dp(a,2f),dp(a,2f),dp(a,2f),dp(a,2f));grouped.background=shape(a,MainActivity.SURFACE,MainActivity.LINE,12)
        layoutButton=iconAction(a,"layout-grid","Script view"){chooseLayout(ExpressiveChoices.next(data.exploreView,3))} as TextView
        grouped.addView(layoutButton,LinearLayout.LayoutParams(touch,touch));styleLayouts(false)
        sortButton=iconAction(a,"sort-relevance","Sort scripts"){
            ExpressiveChoices.chooseFloating(a,sortButton,"Sort scripts",sortLabels,sortIcons,sortIndex){j->sortIndex=j;data.exploreSort=sortIndex;data.save();paintSort();scheduleSearch()}
        } as TextView
        grouped.addView(sortButton,LinearLayout.LayoutParams(touch,touch).apply{leftMargin=space(a,3f)});paintSort()
        if(oneLine){
            if(tablet){toolbar.gravity=Gravity.START or Gravity.CENTER_VERTICAL;toolbar.addView(typeSelector,LinearLayout.LayoutParams(minOf(dp(a,216f),available-3*touch-dp(a,22f)),touch).apply{rightMargin=dp(a,6f)});toolbar.addView(View(a),LinearLayout.LayoutParams(0,1,1f))}
            else toolbar.addView(typeSelector,LinearLayout.LayoutParams(0,touch,1f).apply{rightMargin=dp(a,6f)})
        }else if(adaptive){
            val types=arrayOf("All","Full","Teensy")
            val picker=button(a,types[typeIndex],false){}
            picker.contentDescription="Script size: "+types[typeIndex]
            picker.setOnClickListener{ExpressiveChoices.chooseFloating(a,picker,"Script size",types,null,typeIndex){index->typeIndex=index;picker.text=types[index];picker.contentDescription="Script size: "+types[index];scheduleSearch()}}
            toolbar.addView(picker,LinearLayout.LayoutParams(0,touch,1f).apply{rightMargin=dp(a,6f)})
        }else body.addView(typeSelector,LinearLayout.LayoutParams(-1,touch))
        toolbar.addView(grouped,LinearLayout.LayoutParams(-2,-2))
        filterButton=button(a,"Filters",false,::openFilters).apply{setPadding(dp(a,5f),0,dp(a,5f),0);contentDescription="Filters";IconGlyph.apply(this,"filter-funnel",MainActivity.TEXT,20,false)}
        toolbar.addView(filterButton,LinearLayout.LayoutParams(touch,touch).apply{leftMargin=space(a,5f)});add(body,toolbar,4)
        filters=column(a);author=field(a,"Author");include=field(a,"Include characters (IDs)");exclude=field(a,"Exclude characters (IDs)")
        add(filters,author,5);add(filters,sectionHeading(a,"Characters","users","",MainActivity.GOLD),12);add(filters,include,6);add(filters,exclude,6)
        add(filters,sectionHeading(a,"Script rules","sliders-horizontal","",MainActivity.GOLD),12)
        mono=Toggle(a,"Single Demon");homebrew=Toggle(a,"Include hybrid / homebrew")
        add(filters,mono.view,5);if(data.homebrewDiscovery)add(filters,homebrew.view,5)else homebrew.state=false
        catalogueScroll=HeroScrollView.catalogue(a,host!=null,false);PanelScrollbars.style(catalogueScroll);catalogueScroll.isFillViewport=false;catalogueScroll.clipToPadding=false
        val content=column(a);content.setPadding(0,dp(a,5f),0,dp(a,10f));catalogueScroll.addView(content,FrameLayout.LayoutParams(-1,-2));body.addView(catalogueScroll,LinearLayout.LayoutParams(-1,0,1f))
        val searchRow=row(a);searchRow.setPadding(0,space(a,4f),0,space(a,4f))
        search=field(a,if(adaptive)"Scripts / @Author" else "Search for Scripts or @Author").apply{minHeight=0;minimumHeight=0;setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(a,13f).toFloat());setPadding(dp(a,10f),dp(a,5f),dp(a,10f),dp(a,5f));gravity=Gravity.CENTER_VERTICAL;background=shape(a,MainActivity.PANEL,MainActivity.GOLD,12)}
        search.setCompoundDrawables(IconGlyph.drawable(a,"search",MainActivity.MUTED,19),null,null,null)
        search.compoundDrawablePadding=dp(a,7f)
        search.contentDescription="Search for Scripts or @Author"
        searchRow.addView(clearableField(a,search),LinearLayout.LayoutParams(0,touch,1f))
        val importButton=button(a,"Import",false){
            if(importAction!=null)importAction.run()else if(a is MainActivity)a.importScriptMenu{}
        }.apply{
            contentDescription="Import script";setSingleLine(true);setPadding(dp(a,4f),0,dp(a,4f),0)
            IconGlyph.apply(this,"file-up",MainActivity.TEXT,17,true)
            setAutoSizeTextTypeUniformWithConfiguration(maxOf(1,dp(a,9f)),maxOf(dp(a,9f)+1,dp(a,13f)),1,TypedValue.COMPLEX_UNIT_PX)
        }
        val importWidth=maxOf(touch,minOf(dp(a,if(adaptive)86f else 104f),available/3))
        searchRow.addView(importButton,LinearLayout.LayoutParams(importWidth,touch).apply{leftMargin=space(a,6f)});
        if(tablet&&a is MainActivity)AdaptiveCataloguePane.controlRow(a,body,searchRow,560,4)else add(body,searchRow,5)
        search.setOnEditorActionListener{_,_,_->(a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken,0);runSearch();true}
        catalogueScroll.setOnTouchListener{_,event->if(event.actionMasked==MotionEvent.ACTION_DOWN||event.actionMasked==MotionEvent.ACTION_MOVE)touchedDuringLoad=true;false}
        catalogueScroll.setOnScrollChangeListener{_,_,y,_,_->scheduleVisibleBinding();releaseReadyRows();if(a is MainActivity&&host!=null)a.scriptsScrollOffset(y)}
        restoreOnStart?.let{search.setText(it.search);author.setText(it.author);include.setText(it.include);exclude.setText(it.exclude);mono.state=it.mono;homebrew.state=data.homebrewDiscovery&&it.homebrew;mono.refresh();homebrew.refresh()}
        defaults=column(a);add(content,defaults,5)
        status=t(a,"",12,MainActivity.MUTED,false).apply{setPadding(dp(a,3f),dp(a,2f),dp(a,3f),0)};add(content,status,2)
        results=column(a);add(content,results,5)
        val nav=row(a);nav.gravity=Gravity.CENTER_VERTICAL
        prev=button(a,"",false){previousUrl?.let{load(it,page-1)}}.apply{contentDescription="Previous page";setPadding(0,0,0,0);IconGlyph.apply(this,"chevron-left",MainActivity.TEXT,20,false)}
        next=button(a,"",false){nextUrl?.let{load(it,page+1)}}.apply{contentDescription="Next page";setPadding(0,0,0,0);IconGlyph.apply(this,"chevron-right",MainActivity.TEXT,20,false)}
        val pageGap=space(a,4f)
        nav.addView(prev,LinearLayout.LayoutParams(touch,touch))
        pageNumbers=row(a);pageNumbers.gravity=Gravity.CENTER
        nav.addView(pageNumbers,LinearLayout.LayoutParams(0,touch,1f).apply{leftMargin=pageGap;rightMargin=pageGap})
        nav.addView(next,LinearLayout.LayoutParams(touch,touch));add(content,nav,10)
        pageNumbers.addOnLayoutChangeListener{_,l,_,r,_,ol,_,or,_->if(r-l!=or-ol)renderPageNumbers()}
        pageText=t(a,"",12,MainActivity.MUTED,false);pageText.gravity=Gravity.CENTER;add(content,pageText,5);renderPageNumbers()
        authorPage?.let{author.setText(it);author.isEnabled=false}
        watchText(search){restoreOnStart=null;scheduleSearch()}
        add(content,button(a,"Visit BotC Scripts",false){open(a,ORIGIN+"/")},10)
        catalogueScroll.addOnLayoutChangeListener{_,l,t,r,b,_,_,_,_->if(r>l&&b>t)scheduleVisibleBinding()}
        val window=w
        if(window!=null)window.onDismiss{stopRequests()}
        else body.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){scheduleVisibleBinding()}
            override fun onViewDetachedFromWindow(v:View){stopRequests()}
        })
        runSearch()
    }
    private fun paintSort(){
        if(!::sortButton.isInitialized)return
        IconGlyph.apply(sortButton,sortIcons[sortIndex],MainActivity.TEXT,20,false);sortButton.contentDescription="Sort scripts: "+sortLabels[sortIndex]
    }
    private fun resetFilters(){
        author.setText(authorPage?:"");include.setText("");exclude.setText("")
        mono.state=false;mono.refresh();homebrew.state=false;homebrew.refresh()
    }
    private fun mountFilters(container:LinearLayout,apply:Runnable){
        val sc=PanelScrollbars.create(a)
        (filters.parent as? ViewGroup)?.removeView(filters)
        sc.addView(filters,FrameLayout.LayoutParams(-1,-2));container.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
        val actions=row(a);pair(actions,button(a,"Reset",false,::resetFilters),button(a,"Apply",true,apply));add(container,actions,8)
    }
    private fun openFilters(){
        if(a is MainActivity){
            a.openBottom("Filters",500){container->mountFilters(container){a.dismissUserSheet();runSearch()}}
            return
        }
        val dialog=Dialog(a);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val panel=column(a);panel.setPadding(dp(a,16f),dp(a,12f),dp(a,16f),dp(a,12f));panel.background=shape(a,MainActivity.SURFACE,MainActivity.LINE,20)
        val handle=dragHandle(a);panel.addView(handle,LinearLayout.LayoutParams(dp(a,60f),dp(a,28f)).apply{gravity=Gravity.CENTER_HORIZONTAL})
        add(panel,t(a,"Filters",20,MainActivity.TEXT,true),0)
        mountFilters(panel){dialog.dismiss();runSearch()}
        dialog.setContentView(panel);dialog.show();animateSheetIn(a,panel)
        dialog.window?.let{win->
            win.setBackgroundDrawableResource(android.R.color.transparent);win.setGravity(Gravity.BOTTOM);win.setLayout(-1,Math.min(dp(a,500f),(a.resources.displayMetrics.heightPixels*.85f).toInt()))
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            if(a is MainActivity){a.applyWindowPrivacy(win);if(AdaptiveWindow.of(a).widthDp>=600)a.positionAdaptiveDialog(dialog,Math.min(dp(a,500f),(AdaptiveWindow.of(a).heightPx*.85f).toInt()))}
        }
        bindSheetGesture(a,dialog,panel,handle)
    }

    fun localType(script:JSONArray):String{
        val known=meta(script).optString("script_type");if(known=="Full"||known=="Teensyville")return known
        val count=roleLines(data,script).count{it.team in listOf("townsfolk","outsider","minion","demon")}
        return if(count>0&&count<=13)"Teensyville" else "Full"
    }
    fun localPass(script:JSONArray):Boolean{
        val m=meta(script);val title=m.optString("name","").lowercase(Locale.ROOT);val q=titleTerm().lowercase(Locale.ROOT);val authorQuery=authorTerm().lowercase(Locale.ROOT)
        if(q.isNotEmpty()&&!title.contains(q)&&!(officialEdition(q)!=null&&officialEdition(q)==officialEdition(title)))return false
        if(authorPage!=null){if(!exactAuthor(m.optString("author",""),authorPage))return false}else if(authorQuery.isNotEmpty()&&!m.optString("author","").lowercase(Locale.ROOT).contains(authorQuery))return false
        if(typeIndex==1&&localType(script)!="Full"||typeIndex==2&&localType(script)!="Teensyville")return false
        if(!homebrew.isChecked())for(i in 0 until script.length()){
            val entry=script.opt(i);val id=GrimoireData.idOf(entry);if(id=="_meta")continue
            val known=data.official[id]?:return false
            if(entry is JSONObject)for(field in arrayOf("name","team","ability","setup","firstNightReminder","otherNightReminder","reminders","remindersGlobal","special"))
                if(entry.has(field)&&java.lang.String.valueOf(entry.opt(field))!=java.lang.String.valueOf(known.raw.opt(field)))return false
        }
        val roles=roleLines(data,script);val ids=roles.mapTo(HashSet()){it.id};val demons=roles.count{it.team=="demon"}
        if(mono.isChecked()&&demons!=1)return false
        for(id in get(include).lowercase(Locale.ROOT).split(",")){if(id.trim().isNotEmpty()&&id.trim() !in ids)return false}
        for(id in get(exclude).lowercase(Locale.ROOT).split(",")){if(id.trim().isNotEmpty()&&id.trim() in ids)return false}
        return true
    }
    private fun renderDefaults(){
        defaults.removeAllViews()
        val main=a as? MainActivity
        val editions=if(main!=null)OfficialContentUpdates.newEditionScripts(data) else emptyList()
        defaults.visibility=if(editions.isEmpty())View.GONE else View.VISIBLE
        if(main!=null&&editions.isNotEmpty()){
            val entry=main.pill("New official editions",false){OfficialContentUpdates.showEditions(main)}
            add(defaults,entry,4)
        }
    }
    fun offlineItems():ArrayList<JSONObject>{
        val list=ArrayList<JSONObject>()
        for(ed in arrayOf("tb","bmr","snv")){val script=officialScript(data,ed);if(localPass(script))list.add(localItem(data,script))}
        for(script in OfficialContentUpdates.newEditionScripts(data))if(localPass(script))list.add(localItem(data,script))
        for(i in 0 until data.library.length()){val script=data.library.optJSONArray(i);if(script!=null&&localPass(script)&&!sameOfficial(data,script,officialEdition(meta(script).optString("name")))&&list.none{GrimoireData.sameScript(it.optJSONArray("content"),script)})list.add(localItem(data,script))}
        when(sortIndex){0->list.sortBy{it.optString("name").lowercase(Locale.ROOT)};1->list.sortByDescending{it.optInt("score")};2->list.sortByDescending{it.optInt("script_id")};else->list.sortBy{it.optInt("script_id")}}
        return list
    }
    private val slots=ArrayList<ScriptCard>()
    private var loading=false
    private var visibleBindScheduled=false
    private var bindAnchor=-1
    private val visibleBinder=Runnable{visibleBindScheduled=false;bindVisible()}
    private fun localLogicalWidth():Int{
        if(a is MainActivity&&AdaptiveWindow.of(a).widthDp>=600){
            val px=AdaptiveCataloguePane.width(body,a,if(host==null)a.adaptiveDialogWidthPx()-dp(a,24f) else AdaptiveWindow.of(a).contentWidthPx()-dp(a,28f))
            return Math.max(180,Math.round(px*100f/Math.max(1,dp(a,100f))))
        }
        return -1
    }
    fun columns():Int=if(data.exploreView!=0)1 else when(val width=localLogicalWidth()){in 810..Int.MAX_VALUE->4;in 570..809->3;else->2}
    private fun plannedLogo():Int{
        val width=localLogicalWidth()
        return if(width<0)0 else {
            val cell=Math.max(100,(width-(columns()-1)*7)/columns())
            val standard=logoHeightForWidth(data.exploreView,cell)
            // Keep card metadata and multiple rows visible; full artwork remains in details.
            if(AdaptiveCataloguePane.of(host)!=null)when(data.exploreView){0->standard.coerceAtMost(108);1->standard.coerceAtMost(76);else->standard.coerceAtMost(160)}else standard.coerceAtMost(if(data.exploreView==0)132 else 200)
        }
    }
    fun slotHeight():Int{
        val logo=plannedLogo()
        return if(logo==0)cardHeight(a,data.exploreView)else dp(a,CARD_PAD.toFloat())*2+dp(a,logo.toFloat())+titleHeight(a,data.exploreView)+dp(a,footerHeight(a).toFloat())+dp(a,CARD_GAP.toFloat())*2
    }
    private fun styleLayouts(@Suppress("UNUSED_PARAMETER") motion:Boolean){
        if(!::layoutButton.isInitialized)return
        IconGlyph.apply(layoutButton,arrayOf("layout-grid","list","image")[data.exploreView],MainActivity.TEXT,21,false)
        layoutButton.contentDescription="Script view: "+arrayOf("Two-column cards","Horizontal rows","Logo gallery")[data.exploreView]+", tap to cycle"
    }
    fun chooseLayout(mode:Int){
        if(mode==data.exploreView||mode<0||mode>2)return
        val oldCols=columns();val oldRow=slotHeight()+dp(a,CARD_ROW_GAP.toFloat())
        val first=Math.max(0,(catalogueScroll.scrollY-Math.max(0,results.top))/Math.max(1,oldRow)*oldCols)
        val extra=ArrayList<View>();for(i in (slots.size+oldCols-1)/oldCols until results.childCount)extra.add(results.getChildAt(i))
        data.exploreView=mode;data.save();styleLayouts(true);cancelVisibleBinding();layoutEpoch++;results.removeAllViews();slots.clear()
        if(displayed.isNotEmpty())renderCached(displayed,first)else if(loading)skeletons(generation)
        for(v in extra)results.addView(v)
        val target=first/columns()*(slotHeight()+dp(a,CARD_ROW_GAP.toFloat()))+if(first>0)Math.max(0,results.top)else 0
        requestedScroll=target;touchedDuringLoad=true;val restoreEpoch=layoutEpoch
        catalogueScroll.post{if(restoreEpoch==layoutEpoch&&active())catalogueScroll.scrollTo(0,target)}
        if(!data.reduceMotion){results.alpha=.72f;results.animate().alpha(1f).setDuration(140).start()}
    }
    private fun viewportHeight():Int{
        val viewport=catalogueScroll.height
        return if(viewport>0)viewport else Math.max(slotHeight(),a.resources.displayMetrics.heightPixels-dp(a,320f))
    }
    private fun cacheCapacity()=50
    private fun skeletonRows()=Math.max(2,Math.min(25,Math.ceil(viewportHeight().toDouble()/(slotHeight()+dp(a,CARD_ROW_GAP.toFloat()))).toInt()+1))
    private fun appendRow(){
        val rr=row(a);rr.gravity=Gravity.TOP;val cols=columns()
        for(i in 0 until cols){
            val card=ScriptCard(a,data,use,save,{refreshSaved(results)},{w?.d?.dismiss()},data.exploreView)
            card.planLogo(plannedLogo());card.rowReady=Runnable(::releaseReadyRows)
            rr.addView(card,LinearLayout.LayoutParams(0,slotHeight(),1f).apply{if(i+1<cols)rightMargin=dp(a,7f)})
            slots.add(card)
        }
        add(results,rr,CARD_ROW_GAP)
    }
    private fun skeletons(g:Int){
        if(g!=generation||!loading||displayed.isNotEmpty())return
        val needed=skeletonRows()*columns();while(slots.size<needed)appendRow()
    }
    private fun resizeGrid(cardCount:Int){
        val cols=columns();val need=(cardCount+cols-1)/cols
        while(slots.size<need*cols)appendRow()
        while(slots.size>need*cols){results.removeViewAt(slots.size/cols-1);repeat(cols){slots.removeAt(slots.size-1)}}
        for(i in slots.indices)slots[i].visibility=if(i<cardCount)View.VISIBLE else View.INVISIBLE
    }
    fun scheduleVisibleBinding(){
        if(visibleBindScheduled||!::catalogueScroll.isInitialized||displayed.isEmpty())return
        visibleBindScheduled=true;catalogueScroll.postOnAnimation(visibleBinder)
    }
    private fun cancelVisibleBinding(){
        if(::catalogueScroll.isInitialized)catalogueScroll.removeCallbacks(visibleBinder)
        visibleBindScheduled=false;bindAnchor=-1
    }
    private fun prepareVisibleData(cards:List<JSONObject>,anchor:Int){
        cancelVisibleBinding();displayed=ArrayList(cards);++bindEpoch;resizeGrid(cards.size);val cols=columns()
        for(i in cards.indices step cols){
            val end=Math.min(cards.size,i+cols)
            var changed=false
            for(j in i until end){val c=slots[j];if(!c.bound||c.boundJson!=cards[j].toString()){changed=true;break}}
            if(changed)for(j in i until end)slots[j].prepare(cards[j],true)
        }
        bindAnchor=anchor;scheduleVisibleBinding()
    }
    fun releaseReadyRows(){
        if(!active()||displayed.isEmpty())return
        val cols=columns();var first=-1;val visible=Rect()
        for(i in displayed.indices step cols){
            val head=slots[i];val intersects=head.isShown&&head.getLocalVisibleRect(visible)
            val end=Math.min(displayed.size,i+cols)
            if(!intersects){
                var done=true;for(j in i until end)done=slots[j].complete()&&done
                if(done)for(j in i until end)slots[j].reveal(0,false)
                continue
            }
            if(first<0)first=i/cols
            var ready=true;for(j in i until end)if(!slots[j].complete()){ready=false;break}
            if(!ready)break
            val delay=Math.min(5,Math.max(0,i/cols-first))*55L
            for(j in i until end)slots[j].reveal(delay,true)
        }
    }
    fun renderCached(cards:List<JSONObject>,anchor:Int=0){prepareVisibleData(cards,anchor)}
    private fun renderGrid(cards:List<JSONObject>){prepareVisibleData(cards,-1)}
    private fun bindVisible(){
        if(!active()||displayed.isEmpty())return
        val cols=columns();val rowHeight=Math.max(1,slotHeight()+dp(a,CARD_ROW_GAP.toFloat()))
        val first=if(bindAnchor>=0)Math.min(displayed.size-1,bindAnchor)/cols*cols else Math.max(0,(catalogueScroll.scrollY-Math.max(0,results.top))/rowHeight*cols)
        bindAnchor=-1
        val end=Math.min(displayed.size,first+(Math.max(1,Math.ceil(viewportHeight().toDouble()/rowHeight).toInt())+1)*cols)
        var budget=2;var more=false
        for(pass in 0 until 3){
            val l=when(pass){0->first;1->0;else->end};val r=when(pass){0->end;1->first;else->displayed.size}
            for(i in l until r){
                val slot=slots[i];val item=displayed[i]
                if(slot.bound&&slot.boundJson==item.toString())continue
                if(slot.bound)slot.prepare(item)
                if(budget<=0){more=true;continue}
                slot.bind(item,i/cols,true);slot.raster?.prewarmPage(displayed.size);budget--
            }
        }
        releaseReadyRows();if(more)scheduleVisibleBinding()
    }
    private fun restoreScroll(position:Int,g:Int){
        if(position<=0)return
        val r=Runnable{if(g==generation&&active()&&!touchedDuringLoad)catalogueScroll.scrollTo(0,position)}
        catalogueScroll.post(r);catalogueScroll.postOnAnimation(r)
    }
    fun rememberPosition(){
        val state=committed
        if(host!=null&&state!=null&&currentUrl.isNotEmpty()){
            var scroll=catalogueScroll.scrollY;if(!touchedDuringLoad)scroll=Math.max(scroll,requestedScroll)
            recentInlineExplorer=state.position(currentUrl,page,scroll)
        }
    }
    private fun cancelPending(){pendingRequest?.cancel(true);pendingRequest=null;REQUESTS.purge()}
    fun stopRequests(){
        rememberPosition();cancelVisibleBinding();loading=false;generation++;ui.removeCallbacks(scheduledSearch);cancelPending()
    }
    fun scheduleSearch(){generation++;ui.removeCallbacks(scheduledSearch);cancelPending();ui.postDelayed(scheduledSearch,140)}
    fun showOffline(){
        stopRequests()
        if(::results.isInitialized){results.removeAllViews();slots.clear();displayed=emptyList()}
        if(offlinePanel==null){
            val panel=column(a);offlinePanel=panel;panel.gravity=Gravity.CENTER
            val msg=t(a,"Offline — connect to the internet",17,MainActivity.TEXT,true);msg.gravity=Gravity.CENTER;add(panel,msg,0)
            panel.addView(button(a,"Retry",false,::runSearch),LinearLayout.LayoutParams(dp(a,126f),touch(a)).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=dp(a,12f)})
            savedFallback(panel)
            body.addView(panel,LinearLayout.LayoutParams(-1,0,1f))
        }
        for(i in 0 until body.childCount){val child=body.getChildAt(i);child.visibility=if(child===offlinePanel)View.VISIBLE else View.GONE}
    }
    private fun hideOffline(){
        if(offlinePanel==null)return
        for(i in 0 until body.childCount){val child=body.getChildAt(i);child.visibility=if(child===offlinePanel)View.GONE else View.VISIBLE}
    }
    fun titleTerm():String{val q=get(search);return if(q.startsWith("@"))"" else q}
    fun authorTerm():String{authorPage?.let{return it};val q=get(search);return if(q.startsWith("@"))q.substring(1).trim()else get(author)}
    fun runSearch(){
        if(definitelyOffline(a)){showOffline();return};hideOffline();ui.removeCallbacks(scheduledSearch)
        val activeFilters=listOf(get(author).isNotEmpty(),get(include).isNotEmpty(),get(exclude).isNotEmpty(),mono.isChecked(),homebrew.isChecked()).count{it}
        filterButton.text="Filters";filterButton.contentDescription=if(activeFilters>0)"Filters ($activeFilters active)" else "Filters"
        IconGlyph.apply(filterButton,"filter-funnel",if(activeFilters>0)MainActivity.GOLD else MainActivity.TEXT,20,false)
        if(::defaults.isInitialized)renderDefaults()
        val orders=arrayOf("","-score","-pk","pk");val types=arrayOf("","Full","Teensyville")
        query="format=json&all_scripts=false&include_homebrew="+homebrew.isChecked()+"&include_hybrid="+homebrew.isChecked()
        val keys=arrayOf("search","author","script_type","ordering","include","exclude")
        val vals=arrayOf(titleTerm(),authorTerm(),types[typeIndex],orders[sortIndex],get(include).lowercase(Locale.ROOT).replace(Regex("[^a-z0-9,_-]"),""),get(exclude).lowercase(Locale.ROOT).replace(Regex("[^a-z0-9,_-]"),""))
        for(i in keys.indices)if(vals[i].isNotEmpty())query+="&"+keys[i]+"="+enc(vals[i])
        if(mono.isChecked())query+="&mono_demon=true"
        val first=ORIGIN+"/api/scripts/?"+query+"&page=1";val restore=restoreOnStart;restoreOnStart=null
        committed=ExplorerState(get(search),get(author),get(include),get(exclude),mono.isChecked(),homebrew.isChecked(),typeIndex,sortIndex,query,first,1,0)
        if(restore!=null&&query==restore.query&&pageUrl(restore.url)!=null)load(restore.url,restore.page,restore.scroll)else load(first,1,0)
    }
    fun pageUrl(u:String?):String? = try{
        val parsed=URI.create(u)
        if(parsed.scheme=="https"&&parsed.host=="www.botcscripts.com"&&parsed.port==-1&&parsed.rawUserInfo==null&&parsed.rawFragment==null&&parsed.path=="/api/scripts/"&&(parsed.rawQuery?.length ?: 0)<=2048)u else null
    }catch(_:Exception){null}
    private fun itemAuthor(item:JSONObject):String{
        val author=item.optString("author","")
        return if(author.isNotBlank())author else item.optJSONArray("content")?.let{meta(it).optString("author","")}?: ""
    }
    private fun authorPageStatus(author:String,matches:Int,page:Int,total:Int)="$matches by $author on page $page / $total"
    companion object{
        // Catalogue queries do not compete with script details, images or PDF tasks.
        private val REQUESTS=ThreadPoolExecutor(2,2,30L,TimeUnit.SECONDS,LinkedBlockingQueue<Runnable>()){r->Thread(r,"Nocturne-catalogue").apply{isDaemon=true}}
        @JvmStatic fun normalizedAuthor(raw:String):String=java.text.Normalizer.normalize(raw,java.text.Normalizer.Form.NFC).trim().replace(Regex("\\s+")," ").lowercase(Locale.ROOT)
        @JvmStatic fun exactAuthor(raw:String,scope:String?):Boolean=scope!=null&&normalizedAuthor(raw).isNotEmpty()&&normalizedAuthor(raw)==normalizedAuthor(scope)
        fun pagesFor(count:Int)=Math.max(1L,(Math.max(0,count).toLong()+49L)/50L).toInt()
        fun numberedPages(page:Int,total:Int,capacity:Int):IntArray{
            val n=Math.min(Math.max(1,capacity),Math.max(1,total));val start=Math.max(1,Math.min(page-n/2,total-n+1))
            return IntArray(n){start+it}
        }
    }
    private fun pageControls(n:Int,count:Int,previous:String?,next:String?){
        page=n;totalPages=pagesFor(count);previousUrl=previous;nextUrl=next;prev.isEnabled=previousUrl!=null;this.next.isEnabled=nextUrl!=null
        renderPageNumbers();status.text=String.format(Locale.getDefault(),"%,d results · Page %d of %d",count,page,totalPages)
    }
    fun jumpPage(wanted:Int){
        val target=Math.max(1,Math.min(totalPages,wanted))
        if(!loading&&target!=page)load(ORIGIN+"/api/scripts/?"+query+"&page="+target,target)
    }
    private fun renderPageNumbers(){
        if(!::pageNumbers.isInitialized)return
        pageNumbers.removeAllViews()
        val target=touch(a);val gap=space(a,4f)
        val width=if(pageNumbers.width>0)pageNumbers.width else if(host!=null&&a is MainActivity)AdaptiveCataloguePane.width(host,a,a.resources.displayMetrics.widthPixels-dp(a,28f))-2*(target+gap)else a.resources.displayMetrics.widthPixels-dp(a,36f)-2*(target+gap)
        val jumpWidth=if(totalPages>1)Math.round(target*1.25f)+gap else 0
        val capacity=Math.max(1,Math.min(3,(width-jumpWidth+gap)/Math.max(1,target+gap)))
        for((index,n) in numberedPages(page,totalPages,capacity).withIndex()){
            val b=button(a,n.toString(),n==page){jumpPage(n)};b.setPadding(0,0,0,0);b.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(a,12f).toFloat());b.contentDescription="Page $n"+if(page==n)", current" else "";b.isEnabled=n!=page&&!loading
            pageNumbers.addView(b,LinearLayout.LayoutParams(0,target,1f).apply{if(index>0)leftMargin=gap})
        }
        if(totalPages>1){
            val ellipsis=iconAction(a,"ellipsis","Jump to any page",::pageJumpPanel)
            pageNumbers.addView(ellipsis,LinearLayout.LayoutParams(0,target,1.25f).apply{leftMargin=gap});ellipsis.isEnabled=!loading
        }
        if(::pageText.isInitialized)pageText.text="Page $page / $totalPages"
    }
    private fun pageJumpPanel(){
        if(totalPages<2)return
        val dialog=Window(a,"Jump to page",true,328);dialog.scroll.isFillViewport=false
        add(dialog.body,t(a,"Choose any page from 1 to $totalPages",13,MainActivity.MUTED,false),4)
        val number=field(a,"Page number");number.inputType=android.text.InputType.TYPE_CLASS_NUMBER;number.setText(page.toString());add(dialog.body,number,8)
        val slider=if(a is MainActivity)a.expressiveSlider()else SeekBar(a)
        slider.max=totalPages-1;slider.progress=Math.max(0,page-1);slider.contentDescription="Choose page number";add(dialog.body,slider,9)
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(b:SeekBar,n:Int,fromUser:Boolean){if(fromUser)number.setText((n+1).toString())}
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onStopTrackingTouch(b:SeekBar){}
        })
        add(dialog.body,button(a,"Go to page",true){
            val n=get(number).toIntOrNull()
            if(n==null)number.error="Enter a page number"
            else if(n<1||n>totalPages)number.error="Use 1–$totalPages"
            else{dialog.dismiss();jumpPage(n)}
        },12)
    }
    fun load(url:String,n:Int)=load(url,n,0)
    private fun savedFallback(parent:LinearLayout){
        if(a !is MainActivity)return
        val button=button(a,"Open Saved scripts",false){
            w?.d?.dismiss();a.scriptsSaved=true;a.scriptsHomebrew=false
            if(a.currentHomeTab==1)a.showHome()else a.navigateHomeTab(1)
        }
        add(parent,button,8)
    }
    private fun displayCache(cached:ScriptTools.CataloguePage,restorePosition:Int,g:Int){
        pageControls(cached.page,cached.count,pageUrl(cached.previous),pageUrl(cached.next))
        val cards=cached.cards()
        renderCached(cards,restorePosition/Math.max(1,slotHeight()+dp(a,CARD_ROW_GAP.toFloat()))*columns())
        authorPage?.let{status.text=authorPageStatus(it,cards.size,cached.page,totalPages)}
        status.text=status.text.toString()+" · Cached · Refreshing"
        restoreScroll(restorePosition,g)
    }
    fun load(url:String,n:Int,restorePosition:Int){
        if(definitelyOffline(a)){showOffline();return};hideOffline();cancelPending()
        val g=++generation;currentUrl=url;page=n;requestedScroll=restorePosition;touchedDuringLoad=false;catalogueScroll.scrollTo(0,0)
        previousUrl=null;nextUrl=null;prev.isEnabled=false;next.isEnabled=false
        if(::pageText.isInitialized)pageText.text="Page $n"
        results.alpha=1f;cancelVisibleBinding();results.removeAllViews();slots.clear();displayed=emptyList();layoutEpoch++;loading=true;renderPageNumbers()
        val scope=authorPage
        val cacheKey=scope?.let{url+"#exact-author="+enc(normalizedAuthor(it))}?:url
        val memory=CATALOGUE_CACHE.stale(cacheKey,System.currentTimeMillis())
        if(memory!=null)displayCache(memory,restorePosition,g)
        else{status.text="Loading scripts…";skeletons(g);catalogueScroll.post{skeletons(g)}}
        pendingRequest=REQUESTS.submit{
            if(Thread.currentThread().isInterrupted)return@submit
            var cached=memory
            if(cached==null){
                val found=disk?.get(cacheKey,System.currentTimeMillis())
                if(found!=null){
                    cached=found
                    CATALOGUE_CACHE.put(cacheKey,found.page,found.count,pageUrl(found.previous),pageUrl(found.next),found.cards(),cacheCapacity(),found.storedAt)
                    a.runOnUiThread{if(g==generation&&active()&&loading)displayCache(found,restorePosition,g)}
                }
            }
            if(Thread.currentThread().isInterrupted)return@submit
            var value:ScriptTools.CataloguePage?=null;var failure:Exception?=null
            try{
                if(pageUrl(url)==null)throw InvalidCatalogue("Unexpected catalogue address")
                val response=loader.load(url)
                val list=response.optJSONArray("results")?:throw InvalidCatalogue("Unexpected response")
                val count=response.optInt("count",-1);if(count<0)throw InvalidCatalogue("Unexpected result count")
                val previous=pageUrl(response.optString("previous"));val next=pageUrl(response.optString("next"))
                val cards=ArrayList<JSONObject>();val identities=HashSet<String>()
                for(i in 0 until Math.min(50,list.length())){
                    val item=list.optJSONObject(i)?:continue
                    if(scope!=null&&!exactAuthor(itemAuthor(item),scope))continue
                    val identity=item.optString("script_id")+":"+item.optString("version")
                    if(item.optInt("script_id",0)<=0||item.optString("version").isEmpty()||identities.add(identity))cards.add(item)
                }
                if(Thread.currentThread().isInterrupted)return@submit
                val now=System.currentTimeMillis()
                CATALOGUE_CACHE.put(cacheKey,n,count,previous,next,cards,cacheCapacity(),now)
                // The response page may include one oversized row that cannot be cached. It can
                // still be shown for this visit; persisted pages always remain size-bounded.
                value=ScriptTools.CataloguePage(cacheKey,n,count,previous,next,cards.map{it.toString()},now)
                CATALOGUE_CACHE.get(cacheKey,now)?.takeIf{it.storedAt==now}?.let{disk?.put(it)}
            }catch(e:Exception){failure=e}
            if(Thread.currentThread().isInterrupted)return@submit
            val result=value;val error=failure;val fallback=cached
            a.runOnUiThread{
                if(g==generation&&active()){
                    loading=false;pendingRequest=null
                    if(error!=null||result==null){
                        if(definitelyOffline(a))showOffline()
                        else{
                            renderPageNumbers()
                            val message=failureMessage(error)
                            if(fallback!=null){
                                status.text=(scope?.let{authorPageStatus(it,fallback.cards().size,fallback.page,totalPages)}?:String.format(Locale.getDefault(),"%,d results",fallback.count))+" · Cached · "+message
                                add(results,button(a,"Retry refresh",false){load(url,n,catalogueScroll.scrollY)},8)
                            }else{
                                status.text=message;cancelVisibleBinding();results.removeAllViews();slots.clear();displayed=emptyList()
                                add(results,button(a,"Retry",false){load(url,n,restorePosition)},8)
                            }
                            savedFallback(results)
                        }
                    }else{
                        pageControls(n,result.count,result.previous,result.next)
                        val cards=result.cards();renderGrid(cards)
                        scope?.let{status.text=authorPageStatus(it,cards.size,n,totalPages)}
                        if(cards.isEmpty())add(results,t(a,if(scope!=null)"No exact-author matches on this result page. Use the page controls to continue." else "No matches. Try fewer filters.",15,MainActivity.MUTED,false),9)
                        restoreScroll(restorePosition,g)
                    }
                }
            }
        }
    }
    private class CatalogueHttp(val status:Int):IOException("HTTP $status")
    private class InvalidCatalogue(message:String):IOException(message)
    private fun failureMessage(error:Exception?):String=when(error){
        is SSLException->"Secure connection failed. Check device date and time or try again."
        is SocketTimeoutException->"Catalogue took too long. Try again."
        is UnknownHostException->"Could not reach botcscripts.com. Try again."
        is CatalogueHttp->if(error.status==429)"Catalogue is busy. Try again later." else "botcscripts.com is unavailable. Try again."
        else->"Catalogue unavailable - try again"
    }
    private fun retryable(error:Exception)=when(error){
        is SSLException,is InvalidCatalogue,is org.json.JSONException->false
        is CatalogueHttp->error.status in 500..599
        is IOException->!Thread.currentThread().isInterrupted
        else->false
    }
    private fun downloadCatalogue(url:String):JSONObject{
        try{return downloadOnce(url)}catch(e:Exception){
            if(!retryable(e))throw e
            Thread.sleep(300L)
            return downloadOnce(url)
        }
    }
    private fun downloadOnce(url:String):JSONObject{
        if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException()
        val c=URL(url).openConnection() as HttpURLConnection
        try{
            c.connectTimeout=5000;c.readTimeout=7000;c.instanceFollowRedirects=false
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","Nocturne/9 Android script catalogue")
            val code=c.responseCode;if(code!=200)throw CatalogueHttp(code)
            if(c.contentType?.lowercase(Locale.ROOT)?.contains("application/json")!=true)throw InvalidCatalogue("Unexpected response type")
            val out=ByteArrayOutputStream()
            c.inputStream.use{input->val b=ByteArray(8192);while(true){if(Thread.currentThread().isInterrupted)throw java.io.InterruptedIOException();val len=input.read(b);if(len<0)break;if(out.size()+len>2_000_000)throw InvalidCatalogue("Response too large");out.write(b,0,len)}}
            return JSONObject(out.toString("UTF-8"))
        }finally{c.disconnect()}
    }
    fun refreshSaved(root:View?){
        if(root==null)return
        val tag=root.tag;if(root is TextView&&tag is JSONArray)styleSave(root,saved(data,tag))
        if(root is ViewGroup)for(i in 0 until root.childCount)refreshSaved(root.getChildAt(i))
    }
    fun preview(item:JSONObject)=preview(item,"")
    fun preview(item:JSONObject,edition:String){
        val result=catalogueScript(item)
        if(result==null){toast(a,"This script has no JSON content.");return}
        detail(a,data,item,result,edition,use,save,{refreshSaved(results)},{w?.d?.dismiss()})
    }
}
