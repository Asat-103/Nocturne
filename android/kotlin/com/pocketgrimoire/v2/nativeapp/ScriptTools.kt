package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Native public script catalogue, common controls and export entry points. */
internal object ScriptTools {
    const val ORIGIN="https://www.botcscripts.com"
    @JvmField val IO=Executors.newFixedThreadPool(2)
    @JvmField val TEAMS=arrayOf("townsfolk","outsider","minion","demon","traveller","fabled","loric","other")
    @JvmField val LABELS=arrayOf("Townsfolk","Outsiders","Minions","Demons","Travellers","Fabled","Loric","Other")
    const val CARD_LOGO=92
    const val CARD_TITLE=30
    const val CARD_FOOTER=48
    const val CARD_PAD=7
    const val CARD_GAP=2
    const val CARD_ROW_GAP=8

    @JvmStatic fun definitelyOffline(a:Context)=ScriptCatalogueData.definitelyOffline(a)
    @JvmStatic fun dp(a:Context,x:Float)=if(a is MainActivity)a.dp(x) else Math.round(x*a.resources.displayMetrics.density)
    fun dp(a:Context,x:Int)=dp(a,x.toFloat())
    @JvmStatic fun touch(a:Context):Int{
        val physical=maxOf(1,Math.round(48*a.resources.displayMetrics.density));val c=a.resources.configuration
        return if(c.screenWidthDp>=600&&c.screenHeightDp<480)physical else maxOf(physical,dp(a,48))
    }
    @JvmStatic fun shortLandscape(a:Context)=a.resources.configuration.let{it.screenWidthDp>=600&&it.screenHeightDp<480}
    @JvmStatic fun space(a:Context,x:Float)=maxOf(1,minOf(dp(a,x),Math.round(a.resources.displayMetrics.density*x*1.12f)))
    fun space(a:Context,x:Int)=space(a,x.toFloat())
    @JvmStatic fun narrowCard(a:Context)=a.resources.displayMetrics.widthPixels/maxOf(1,dp(a,100)).toFloat()*100<420
    @JvmStatic fun cardLogicalWidth(a:Context,mode:Int):Int{
        val density=maxOf(.01f,dp(a,100)/100f)
        val w=Math.round(a.resources.displayMetrics.widthPixels/density)-28
        return maxOf(100,if(mode==0)(w-7)/2 else w)
    }
    @JvmStatic @JvmOverloads fun logoHeight(a:Context,mode:Int=0)=logoHeightForWidth(mode,cardLogicalWidth(a,mode))
    @JvmStatic fun logoHeightForWidth(mode:Int,width:Int)=when(mode){
        1->maxOf(60,minOf(94,Math.round(width*.23f)))
        2->maxOf(150,minOf(270,Math.round(width*.79f)))
        else->maxOf(92,minOf(186,width-10))
    }
    @JvmStatic fun footerHeight(a:Context)=maxOf(48,Math.ceil(100.0*touch(a)/maxOf(1,dp(a,100))).toInt())
    @JvmStatic fun concentric(a:Context,outer:Float,inset:Float)=if(a is MainActivity)a.innerRadius(outer,inset) else maxOf(0f,outer-inset)
    @JvmStatic fun shape(a:Context,fill:Int,stroke:Int,radius:Int):Drawable{
        if(a is MainActivity&&a.data!=null)return a.bg(fill,stroke,radius.toFloat())
        return GradientDrawable().apply{setColor(fill);cornerRadius=dp(a,radius).toFloat();if(stroke!=0)setStroke(dp(a,1),stroke)}
    }
    @JvmStatic fun press(a:Activity,v:View){if(a is MainActivity)a.pressFeedback(v)}
    @JvmStatic fun animateSheetIn(a:Activity,v:View){
        if(a is MainActivity&&!a.data.reduceMotion){v.translationY=dp(a,30).toFloat();v.alpha=1f;v.animate().translationY(0f).setDuration(200).setInterpolator(android.view.animation.DecelerateInterpolator()).start()}
    }
    @JvmStatic fun t(a:Activity,text:String?,size:Int,color:Int,bold:Boolean):TextView=TextView(a).apply{
        this.text=text;setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(a,size).toFloat());setTextColor(color)
        if(a is MainActivity)typeface=if(bold)AppTypography.bold(a,a.data.bodyFont)else AppTypography.body(a,a.data.bodyFont)
        else if(bold)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }
    @JvmStatic fun button(a:Activity,text:String,primary:Boolean,fn:Runnable):Button=Button(a).apply{
        setText(UiLabels.titleCase(text));isAllCaps=false;setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(a,14).toFloat())
        typeface=if(a is MainActivity)AppTypography.bold(a,a.data.bodyFont)else Typeface.create("sans-serif-medium",0)
        val ink=if(primary)ON_ACCENT else TEXT
        setTextColor(ink);minHeight=touch(a);setPadding(dp(a,8),dp(a,7),dp(a,8),dp(a,7))
        background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,if(primary)GOLD else PANEL,if(primary)0 else LINE,12),null)
        IconGlyph.buttonIcon(text)?.let{contentDescription=text;IconGlyph.apply(this,it,ink,18,true)}
        setOnClickListener{fn.run()};press(a,this)
    }
    @JvmStatic fun iconAction(a:Activity,icon:String,label:String,fn:Runnable):View=t(a,"",14,GOLD,false).apply{
        gravity=Gravity.CENTER;contentDescription=label
        background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,PANEL,LINE,12),null)
        IconGlyph.apply(this,icon,GOLD,22,false);setOnClickListener{fn.run()};isFocusable=true;press(a,this)
    }
    @JvmStatic fun watchText(field:EditText,changed:Runnable){
        field.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){changed.run()}
            override fun afterTextChanged(e:Editable?){}
        })
    }
    @JvmStatic fun clearableField(a:Activity,field:EditText):FrameLayout{
        val shell=FrameLayout(a);val old=field.background;field.setBackgroundColor(Color.TRANSPARENT);shell.background=old
        val left=field.paddingLeft;val top=field.paddingTop;val right=field.paddingRight;val bottom=field.paddingBottom
        shell.addView(field,FrameLayout.LayoutParams(-1,-1))
        val clear=compactText(a,"",13,MUTED,true).apply{
            gravity=Gravity.CENTER;IconGlyph.apply(this,"x",MUTED,20,false);contentDescription="Clear search";isFocusable=true
            setOnClickListener{field.setText("");field.requestFocus()}
        }
        shell.addView(clear,FrameLayout.LayoutParams(touch(a),-1,Gravity.END or Gravity.CENTER_VERTICAL))
        val paint=Runnable{
            val has=field.length()>0;clear.visibility=if(has)View.VISIBLE else View.GONE
            val r=if(has)touch(a)+dp(a,2)else right
            if(field.paddingRight!=r)field.setPadding(left,top,r,bottom)
        }
        watchText(field,paint);paint.run();return shell
    }
    @JvmStatic fun placeIcon(row:LinearLayout,v:View){row.addView(v,LinearLayout.LayoutParams(touch(row.context),touch(row.context)))}
    @JvmStatic fun cardTitleHeight(a:Context):Int{
        val p=android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply{
            textSize=dp(a,13).toFloat();typeface=if(a is MainActivity)AppTypography.bold(a,a.data.bodyFont)else Typeface.create("sans-serif-medium",Typeface.NORMAL)
        }
        val fm=p.fontMetricsInt
        return maxOf(dp(a,CARD_TITLE),2*(fm.descent-fm.ascent)-dp(a,1)+dp(a,1))
    }
    @JvmStatic fun titleHeight(a:Context,mode:Int)=if(mode==1)maxOf(dp(a,18),cardTitleHeight(a)/2)else cardTitleHeight(a)
    @JvmStatic @JvmOverloads fun cardHeight(a:Context,mode:Int=0)=dp(a,CARD_PAD)*2+dp(a,logoHeight(a,mode))+titleHeight(a,mode)+dp(a,footerHeight(a))+dp(a,CARD_GAP)*2
    @JvmStatic fun compactText(a:Activity,text:String?,size:Int,color:Int,bold:Boolean)=t(a,text,size,color,bold).apply{
        includeFontPadding=false;gravity=Gravity.CENTER_VERTICAL;isSingleLine=true;ellipsize=TextUtils.TruncateAt.END
    }
    class CardShimmer @JvmOverloads constructor(a:Activity,still:Boolean,mode:Int=0):ScriptCardSkeleton(a,still,mode)
    @JvmStatic fun authorLink(label:TextView,raw:String,a:Activity,data:GrimoireData,use:Consumer<JSONArray>,save:Consumer<JSONArray>)=
        ScriptDetailController.authorLink(label,raw,a,data,use,save)
    class ScriptCard @JvmOverloads constructor(a:Activity,data:GrimoireData,use:Consumer<JSONArray>,save:Consumer<JSONArray>,
        refresh:Runnable?,onUse:Runnable?,mode:Int=0):NativeScriptCard(a,data,use,save,refresh,onUse,mode)
    @JvmStatic fun cleanNote(text:String?)=ScriptCatalogueData.cleanNote(text)
    @JvmStatic fun tagLabels(value:Any?)=ScriptCatalogueData.tagLabels(value)
    @JvmStatic fun canonicalSource(m:JSONObject)=ScriptCatalogueData.canonicalSource(m)
    @JvmStatic fun catalogueScript(item:JSONObject)=ScriptCatalogueData.catalogueScript(item)
    @JvmStatic fun officialEdition(title:String?)=ScriptCatalogueData.officialEdition(title)
    @JvmStatic fun officialScript(data:GrimoireData,edition:String)=ScriptCatalogueData.officialScript(data,edition)
    @JvmStatic fun sameOfficial(data:GrimoireData,script:JSONArray?,edition:String?)=ScriptCatalogueData.sameOfficial(data,script,edition)
    @JvmStatic fun officialSaved(data:GrimoireData,edition:String?)=ScriptCatalogueData.officialSaved(data,edition)
    @JvmStatic fun setOfficialSaved(data:GrimoireData,edition:String?,saved:Boolean)=ScriptCatalogueData.setOfficialSaved(data,edition,saved)
    @JvmStatic fun saved(data:GrimoireData,script:JSONArray?)=ScriptCatalogueData.saved(data,script)
    @JvmStatic fun unsave(data:GrimoireData,script:JSONArray)=ScriptCatalogueData.unsave(data,script)
    @JvmStatic fun styleSave(v:TextView,state:Boolean)=ScriptCatalogueData.styleSave(v,state)
    @JvmStatic fun saveIcon(a:Activity,data:GrimoireData,script:JSONArray?,save:Consumer<JSONArray>,after:Runnable?)=
        ScriptCatalogueData.saveIcon(a,data,script,save,after)
    @JvmStatic fun localItem(data:GrimoireData,script:JSONArray)=ScriptCatalogueData.localItem(data,script)
    @JvmStatic fun inferType(data:GrimoireData,script:JSONArray)=ScriptCatalogueData.inferType(data,script)
    @JvmStatic fun roleArt(a:Activity,r:RoleLine):Bitmap?{
        val evil=r.team=="demon"||r.team=="minion"
        for(suffix in listOf(if(evil)"_e.webp" else "_g.webp",if(evil)"_g.webp" else "_e.webp",".webp",".png")){
            try{a.assets.open("characters/"+r.id+suffix).use{BitmapFactory.decodeStream(it)?.let{return it}}}catch(_:Exception){}
        }
        return null
    }
    @JvmStatic fun sampledRoleArt(a:Activity,role:RoleLine,width:Int,height:Int):Bitmap?{
        val evil=role.team=="demon"||role.team=="minion"
        if(a is MainActivity&&a.data!=null)return a.data.scriptRoleArtAt(role.id,evil,width,height,role.raw)
        val original=roleArt(a,role);val sampled=RoleArtSampler.fit(original,width,height,true)
        if(original!=null&&original!==sampled&&!original.isRecycled)original.recycle()
        return sampled
    }
    @JvmStatic fun detailRole(a:Activity,role:RoleLine):View{
        val row=row(a);row.gravity=Gravity.TOP
        val bitmap=sampledRoleArt(a,role,dp(a,48),dp(a,52))
        val icon=ImageView(a).apply{scaleType=ImageView.ScaleType.FIT_CENTER;if(bitmap!=null)setImageBitmap(bitmap)}
        if(bitmap==null&&a is MainActivity)RoleArtwork.bind(icon,a.data,role.raw)
        icon.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        row.addView(icon,LinearLayout.LayoutParams(dp(a,48),dp(a,52)))
        val copy=column(a).apply{setPadding(dp(a,5),0,dp(a,2),0)}
        val light=Color.red(BG)>160
        val color=if(role.team=="minion"||role.team=="demon") (if(light)0xff972b35.toInt()else 0xffef9da4.toInt()) else (if(light)0xff245b85.toInt()else 0xffa7caff.toInt())
        add(copy,t(a,role.name,13,color,true),0);add(copy,t(a,role.ability,12,TEXT,false),2)
        row.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
        if(a is MainActivity){row.isFocusable=true;row.isClickable=true;row.contentDescription="Read "+role.name+" character";row.setOnClickListener{CharacterPanel.show(a,publicRole(a.data,role),null,null)}}
        return row
    }
    @JvmStatic fun column(a:Activity)=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL}
    @JvmStatic fun row(a:Activity)=LinearLayout(a).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}

    class SectionHeading(@JvmField val activity:Activity):LinearLayout(activity){
        @JvmField val label=t(activity,"",15,GOLD,true)
        @JvmField val count=compactText(activity,"",12,MUTED,false)
        @JvmField val rule=View(activity)
        init{
            orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            label.maxLines=2;label.includeFontPadding=false;if(Build.VERSION.SDK_INT>=28)label.isAccessibilityHeading=true
            addView(label,LayoutParams(-2,-2));rule.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(rule,LayoutParams(0,maxOf(1,dp(activity,1)),1f).apply{leftMargin=dp(activity,8);rightMargin=dp(activity,6)})
            count.gravity=Gravity.CENTER_VERTICAL;addView(count,LayoutParams(-2,-2))
        }
        fun bind(title:String,glyph:String?,trailing:String?,color:Int){
            val ink=if(CharacterTypeArtwork.teamForLabel(title)=="loric")TravellerInk.loricColor() else color
            label.text=title;label.setTextColor(ink);label.setCompoundDrawables(null,null,null,null)
            if(!CharacterTypeArtwork.applyHeader(label,title,dp(activity,29),dp(activity,6))&&!glyph.isNullOrEmpty())IconGlyph.apply(label,glyph,ink,18,true)
            label.gravity=Gravity.START or Gravity.CENTER_VERTICAL;label.contentDescription=title
            rule.setBackgroundColor(LINE);count.text=trailing.orEmpty();count.visibility=if(trailing.isNullOrEmpty())GONE else VISIBLE
        }
    }
    @JvmStatic fun sectionHeading(a:Activity,label:String,glyph:String?,trailing:String?,color:Int)=SectionHeading(a).apply{bind(label,glyph,trailing,color)}
    @JvmStatic fun sectionRule(a:Activity):View=View(a).apply{
        setBackgroundColor(LINE);layoutParams=LinearLayout.LayoutParams(-1,maxOf(1,dp(a,1)));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    @JvmStatic fun add(l:LinearLayout,v:View,margin:Int){l.addView(v,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(l.context,margin)})}
    @JvmStatic fun pair(r:LinearLayout,left:View,right:View){
        r.addView(left,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(r.context,7)})
        r.addView(right,LinearLayout.LayoutParams(0,-2,1f))
    }
    @JvmStatic fun field(a:Activity,hint:String):EditText=EditText(a).apply{
        setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(a,15).toFloat());if(a is MainActivity)typeface=AppTypography.body(a,a.data.bodyFont)
        isSingleLine=true;setHint(hint);setHintTextColor(MUTED);setTextColor(TEXT)
        setPadding(dp(a,13),dp(a,10),dp(a,13),dp(a,10));minHeight=touch(a);background=shape(a,PANEL,LINE,12)
    }
    @JvmStatic fun restyle(a:Activity,b:Button,selected:Boolean){
        b.setTextColor(if(selected)ON_ACCENT else TEXT);b.isSelected=selected
        b.background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,if(selected)GOLD else PANEL,if(selected)0 else LINE,12),null)
    }
    @JvmStatic fun dragHandle(a:Activity):View=FrameLayout(a).apply{
        val mark=View(a).apply{background=shape(a,GOLD,0,4)}
        addView(mark,FrameLayout.LayoutParams(dp(a,36),dp(a,4),Gravity.CENTER))
    }
    @JvmStatic @JvmOverloads fun bindSheetGesture(a:Activity,d:Dialog,panel:View,handle:View,registerBack:Boolean=true)=ScriptWindows.bindGesture(a,d,panel,handle,registerBack)
    class Choice(@JvmField val a:Activity,@JvmField val caption:String,vararg vals:String){
        @JvmField val vals=Array(vals.size){vals[it]}
        @JvmField val view=button(a,"",false,Runnable{open()})
        @JvmField var index=0
        init{refresh()}
        fun refresh(){view.text=vals[index];IconGlyph.apply(view,if(vals.size<=3)"refresh-cw" else "chevron-down",TEXT,16,true)
            view.contentDescription=caption+": "+vals[index]+if(vals.size<=3)", tap to cycle" else ""}
        fun getSelectedItemPosition()=index
        fun open(){
            if(vals.size<=3){index=ExpressiveChoices.next(index,vals.size);refresh()}
            else ExpressiveChoices.chooseFloating(a,view,caption,vals,null,index){i->index=i;refresh()}
        }
    }
    class Toggle(@JvmField val a:Activity,@JvmField val text:String){
        @JvmField val view:View
        @JvmField var state=false
        @JvmField val custom:MainActivity.NativeToggle?
        @JvmField val platform:Switch?
        init{
            if(a is MainActivity){custom=a.NativeToggle(a,text,false){state=it};platform=null;view=custom}
            else{custom=null;platform=Switch(a).apply{minHeight=touch(a);setTextColor(TEXT);setPadding(space(a,12),0,space(a,12),0);background=shape(a,PANEL,LINE,12);setOnCheckedChangeListener{_,checked->state=checked}};view=platform}
            refresh()
        }
        fun refresh(){
            val description=text+if(state)", enabled" else ", disabled"
            if(custom!=null){custom.checked=state;custom.track.animateTo(state);custom.contentDescription=description;custom.invalidate()}
            else platform?.apply{setText(this@Toggle.text);isChecked=state;contentDescription=description}
        }
        fun viewAlphaPulse(){view.alpha=.86f;view.animate().alpha(1f).setDuration(145).start()}
        fun isChecked()=state
    }
    @JvmStatic fun enc(s:String?)=try{URLEncoder.encode(s,"UTF-8")}catch(_:Exception){""}
    @JvmStatic fun get(v:EditText)=v.text.toString().trim{it<=' '}
    @JvmStatic fun toast(a:Activity,s:String){if(a is MainActivity)a.toast(s)else Toast.makeText(a,s,Toast.LENGTH_SHORT).show()}
    @JvmStatic fun open(a:Activity,url:String){try{a.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}catch(_:Exception){toast(a,"No browser is available.")}}
    @JvmStatic fun dismissWindowsForNavigation(a:Activity)=ScriptWindows.dismissForNavigation(a)
    @JvmStatic fun detailLogicalWidth(a:Activity):Float{
        val scale=if(a is MainActivity)a.uiScale()else 1f
        return a.resources.displayMetrics.widthPixels/maxOf(.01f,a.resources.displayMetrics.density*scale)
    }
    @JvmStatic fun transparentScriptWindow(w:android.view.Window?)=ScriptWindows.transparent(w)
    /** The native shell may be inline or a dialog; its lifecycle is shared. */
    class Window private constructor(@JvmField val a:Activity,heading:String,sheet:Boolean,maxSheetDp:Int,@JvmField val pane:AdaptiveCataloguePane?,key:String?){
        private val shell=ScriptWindowShell(a,heading,sheet,maxSheetDp,pane,key)
        @JvmField val d=shell.dialog
        @JvmField val root=shell.rootLayout
        @JvmField val head=shell.headerLayout
        @JvmField val body=shell.bodyLayout
        @JvmField val scroll=shell.scrollView
        @JvmField val title=shell.titleView
        constructor(a:Activity,heading:String):this(a,heading,false,620,null,null)
        constructor(a:Activity,heading:String,sheet:Boolean):this(a,heading,sheet,620,null,null)
        constructor(a:Activity,heading:String,sheet:Boolean,maxSheetDp:Int):this(a,heading,sheet,maxSheetDp,null,null)
        constructor(a:MainActivity,heading:String,pane:AdaptiveCataloguePane?,key:String?):this(a,heading,false,620,pane,key)
        fun showing()=shell.showing()
        fun dismiss()=shell.dismiss()
        fun onDismiss(action:Runnable)=shell.onDismiss(action)
    }
    @JvmStatic fun explore(a:Activity,data:GrimoireData,use:Consumer<JSONArray>,save:Consumer<JSONArray>){
        Explorer(a,data,use,save,null,null).start()
    }
    @JvmStatic fun exploreInline(a:Activity,data:GrimoireData,host:LinearLayout,use:Consumer<JSONArray>,save:Consumer<JSONArray>,importAction:Runnable?){
        val pane=if(a is MainActivity)AdaptiveCataloguePane.mount(a,host,"scripts:discover","Script reference")else null
        Explorer(a,data,use,save,pane?.list?:host,importAction).start()
    }
    class CataloguePage(key:String,page:Int,count:Int,previous:String?,next:String?,prefix:List<String>,storedAt:Long):
        NativeCataloguePage(key,page,count,previous,next,prefix,storedAt)
    class CatalogueCache:NativeCatalogueCache(){
        companion object{@JvmStatic fun capacity(viewport:Int,rowHeight:Int)=NativeCatalogueCache.capacity(viewport,rowHeight)}
    }
    @JvmField val CATALOGUE_CACHE=CatalogueCache()
    class ExplorerState(search:String,author:String,include:String,exclude:String,mono:Boolean,homebrew:Boolean,
                        type:Int,sort:Int,query:String,url:String,page:Int,scroll:Int):
        NativeExplorerState(search,author,include,exclude,mono,homebrew,type,sort,query,url,page,scroll)
    @JvmField var recentInlineExplorer:ExplorerState?=null
    @JvmStatic fun saveAdaptiveState(a:MainActivity,out:Bundle)=SavedScriptsController.saveAdaptiveState(a,out)
    @JvmStatic fun restoreAdaptiveState(a:MainActivity,input:Bundle)=SavedScriptsController.restoreAdaptiveState(a,input)
    fun interface CatalogueLoader{@Throws(Exception::class) fun load(url:String):JSONObject}
    class Explorer @JvmOverloads constructor(a:Activity,data:GrimoireData,use:Consumer<JSONArray>,save:Consumer<JSONArray>,
        host:LinearLayout?,importAction:Runnable?,loader:CatalogueLoader?=null):NativeCatalogueExplorer(a,data,use,save,host,importAction,loader){
        companion object{
            @JvmStatic fun pagesFor(count:Int)=NativeCatalogueExplorer.pagesFor(count)
            @JvmStatic fun numberedPages(page:Int,total:Int,capacity:Int)=NativeCatalogueExplorer.numberedPages(page,total,capacity)
        }
    }
    @JvmStatic fun catalogueLogo(a:Activity,title:String,edition:String?):View=
        ScriptIdentity.logoForTheme(a,if(edition.isNullOrEmpty())title else ScriptIdentity.officialTitle(edition),Color.red(BG)>160)
    @JvmStatic fun scriptLogo(a:Activity,title:String,edition:String?):View=
        ScriptIdentity.logo(a,if(edition.isNullOrEmpty())title else ScriptIdentity.officialTitle(edition))
    @JvmStatic fun detailHeroHeight(a:Activity,logo:View,body:LinearLayout):Int{
        val width=maxOf(1,a.resources.displayMetrics.widthPixels-body.paddingLeft-body.paddingRight)
        var height=Math.round(width*.78f)
        if(logo is ImageView){val art=logo.drawable;if(art!=null&&art.intrinsicWidth>0&&art.intrinsicHeight>0)height=Math.round(width*(art.intrinsicHeight/art.intrinsicWidth.toFloat()))}
        val floor=dp(a,160);val ceiling=minOf(dp(a,300),Math.round(a.resources.displayMetrics.heightPixels*.34f))
        return maxOf(1,minOf(maxOf(floor,height),maxOf(dp(a,128),ceiling)))
    }
    class TagWrap(a:Activity):NativeTagWrap(a)
    class DescriptionBlock(a:Activity):NativeDescriptionBlock(a)
    class SheetPageView(a:Activity,interactive:Boolean):NativeSheetPageView(a,interactive)
    class SheetViewer(a:Activity,interactive:Boolean):NativeSheetViewer(a,interactive)
    @JvmStatic fun openSheetZoom(a:Activity,pages:List<Picture>,page:Int){
        if(pages.isEmpty())return
        val w=Window(a,"Script preview");w.root.removeView(w.scroll)
        val viewer=SheetViewer(a,true);w.root.addView(viewer,LinearLayout.LayoutParams(-1,0,1f));viewer.setPages(pages,page,true)
    }
    @JvmStatic fun renderViewerRoles(h:MainActivity,parent:LinearLayout,lines:List<RoleLine>,viewer:CharacterViewer)=
        ScriptDetailController.renderViewerRoles(h,parent,lines,viewer)
    @JvmStatic fun showCharacterReference(a:Activity,lines:List<RoleLine>)=ScriptDetailController.showCharacterReference(a,lines)
    class RosterOverview @JvmOverloads constructor(a:Activity,lines:List<RoleLine>,initialCap:Int,abilities:Boolean=true):NativeRosterOverview(a,lines,initialCap,abilities)
    @JvmStatic @JvmOverloads fun overviewRole(a:Activity,role:RoleLine,abilities:Boolean=true)=ScriptDetailController.overviewRole(a,role,abilities)
    @JvmStatic fun catalogueDetail(source:View,a:Activity,data:GrimoireData,item:JSONObject,result:JSONArray,edition:String?,
                                  use:Consumer<JSONArray>,save:Consumer<JSONArray>,refresh:Runnable?,onUse:Runnable?){
        detail(a,data,item,result,edition,use,save,refresh,onUse,AdaptiveCataloguePane.of(source))
    }
    @JvmStatic @JvmOverloads fun detail(a:Activity,data:GrimoireData,item:JSONObject,result:JSONArray,edition:String?,
                use:Consumer<JSONArray>,save:Consumer<JSONArray>,refresh:Runnable?,onUse:Runnable?,pane:AdaptiveCataloguePane?=null,
                paneKey:String=GrimoireData.scriptIdentity(result))=
        ScriptDetailController.detail(a,data,item,result,edition,use,save,refresh,onUse,pane,paneKey)
    @JvmStatic fun showComments(a:Activity,source:String,version:String,cached:BotcPublicDetails?,inline:JSONArray?)=
        ScriptDetailController.showComments(a,source,version,cached,inline)
    class SavedCatalogueRow(a:Activity):LinearLayout(a){
        @JvmField var inlineList=false
        init{orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    }
    @JvmStatic fun savedInline(a:Activity,data:GrimoireData,host:LinearLayout,use:Consumer<JSONArray>,save:Consumer<JSONArray>,manage:Runnable)=
        SavedScriptsController.render(a,data,host,use,save,manage)
    @JvmStatic fun openSetupSheet(a:MainActivity,data:GrimoireData,script:JSONArray)=ScriptExportController.openSetupSheet(a,data,script)
    @JvmStatic fun openPdfPreview(a:Activity,data:GrimoireData,source:JSONArray,options:PdfExportOptions.Selection)=
        ScriptExportController.openPdfPreview(a,data,source,options)
    @JvmStatic fun openPdfPreview(a:Activity,data:GrimoireData,source:JSONArray,options:PdfExportOptions.Selection,caption:String)=
        ScriptExportController.openPdfPreview(a,data,source,options,caption)
    @JvmStatic fun openScript(a:Activity,data:GrimoireData,script:JSONArray)=ScriptExportController.openScript(a,data,script)
    @JvmStatic fun showPdfFallback(a:Activity,view:Window,uri:Uri,bytes:ByteArray,filename:String)=ScriptExportController.showPdfFallback(a,view,uri,bytes,filename)
    @JvmField val META_KEYS=ScriptExportCodec.META_KEYS
    @JvmField val ROLE_KEYS=ScriptExportCodec.ROLE_KEYS
    @JvmStatic fun meta(arr:JSONArray)=ScriptExportCodec.meta(arr)
    @JvmStatic fun prependMeta(arr:JSONArray,m:JSONObject)=ScriptExportCodec.prependMeta(arr,m)
    @JvmStatic fun cleanStrings(a:JSONArray?)=ScriptExportCodec.cleanStrings(a)
    @JvmStatic fun cleanField(k:String,v:Any?,isMeta:Boolean)=ScriptExportCodec.cleanField(k,v,isMeta)
    @JvmStatic fun publicOnly(source:JSONArray?)=ScriptExportCodec.publicOnly(source)
    @JvmStatic fun exportScript(source:JSONArray?)=ScriptExportCodec.exportScript(source)
    @JvmStatic fun safe(name:String)=ScriptExportCodec.safe(name)
    @JvmStatic fun share(a:Activity,data:GrimoireData,source:JSONArray)=ScriptExportController.share(a,data,source)
    @JvmStatic fun qr(h:MainActivity,data:GrimoireData,source:JSONArray)=ScriptExportController.qr(h,data,source,false)
    @JvmStatic fun qrFromSetup(h:MainActivity,data:GrimoireData,source:JSONArray)=ScriptExportController.qr(h,data,source,true)
    @JvmStatic fun exportGame(h:MainActivity,data:GrimoireData)=ScriptExportController.exportGame(h,data)
    @JvmStatic fun grimExport(data:GrimoireData)=ScriptExportCodec.grimExport(data)
    class RoleLine @JvmOverloads constructor(@JvmField val id:String,@JvmField val name:String,@JvmField val team:String,
        @JvmField val ability:String,raw:JSONObject=JSONObject()){
        @JvmField val raw=GrimoireData.cloneObj(raw)
    }
    @JvmStatic fun publicRole(data:GrimoireData,line:RoleLine)=ScriptExportCodec.publicRole(data,line)
    @JvmStatic fun roleLines(data:GrimoireData,script:JSONArray)=ScriptExportCodec.roleLines(data,script)
    @JvmStatic @Throws(IOException::class) fun pdfDocument(a:Activity,roles:List<RoleLine>,meta:JSONObject)=ScriptExportController.pdfDocument(a,roles,meta)
    @JvmStatic @JvmOverloads @Throws(IOException::class) fun pdfDocument(a:Activity,roles:List<RoleLine>,meta:JSONObject,theme:String,style:String,print:Boolean=false)=
        ScriptExportController.pdfDocument(a,roles,meta,theme,style,print)
}
