package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.os.Bundle
import java.util.Locale
import java.util.WeakHashMap
import java.util.function.Consumer
import java.util.function.IntConsumer
import kotlin.math.abs

/** Native public glossary and script-builder entry. All presentation engines,
 * public catalogue state, import and draft workflows are Kotlin. The nested
 * names remain stable for Java callers during the application-wide migration.
 * No Storyteller assignments or private player state are read here. */
internal class CharactersUi(@JvmField val a:MainActivity){
    companion object{
        @JvmField val TEAMS=arrayOf("townsfolk","outsider","minion","demon","traveller","fabled","loric","other")
        @JvmField val TEAM_LABELS=arrayOf("Townsfolk","Outsiders","Minions","Demons","Travellers","Fabled","Loric","Other")
        @JvmField val EDITIONS=arrayOf("tb","bmr","snv","carousel","fabled","loric","homebrew")
        @JvmField val EDITION_LABELS=arrayOf("Trouble Brewing","Bad Moon Rising","Sects & Violets","Experimental","Fabled","Loric","Homebrew")
        @JvmField val GROUPS=arrayOf("Team","Edition","None")
        @JvmField val ORDERS=arrayOf("Name A–Z","Name Z–A","Team","Edition")
        @JvmField val FEATURE_SOURCE="https://botchomebrew.wiki/news/fancy-scripts-grimoire-tool-new-script-tool-updated-everything-and-more"
        @JvmField val FEATURES=arrayOf(
            arrayOf("Textwall","Coda","Most viewed","https://www.botchomebrew.wiki/c/coda-s-comprehension-collection/textwall",""),
            arrayOf("HOUSE",".mythbusters","Most viewed","https://www.botchomebrew.wiki/c/out-of-this-earth/house","import"),
            arrayOf("Arburri","Patters, Alex S.","Most viewed","https://www.botchomebrew.wiki/c/the-bazaar/arburri","import"),
            arrayOf("Everyman","Tir-Far-Thóinn","Most viewed","https://www.botchomebrew.wiki/c/tales-from-tir-fars-archive/everyman","import"),
            arrayOf("Fae","Harry & Co & Bendan","Most favourited","https://www.botchomebrew.wiki/c/travel-by-starlight/fae","import"),
            arrayOf("Peanut Gallery","Goodpart","Most used in scripts","https://www.botchomebrew.wiki/c/the-menagerie/peanut-gallery","import")
        )
        @JvmField val FEATURE_TEAMS=arrayOf("townsfolk","demon","minion","outsider","townsfolk","fabled")
        private val UI=WeakHashMap<MainActivity,UiState>()
        @JvmStatic fun saveAdaptiveState(a:MainActivity,out:Bundle){UI[a]?.let{GlossaryStateCodec.save(it,out)}}
        @JvmStatic fun pack(state:CatalogState)=GlossaryStateCodec.pack(state)
        @JvmStatic fun unpack(state:CatalogState,b:Bundle?)=GlossaryStateCodec.unpack(state,b)
        @JvmStatic fun restoreAdaptiveState(a:MainActivity,input:Bundle){
            input.getBundle("nocturne.catalogue.glossary")?.let{GlossaryStateCodec.restore(UI.getOrPut(a){UiState()},it)}
        }
        @JvmStatic fun fold(s:String?)=(s?:"").lowercase(Locale.ROOT).trim{it<=' '}
        @JvmStatic fun teamLabel(id:String?)=TEAMS.indexOf(id).let{if(it>=0)TEAM_LABELS[it] else "Other"}
        @JvmStatic fun editionLabel(id:String?)=EDITIONS.indexOf(id).let{if(it>=0)EDITION_LABELS[it] else if(id.isNullOrEmpty())"Other" else id}
        @JvmStatic fun rank(value:String?,order:Array<String>)=order.indexOf(value).let{if(it>=0)it else order.size}
        @JvmStatic fun headerCaption(a:MainActivity):String {
            val s=UI[a]
            return if(s!=null&&s.mode==0&&s.tab==1){if(a.data.homebrewDiscovery)"botchomebrew.wiki" else "Homebrew"}else "Glossary"
        }
        @JvmStatic fun bindHeaderCaption(a:MainActivity,v:TextView){
            v.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
            v.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->fitHeaderCaption(a,v)}
            fitHeaderCaption(a,v)
        }
        @JvmStatic fun fitHeaderCaption(a:MainActivity,v:TextView){
            val width=v.width-v.compoundPaddingLeft-v.compoundPaddingRight-maxOf(2,a.dp(3f))
            if(width<=0)return
            val title=v.text.toString();val paint=Paint(v.paint)
            val limit=23*a.resources.displayMetrics.density*a.uiScale()
            paint.textSize=limit;val ink=Rect();paint.getTextBounds(title,0,title.length,ink)
            val needed=maxOf(paint.measureText(title),ink.right.toFloat())-minOf(0,ink.left)
            val size=minOf(limit,limit*width/maxOf(1f,needed))
            if(abs(v.textSize-size)>.15f)v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size)
        }
    }

    class CatalogState:GlossaryCatalogState()
    class UiState:GlossaryUiState()
    class CatalogueList(ui:CharactersUi):GlossaryVirtualList(ui)
    class Entry:GlossaryEntry{
        constructor(header:String):super(header)
        constructor(values:List<GrimoireData.Role>):super(values)
    }
    inner class Catalog(host:LinearLayout,options:CatalogState,picking:Boolean,changed:Runnable?):
        GlossaryCatalogue(this@CharactersUi,host,options,picking,changed)
    inner class CatalogAdapter(catalog:Catalog):GlossaryCatalogueAdapter(this@CharactersUi,catalog)
    inner class CatalogRow(columns:Int,mode:Int,zoom:Int):GlossaryRow(this@CharactersUi,columns,mode,zoom)

    @JvmField val data=a.data
    @JvmField var model=ScriptBuilderModel(data)
    @JvmField val homebrew=HomebrewCatalog(data)
    @JvmField val state=UI.getOrPut(a){UiState()}
    @JvmField val all:MutableList<GrimoireData.Role> = ArrayList()
    @JvmField val byId:MutableMap<String,GrimoireData.Role> = LinkedHashMap()
    @JvmField val playableIds:MutableSet<String> = HashSet()
    @JvmField val importedById:MutableMap<String,HomebrewCatalog.Entry> = LinkedHashMap()
    @JvmField val searchText=ArrayList<String>()

    @JvmField var root:LinearLayout?=null
    @JvmField var body:LinearLayout?=null
    @JvmField var rosterContainer:LinearLayout?=null
    @JvmField var pane:AdaptiveCataloguePane?=null
    @JvmField var wideHeader=false
    @JvmField var shortHeader=false
    @JvmField var hingeHeader=false
    @JvmField var hingeHeaderWidth=0
    @JvmField var creatorScroll:ScrollView?=null
    @JvmField var headerMorph:FrameLayout?=null
    @JvmField var topTabs:AnimatedSegments?=null
    @JvmField var headerTitle:TextView?=null
    @JvmField var headerFraction=0f
    @JvmField var headerCompact=false
    @JvmField var pendingHeaderY=0
    @JvmField var pendingHeaderSource:View?=null
    @JvmField var headerUpdateQueued=false
    @JvmField var rosterCount:TextView?=null
    @JvmField var rosterBreakdown:TextView?=null
    @JvmField var warningButton:TextView?=null
    @JvmField var saveButton:TextView?=null
    @JvmField var previewButton:TextView?=null
    @JvmField var exportButton:TextView?=null
    @JvmField var addCharactersButton:TextView?=null
    @JvmField var previousList:LinearLayout?=null
    private val creatorWorkflow=CharacterCreatorWorkflow(this)
    private val importWorkflow=HomebrewImportWorkflow(this)
    init {GlossaryIndex.reload(this,false)}
    fun reloadCatalogue(){GlossaryIndex.reload(this)}
    fun isHomebrew(r:GrimoireData.Role)=!data.official.containsKey(r.id)
    fun roleEdition(r:GrimoireData.Role)=if(isHomebrew(r))"homebrew" else if(r.edition in EDITIONS)r.edition else "carousel"

    fun content():View=content(null)
    fun content(pageHeader:LinearLayout?):View {
        val shell=column().apply{isFocusableInTouchMode=true;setPadding(0,dp(2f),0,0)}
        root=shell
        val config=a.resources.configuration;val geometry=AdaptiveWindow.of(a)
        hingeHeader=geometry.separatingHinge()!=null
        hingeHeaderWidth=if(hingeHeader)maxOf(dp(190f),geometry.leftPanePx()-geometry.railWidthPx()-dp(28f))else 0
        wideHeader=geometry.cataloguePane()&&!hingeHeader
        shortHeader=config.screenWidthDp>=600&&config.screenHeightDp<480
        if(shortHeader){headerFraction=1f;headerCompact=true}
        if(pageHeader!=null){
            (pageHeader.parent as? ViewGroup)?.removeView(pageHeader)
            headerTitle=pageHeader.findViewWithTag<TextView>("catalogue-page-title")
            val morph=FrameLayout(a).apply{tag="stationary-header-group";clipChildren=true}
            headerMorph=morph
            shell.addView(morph,LinearLayout.LayoutParams(-1,if(wideHeader||shortHeader)touch() else maxOf(dp(99f),touch()*2+dp(3f))))
            morph.addView(pageHeader,FrameLayout.LayoutParams(-1,touch(),Gravity.TOP))
            val tabs=topSelector();topTabs=tabs
            val width=when{wideHeader->dp(280f);hingeHeader->hingeHeaderWidth;shortHeader->maxOf(dp(120f),geometry.contentWidthPx()-dp(28f)-touch()-dp(8f));else->-1}
            val params=FrameLayout.LayoutParams(width,touch(),Gravity.TOP or if(wideHeader)Gravity.RIGHT else Gravity.LEFT)
            params.topMargin=if(wideHeader||shortHeader)0 else touch()+dp(3f)
            if(wideHeader)params.rightMargin=dp(57f)
            if(shortHeader){
                val settings=pageHeader.getChildAt(pageHeader.childCount-1)
                settings.layoutParams=settings.layoutParams.apply{this.width=touch();this.height=touch()}
                headerTitle?.let{it.alpha=0f;it.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
            }
            morph.addView(tabs,params)
            morph.addOnLayoutChangeListener{_,l,_,r,_,ol,_,or,_->
                if(r-l!=or-ol&&headerMotionEnabled()&&tabs.visibility==View.VISIBLE)CatalogueHeaderMorph.apply(a,morph,headerTitle,tabs,headerFraction)
            }
        }
        a.glossaryPage=this
        val content=column();body=content
        shell.addView(content,LinearLayout.LayoutParams(-1,0,1f));renderMode();shell.requestFocus();return shell
    }
    fun topSelector()=AnimatedSegments(a,arrayOf("Characters","Homebrew"),arrayOf("book-marked","sparkles"),state.tab){i->
        if(i!=state.tab){state.tab=i;renderMode()}
    }.setSelectionActionAfterAnimation(true)

    fun headerMotionEnabled()=headerMorph!=null&&state.mode==0&&topTabs!=null&&!wideHeader&&!shortHeader&&!hingeHeader&&CatalogueHeaderMorph.canMorph(a,true)
    fun catalogueScrollOffset(source:View,first:Int,top:Int){
        if(source is CatalogueList){source.report();return}
        queueCatalogueOffset(source,maxOf(0,first*dp(48f)-top))
    }
    fun queueCatalogueOffset(source:View,y:Int){
        if(!headerMotionEnabled())return
        CatalogueHeaderMorph.queue(headerMorph,y){pixels->if(source.isAttachedToWindow)catalogueScrollOffsetPixels(pixels)}
    }
    fun catalogueScrollOffsetPixels(y:Int){
        if(!data.homebrewDiscovery||wideHeader||shortHeader||hingeHeader||headerMorph==null||state.mode!=0||topTabs==null||root?.isAttachedToWindow!=true)return
        val next=CatalogueHeaderMorph.fraction(a,y,headerCompact)
        if(abs(next-headerFraction)<.002f)return
        headerFraction=next;headerCompact=next>=.99f
        CatalogueHeaderMorph.apply(a,headerMorph,headerTitle,topTabs,next)
    }
    fun syncTop(){
        val morph=headerMorph?:return;val tabs=topTabs?:return;val title=headerTitle?:return
        fun compact(showTitle:Boolean){
            title.alpha=if(showTitle)1f else 0f
            title.importantForAccessibility=if(showTitle)View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val lp=morph.layoutParams as LinearLayout.LayoutParams;lp.height=touch();morph.layoutParams=lp
        }
        if(state.mode!=0||!data.homebrewDiscovery){tabs.visibility=View.GONE;compact(true)}
        else{
            tabs.visibility=View.VISIBLE;tabs.setSelectedIndex(state.tab,false)
            when{wideHeader->compact(true);shortHeader->compact(false);!hingeHeader->CatalogueHeaderMorph.apply(a,morph,title,tabs,headerFraction)}
        }
    }
    fun paintPageCaption(){
        if(a.currentHomeTab!=6||a.root==null)return
        val title=headerTitle?:a.root?.findViewWithTag<View>("catalogue-page-title") as? TextView?:return
        val caption=headerCaption(a);title.text=caption;title.contentDescription=caption;fitHeaderCaption(a,title)
    }
    fun creating()=state.mode==1&&body?.isAttachedToWindow==true
    fun returnToList(){state.mode=0;previousList=null;renderMode()}
    fun beginCreator(){
        val b=body?:return
        val previous=column();previousList=previous
        while(b.childCount>0){val child=b.getChildAt(0);b.removeViewAt(0);previous.addView(child)}
        state.mode=1;renderMode()
    }
    fun renderMode(){
        val b=body?:return
        if(!data.homebrewDiscovery)state.tab=0
        paintPageCaption();b.removeAllViews();pane=null;syncTop()
        if(state.mode==0){
            if(topTabs==null&&data.homebrewDiscovery)add(b,topSelector(),touch(),2)
            val channel=when{state.tab==0->"glossary:official";state.homebrewTab==0&&data.homebrewDiscovery->"glossary:discover";state.homebrewTab==1&&data.homebrewDiscovery->"glossary:collections";else->"glossary:saved"}
            pane=AdaptiveCataloguePane.mount(a,b,channel,if(state.tab==0)"Character reference" else if(state.homebrewTab==1)"Collection reference" else "Homebrew almanac")
            val catalogueHost=pane?.list?:b
            if(state.tab==1){
                if(!data.homebrewDiscovery){state.homebrewTab=2;Catalog(catalogueHost,state.homebrew,false,null)}
                else{
                    val hb=AnimatedSegments(a,arrayOf("Discover","Collections","Saved"),null,state.homebrewTab.coerceIn(0,2)){i->if(state.homebrewTab!=i){state.homebrewTab=i;renderMode()}}.setSelectionActionAfterAnimation(true)
                    add(catalogueHost,hb,touch(),3)
                    when(state.homebrewTab){0->HomebrewDiscovery(this,catalogueHost,state.discovery);1->HomebrewBrowseUi(a,this,catalogueHost,HomebrewBrowseIndex.Kind.COLLECTIONS,state.collections,IntConsumer(::catalogueScrollOffsetPixels));else->Catalog(catalogueHost,state.homebrew,false,null)}
                }
            }else Catalog(catalogueHost,state.glossary,false,null)
        }else{
            val head=row();val heading=text("Create Script",17f,MainActivity.GOLD,true)
            head.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
            val back=action("Back to glossary","arrow-left",false,Runnable(::returnToList));back.contentDescription="Back to glossary"
            back.setPadding(dp(8f),dp(6f),dp(8f),dp(6f))
            back.setSingleLine(true);back.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            head.addView(back,LinearLayout.LayoutParams(dp(152f),touch()));add(b,head,-2,4);creator()
        }
    }

    fun dp(v:Float)=a.dp(v)
    fun touch()=ScriptTools.touch(a)
    fun column()=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(a).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun add(parent:LinearLayout,child:View,height:Int,gap:Int){parent.addView(child,LinearLayout.LayoutParams(-1,height).apply{topMargin=dp(gap.toFloat())})}
    fun weight(parent:LinearLayout,v:View,h:Int,margin:Int){parent.addView(v,LinearLayout.LayoutParams(0,h,1f).apply{if(parent.childCount>0)leftMargin=dp(margin.toFloat())})}
    fun text(s:String,sz:Float,color:Int,bold:Boolean)=a.text(s,sz,color,false).apply{if(bold)typeface=AppTypography.bold(a,data.bodyFont);includeFontPadding=false}
    fun label(s:String)=text(s,14f,MainActivity.GOLD,true)
    fun section(title:String,glyph:String):View=ScriptTools.sectionHeading(a,title,glyph,"",MainActivity.GOLD)
    fun separate(host:LinearLayout,gap:Int){host.addView(ScriptTools.sectionRule(a),LinearLayout.LayoutParams(-1,maxOf(1,dp(1f))).apply{topMargin=dp(gap.toFloat())})}
    fun groupGlyph(group:String)=if(group in TEAM_LABELS){if(group=="Fabled"||group=="Loric")"sparkles" else "users"}else "book-marked"
    fun action(s:String,glyph:String?,primary:Boolean,run:Runnable)=a.pill(s,primary,run).apply{
        minHeight=touch();setSingleLine(true);ellipsize=TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(13f).toFloat());setPadding(dp(6f),0,dp(6f),0)
        if(glyph!=null)IconGlyph.apply(this,glyph,if(primary)MainActivity.ON_ACCENT else MainActivity.TEXT,17,true)
    }
    fun icon(glyph:String,description:String,run:Runnable)=a.vectorButton(glyph,description,run).apply{minHeight=touch();minWidth=ExpressiveChoices.touch(a)}
    fun line(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold).apply{setSingleLine(true);ellipsize=TextUtils.TruncateAt.END}
    fun field(hint:String,value:String,change:Consumer<String>)=ScriptTools.field(a,hint).apply{
        setText(value);setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(13f).toFloat());minHeight=touch();setPadding(dp(10f),0,dp(10f),0)
        background=a.bg(MainActivity.PANEL,MainActivity.LINE,10f);inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){change.accept(s.toString())}
            override fun afterTextChanged(s:Editable?){}
        })
    }
    fun roleColor(r:GrimoireData.Role)=CharacterViewer.teamColor(r)
    fun art(size:Int)=ImageView(a).apply{scaleType=ImageView.ScaleType.FIT_CENTER;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
    fun bindArt(image:ImageView,r:GrimoireData.Role,size:Int){
        val bitmap=data.roleArtAt(r,if(r.evil())"evil" else "good",dp(size.toFloat()))
        if(bitmap==null&&isHomebrew(r))image.setImageDrawable(IconGlyph.drawable(a,"user-round",roleColor(r),size))else image.setImageBitmap(bitmap)
        if(bitmap==null)RoleArtwork.watch(image,data,r)else RoleArtwork.unbind(image)
        (image.drawable as? BitmapDrawable)?.let{it.isFilterBitmap=true;it.setAntiAlias(true)};ArtworkDesaturation.apply(image,data.grayscaleIcons)
    }
    fun hideKeyboard(v:View){try{(a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken,0)}catch(_:Exception){}}
    fun surface(radius:Int)=column().apply{background=a.bg(MainActivity.SURFACE,MainActivity.LINE,radius.toFloat())}
    fun multiOptionSection(host:LinearLayout,title:String,allLabel:String,ids:Array<String>,labels:Array<String>,selected:MutableSet<String>,changed:Runnable)=GlossaryFilters.multi(this,host,title,allLabel,ids,labels,selected,changed)
    fun fitFilterWords(v:TextView)=GlossaryFilters.fit(this,v)
    fun optionSection(host:LinearLayout,title:String,names:Array<String>,selected:Int,changed:IntConsumer)=GlossaryFilters.single(this,host,title,names,selected,changed)

    fun showFeaturedHomebrew(changed:Runnable)=importWorkflow.showFeatured(changed)
    fun importSummary(result:HomebrewCatalog.ImportResult)=importWorkflow.summary(result)
    fun showHomebrewImport(changed:Runnable)=importWorkflow.showImport(changed)
    fun showExportPreview(preview:HomebrewCatalog.Preview,changed:Runnable)=showExportPreview(preview,changed,null,"","Select roles")
    fun showExportPreview(preview:HomebrewCatalog.Preview,changed:Runnable,target:AdaptiveCataloguePane?,key:String,caption:String)=importWorkflow.preview(preview,changed,target,key,caption)
    fun detailRole(r:GrimoireData.Role)=detailRole(r,null)
    fun detailRole(r:GrimoireData.Role,changed:Runnable?)=importWorkflow.detailRole(r,changed)

    fun creator()=creatorWorkflow.mount()
    fun refreshCreatorRoster()=creatorWorkflow.refreshRoster()
    fun updateActions()=creatorWorkflow.updateActions()
    fun pickCharacters()=creatorWorkflow.pickCharacters()
    fun showWarnings()=creatorWorkflow.showWarnings()
    fun preview()=creatorWorkflow.preview()
    fun save()=creatorWorkflow.save()
    fun export()=creatorWorkflow.export()
}
