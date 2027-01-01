package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.os.SystemClock
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.ViewConfiguration
import android.view.MotionEvent
import kotlin.math.abs
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.function.Consumer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Native information/reminder workshop. Player handoffs are exclusively TokenReveal;
 * this catalogue never introduces actual/shown dual-role tokens into the private reveal. */
internal object TokenStudio {
    private const val GOLD=0xffe5c17b.toInt()
    private const val INK=0xff271a25.toInt()
    private const val IVORY=0xfff4e4bc.toInt()
    private const val TEXT=0xfff5eff9.toInt()
    private const val MUTED=0xffc1accd.toInt()
    private const val PURPLE=0xff29163e.toInt()
    private const val BG=0xff12081c.toInt()
    private const val LINE=0xff5a3d73.toInt()
    private fun px(h:MainActivity,n:Int)=h.dp(n.toFloat())

    @JvmStatic fun paper(h:MainActivity):GradientDrawable =
        h.gradient(0xfffff7da.toInt(),0xffd9ba7e.toInt(),19f,0xff8c6432.toInt()).apply{setStroke(px(h,2),0xff8c6432.toInt())}
    @JvmStatic fun leather(h:MainActivity):GradientDrawable =
        h.gradient(0xff54376f.toInt(),0xff1c0d2e.toInt(),17f,0xff76568d.toInt())
    @JvmStatic fun label(h:MainActivity,s:String,size:Int,color:Int,bold:Boolean):TextView =
        h.text(s,size.toFloat(),color,false).apply{if(bold)typeface=Typeface.create("sans-serif-medium",0)}
    @JvmStatic fun line(h:MainActivity,l:LinearLayout,name:String,detail:String){
        h.add(l,label(h,name,15,MainActivity.GOLD,true),-1,-2,5)
        if(detail.isNotEmpty())h.add(l,label(h,detail,12,MainActivity.MUTED,false),-1,-2,8)
    }
    @JvmStatic fun pair(h:MainActivity,parent:LinearLayout,a:View,b:View,margin:Int){
        val row=h.row();h.weighted(row,a,3);h.weighted(row,b,3);h.add(parent,row,-1,-2,margin)
    }
    @JvmStatic fun scrollBody(h:MainActivity,root:LinearLayout,body:LinearLayout){
        root.addView(h.scroll(body),LinearLayout.LayoutParams(-1,0,1f))
    }
    // Java String.trim() removes only characters <= U+0020. Preserve legacy labels exactly.
    @JvmStatic fun clean(s:String?,limit:Int):String {
        val value=s?.trim{it<=' '}?:""
        return value.substring(0,min(value.length,limit))
    }
    @JvmStatic fun get(e:EditText,limit:Int)=clean(e.text.toString(),limit)
    @JvmStatic fun field(h:MainActivity,hint:String,text:String,limit:Int,multiline:Boolean):EditText {
        val e=h.edit(hint,text);e.filters=arrayOf(InputFilter.LengthFilter(limit))
        if(multiline){e.setSingleLine(false);e.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;e.minLines=2;e.gravity=Gravity.TOP or Gravity.START}
        return e
    }
    @JvmStatic fun replace(arr:JSONArray,i:Int,value:Any?){
        try{if(i<0)arr.put(value) else arr.put(i,value)}catch(e:JSONException){throw IllegalStateException(e)}
    }
    @JvmStatic fun remove(h:MainActivity,kind:String,fn:Runnable){
        h.openBottom("Delete $kind?",280){root->
            h.add(root,label(h,"Placed tokens will stay unchanged.",14,MUTED,false),-1,-2,12)
            h.add(root,h.pill("Delete",true){h.data.checkpoint();fn.run()},-1,48,7)
            h.add(root,h.pill("Keep",false){studio(h,h.data,kind=="information card")},-1,48,0)
        }
    }
    @JvmStatic fun chip(h:MainActivity,value:String):TextView =
        label(h,value,12,INK,true).apply{
            gravity=Gravity.CENTER;setPadding(px(h,8),px(h,6),px(h,8),px(h,6))
            background=paper(h);elevation=px(h,3).toFloat();minHeight=px(h,38)
        }
    @JvmStatic fun studio(h:MainActivity,data:GrimoireData)=studio(h,data,false)
    @JvmStatic fun studio(h:MainActivity,data:GrimoireData,cards:Boolean){
        if(cards){quickHub(h,data);return}
        h.openBottom("Custom Reminders",760){root->
            val body=h.vertical();body.setPadding(px(h,2),px(h,4),px(h,2),px(h,12));scrollBody(h,root,body)
            line(h,body,"YOUR REMINDER TOKENS","")
            h.add(body,h.pill("＋  New reminder",true){editReminder(h,data,-1)},-1,48,10)
            if(data.customReminders.length()==0){
                val blank=h.card();h.add(blank,label(h,"Empty token tray",17,TEXT,true),-1,-2,5)
                h.add(blank,label(h,"No custom reminders",13,MUTED,false),-1,-2,0);h.add(body,blank,-1,-2,8)
            }
            for(index in 0 until data.customReminders.length()){
                val item=data.customReminders.optJSONObject(index)?:continue
                val value=item.optString("text")
                val tile=h.row();tile.setPadding(px(h,10),px(h,8),px(h,8),px(h,8));tile.background=leather(h)
                val detail=h.vertical();h.add(detail,chip(h,value),-1,-2,0)
                tile.addView(detail,LinearLayout.LayoutParams(0,-2,1f))
                tile.addView(h.icon("✎","Edit $value"){editReminder(h,data,index)},h.lp(48,48))
                tile.addView(h.icon("×","Delete $value"){remove(h,"reminder",Runnable{data.customReminders.remove(index);data.save();studio(h,data,false)})},h.lp(48,48))
                h.add(body,tile,-1,-2,8)
                if(data.players.isNotEmpty()){
                    val place=h.pill("Place on grimoire",false){place(h,data,value)}
                    place.contentDescription="Place $value on grimoire";h.add(body,place,-1,48,8)
                }
            }
        }
    }
    @JvmStatic fun editReminder(h:MainActivity,data:GrimoireData,index:Int){
        val old=if(index<0)null else data.customReminders.optJSONObject(index)
        val value=old?.optString("text")?:""
        h.openBottom(if(index<0)"New reminder" else "Edit reminder",440){root->
            val body=h.vertical();scrollBody(h,root,body);line(h,body,"TOKEN LABEL","45 characters max")
            val e=field(h,"e.g. Knows",value,45,false);h.add(body,e,-1,48,12)
            val preview=chip(h,value.ifEmpty{"YOUR TOKEN"});h.add(body,preview,-1,72,12)
            h.watch(e){s->preview.text=s.ifEmpty{"YOUR TOKEN"}}
            h.add(body,h.pill("Save reminder",true){
                val v=get(e,45)
                if(v.isEmpty()){h.toast("Enter a reminder name");return@pill}
                val item=JSONObject();GrimoireData.put(item,"text",v);replace(data.customReminders,index,item);data.save();studio(h,data,false)
            },-1,48,4)
        }
    }
    @JvmStatic fun place(h:MainActivity,data:GrimoireData,value:String){
        h.openBottom("Place reminder",650){root->
            val l=h.vertical();scrollBody(h,root,l);h.add(l,chip(h,value),-1,52,12)
            h.add(l,h.pill("Place in unassigned token tray",true){data.orphan.add(GrimoireData.Reminder(value,"",0xffd9c89b.toInt()));data.save();h.showBoard()},-1,48,10)
            for(p in data.players)h.add(l,h.pillRaw(p.name,false){p.reminders.add(GrimoireData.Reminder(value,"",0xffd9c89b.toInt()));data.save();h.showBoard()},-1,48,5)
        }
    }
    // Original Pocket-Grimoire catalogue, retained exactly.
    @JvmField val UPSTREAM_MESSAGES=arrayOf("This is the Demon","These are your Minions","These characters are not in play","This character selected you","This player is","You are","Use your ability?","Make a choice","Did you nominate today?","Did you vote today?")
    @JvmStatic fun info(h:MainActivity,data:GrimoireData)=showHub(h,data)
    @JvmStatic fun showHub(h:MainActivity,data:GrimoireData)=quickHub(h,data)
    private fun physicalCard(h:MainActivity,color:Int,selected:Boolean,reversible:Boolean=false)=InfoCardSurface(h,color,selected,"",false,reversible=reversible)
    @JvmStatic fun physicalCard(h:MainActivity,color:Int,selected:Boolean,phrase:String,ornate:Boolean):Drawable=InfoCardSurface(h,color,selected,phrase,ornate)
    @JvmStatic fun physicalCard(h:MainActivity,color:Int,selected:Boolean,phrase:String,ornate:Boolean,symbol:String):Drawable=InfoCardSurface(h,color,selected,phrase,ornate,symbol)
    @JvmStatic fun physicalCard(h:MainActivity,color:Int,selected:Boolean,phrase:String,ornate:Boolean,symbol:String,reversible:Boolean):Drawable=InfoCardSurface(h,color,selected,phrase,ornate,symbol,reversible)
    private fun emphasis(text:String):String {
        val q=text.lowercase(Locale.ROOT)
        return listOf("not in play","selected you","demon","minions","ability","nominate","vote","choice","player").firstOrNull{q.contains(it)}
            ?:if(q=="you are")"you" else ""
    }
    private var physicalFallback:Typeface?=null
    @JvmStatic fun infoTypeface(h:MainActivity):Typeface{
        val body=h.data.bodyFont
        if(AppTypography.normalizeFont(body) in listOf("Literata","Classic serif","Eczar","Lora"))return AppTypography.body(h,body)
        if(physicalFallback==null)physicalFallback=try{Typeface.createFromAsset(h.assets,"fonts/Eczar-Regular.ttf")}catch(_:Exception){Typeface.SERIF}
        return physicalFallback!!
    }
    @JvmStatic fun infoWords(h:MainActivity,phrase:String,uppercase:Boolean):CharSequence{
        val words=if(uppercase)phrase.uppercase(Locale.ROOT) else phrase
        if(InfoTextStyle.hasStyle(words))return InfoTextStyle.styled(words)
        val span=SpannableString(words);val emph=emphasis(phrase);val at=words.lowercase(Locale.ROOT).indexOf(emph)
        if(emph.isEmpty()||at<0)return span
        val face=Typeface.create(AppTypography.secondary(h,h.data.secondaryFont),Typeface.BOLD)
        span.setSpan(object:MetricAffectingSpan(){
            override fun updateDrawState(p:TextPaint){p.typeface=face;p.isFakeBoldText=true;p.textSize*=1.08f}
            override fun updateMeasureState(p:TextPaint)=updateDrawState(p)
        },at,at+emph.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(ForegroundColorSpan(0xffffe6ad.toInt()),at,at+emph.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }
    @JvmField val INFO_SWATCHES=intArrayOf(0xff174e7a.toInt(),0xff225b43.toInt(),0xff674189.toInt(),0xff751f31.toInt(),0xff80431a.toInt(),0xff52662f.toInt(),0xff3c556b.toInt(),0xff403346.toInt())
    @JvmField val INFO_SWATCH_NAMES=arrayOf("Midnight blue","Forest green","Amethyst","Oxblood","Burnished copper","Olive","Slate blue","Charcoal plum")
    @JvmStatic fun swatchIndex(card:JSONArray?):Int =
        if(card==null||card.length()<3)-1 else card.optInt(2,0).coerceIn(0,INFO_SWATCHES.lastIndex)
    @JvmStatic fun swatchColor(card:JSONArray?,fallbackPhrase:String):Int{
        val i=swatchIndex(card);if(i>=0)return INFO_SWATCHES[i]
        val inferred=infoColor(fallbackPhrase);return if(inferred==0)INFO_SWATCHES[0] else inferred
    }
    @JvmStatic fun initialSwatch(card:JSONArray?):Int{
        val i=swatchIndex(card);if(i>=0)return i
        val color=swatchColor(card,card?.optString(0)?:"")
        return INFO_SWATCHES.indexOf(color).coerceAtLeast(0)
    }
    /** Old two- and three-element cards default to automatic art on each side.
     * Explicit face IDs travel in the same saved JSONArray and backup. */
    @JvmStatic fun artworkId(card:JSONArray?,reverse:Boolean):String {
        val id=card?.optString(if(reverse)4 else 3,"auto")?:"auto"
        return InfoEngraving.normalizeChoice(id)
    }
    private fun artworkLabel(id:String)=InfoEngraving.choices().firstOrNull{it.id==id}?.label?:"Automatic"
    private fun chooseArtwork(h:MainActivity,phrase:String,face:String,current:String,onChoose:(String)->Unit){
        h.openBottom("$face Artwork",690){root->
            val body=h.vertical();scrollBody(h,root,body)
            val options=InfoEngraving.choices()
            val width=h.sheetWidthEstimateDp()
            val columns=if(width<350)2 else if(width>=510)4 else 3
            var row:LinearLayout?=null
            val size=if(h.resources.configuration.screenHeightDp<460)88 else 112
            for((i,option) in options.withIndex()){
                if(i%columns==0){row=h.row();h.add(body,row!!,-1,size,6)}
                val selected=option.id==current
                val tile=h.vertical();tile.gravity=Gravity.CENTER
                tile.setPadding(px(h,3),px(h,4),px(h,3),px(h,4))
                tile.background=h.bg(MainActivity.SURFACE,if(selected)MainActivity.GOLD else MainActivity.LINE,9f)
                tile.isSelected=selected;tile.contentDescription="Choose artwork: "+option.label
                tile.tag="info-art-option:"+option.id
                val art=InfoArtworkView(h);art.bind(phrase,option.id)
                if(option.id=="none"){
                    val mark=ImageView(h);mark.setImageDrawable(IconGlyph.drawable(h,"x",MainActivity.MUTED,26));mark.scaleType=ImageView.ScaleType.CENTER
                    h.add(tile,mark,-1,if(size==88)48 else 68,0)
                }else h.add(tile,art,-1,if(size==88)48 else 68,0)
                val name=h.text(option.label,11f,MainActivity.TEXT,false);name.gravity=Gravity.CENTER
                name.maxLines=2;name.ellipsize=TextUtils.TruncateAt.END
                h.add(tile,name,-1,-2,3)
                val cp=LinearLayout.LayoutParams(0,-1,1f)
                if(i%columns!=0)cp.leftMargin=px(h,5)
                row!!.addView(tile,cp)
                tile.isClickable=true;tile.setOnClickListener{h.haptic();onChoose(option.id);h.dismissUserSheet()}
                if(i==options.lastIndex)for(x in (i%columns+1) until columns)row!!.addView(View(h),LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=px(h,5)})
            }
            h.add(root,h.pill("Cancel",false,Runnable{h.dismissUserSheet()}),-1,48,5)
        }
    }
    class PigmentSlider(private val h:MainActivity,index:Int):SeekBar(h){
        init{
            SliderStyle.install(h,this);max=INFO_SWATCHES.lastIndex;progress=index
            progressDrawable=object:Drawable(){
                val p=Paint(Paint.ANTI_ALIAS_FLAG)
                override fun getIntrinsicHeight()=SliderStyle.track(h)
                override fun draw(c:Canvas){
                    val r=bounds;val cy=r.centerY().toFloat();val left=r.left.toFloat();val right=r.right.toFloat();val rad=SliderStyle.track(h)/2f
                    for(i in INFO_SWATCHES.indices){
                        val x=left+(right-left)*i/(INFO_SWATCHES.size-1f)
                        if(i<INFO_SWATCHES.lastIndex){
                            val next=left+(right-left)*(i+1)/(INFO_SWATCHES.size-1f)
                            p.strokeWidth=SliderStyle.track(h).toFloat();p.strokeCap=Paint.Cap.ROUND
                            p.shader=LinearGradient(x,cy,next,cy,INFO_SWATCHES[i],INFO_SWATCHES[i+1],Shader.TileMode.CLAMP)
                            c.drawLine(x,cy,next,cy,p);p.shader=null
                        }
                        p.color=INFO_SWATCHES[i];c.drawCircle(x,cy,rad,p)
                    }
                }
                override fun setAlpha(a:Int){}
                override fun setColorFilter(f:ColorFilter?){}
                @Deprecated("Deprecated by Android") override fun getOpacity()=PixelFormat.TRANSLUCENT
            }
            updateThumb(index)
        }
        fun updateThumb(index:Int){
            thumb=SliderStyle.thumb(h,INFO_SWATCHES[index]);thumbOffset=px(h,8)
            contentDescription="Information token colour: "+INFO_SWATCH_NAMES[index]
        }
    }
    private class QuickDraft {
        var front="";var back="";var custom=-1
        val attachments=LinkedHashSet<String>()
        val reversePreviews=HashSet<Int>()
        var scrollY=0;var bluffX=0;var infoX=0
        var bluffsExpanded=false;var revealNew=false
        fun selected(f:String,b:String,i:Int)=custom==i&&front==f&&back==b
    }
    private fun quickHub(h:MainActivity,d:GrimoireData,draft:QuickDraft=QuickDraft()){
        h.openBottom("Info",880){root->InfoHub(h,d,draft,root).mount()}
    }

    /** Owns one mounted Info surface; nested operations retain this instance,
     * scroll positions and existing cards. The model changes are checkpointed
     * before mutating exactly as in the pre-migration workshop. */
    private class InfoHub(val h:MainActivity,val d:GrimoireData,val draft:QuickDraft,val root:LinearLayout){
        private val estimate=h.sheetWidthEstimateDp()
        private val density=h.resources.displayMetrics.density
        private val layoutScale=h.layoutScale()
        private val available=if(!h.docked()&&h.adaptiveDialogWidthPx()>0)min(estimate,Math.round(h.adaptiveDialogWidthPx()/(density*max(1f,h.uiScale())))) else estimate
        private val physicalTarget=ceil(h.touchSize()/(density*layoutScale)).toInt()
        private val paneHeight=h.maxSheetHeight(h.docked())/(density*layoutScale)
        private val narrow=available<240
        private val shortWindow=h.resources.configuration.screenHeightDp<460||paneHeight<350
        private val wide=available>=600||shortWindow&&available>=340
        private val micro=shortWindow&&!wide&&available*density*layoutScale>=4*h.touchSize()+px(h,32)
        private val actionCell=if(shortWindow)max(physicalTarget,34) else max(62,physicalTarget)
        private val headerSize=if(shortWindow)max(physicalTarget,38) else max(48,physicalTarget)
        private val main=if(wide)h.row() else h.vertical()
        private val catalog=h.vertical()
        private val body=h.vertical()
        private val scroll=h.scroll(body)
        private val bluffSection=h.vertical()
        private val tokenSection=h.vertical()
        private val browseHeader=h.row()
        private val carousel=HorizontalScrollView(h)
        private val sets=h.row()
        private val width=max(152,(if(wide)(available*.59f).toInt() else available)-(if(h.uiPersonalization.infoSize("bluffs")==6)32 else 58))
        private val emptyKey="@empty-bluff"
        private val cards=LinkedHashMap<String,LinearLayout>()
        private val last=HashMap<String,List<String>>()
        private val tokenGrid=h.vertical()
        private val tokenCarousel=HorizontalScrollView(h)
        private val columns=h.row()
        private val rows=infoRows(h.resources.configuration.screenHeightDp,h.landscape())
        private val colWidth=max(146,min(232,((if(wide)h.sheetWidthEstimateDp()*.58f else h.sheetWidthEstimateDp().toFloat())*.63f).toInt()))
        private val fronts=ArrayList<String>();private val backs=ArrayList<String>();private val custom=ArrayList<Int>();private val tiles=ArrayList<TextView>();private val keys=ArrayList<String>()
        private val surfaces=ArrayList<View>()
        private var lastTapKey="";private var lastTapAt=0L
        private val footer=h.vertical()
        private val chips=h.row()
        private val chipScroll=HorizontalScrollView(h)
        private val chipViews=LinkedHashMap<String,View>()
        private val empty=h.text(if(shortWindow)"None" else "No attachments",12f,MainActivity.MUTED,false)
        private var attachmentField:View?=null
        private lateinit var bluffToggle:TextView
        private lateinit var show:TextView
        private lateinit var addCustom:LinearLayout
        private lateinit var editLayout:TextView
        private val resume=Runnable{if(h.restoreInfoParent())rebuildCatalog() else quickHub(h,d,draft)}
        private val remember=Runnable{draft.bluffX=carousel.scrollX;draft.scrollY=scroll.scrollY}
        private val revealBack=Runnable{remember.run();resume.run()}
        fun mount(){
            main.gravity=Gravity.TOP;root.addView(main,LinearLayout.LayoutParams(-1,0,1f))
            main.addView(catalog,LinearLayout.LayoutParams(if(wide)0 else -1,if(wide)-1 else 0,if(wide)if(shortWindow)1.25f else 1.45f else 1f))
            catalog.setPadding(0,px(h,if(shortWindow)2 else 4),if(wide)px(h,8) else 0,px(h,if(shortWindow)2 else 6))
            scroll.tag="info-vertical-scroll";scroll.isFillViewport=false
            browseHeader.gravity=Gravity.CENTER_VERTICAL;bluffSection.tag="info-bluff-section";tokenSection.tag="info-token-section"
            addCustom=h.playerManagerAction("plus","New Custom","Add custom info token",Runnable{quickEdit(h,d,-1,draft,resume)})
            addCustom.tag="info-custom-action"
            h.add(bluffSection,browseHeader,-1,headerSize,if(shortWindow)3 else 8)
            catalog.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            mountBluffs()
            mountCatalogue()
            mountActions()
            rebuildCatalog()
            scroll.post{scroll.scrollTo(0,draft.scrollY)}
        }
        private fun mountBluffs(){
            carousel.isHorizontalScrollBarEnabled=false;carousel.clipToPadding=false
            sets.gravity=Gravity.TOP;carousel.addView(sets,FrameLayout.LayoutParams(-2,-2))
            val addSet=h.pill("＋\nAdd set",false,Runnable{})
            addSet.contentDescription="Add bluff set"
            sets.addView(addSet,h.lp(84,bluffCardHeight(width)))
            addSet.setOnClickListener{
                if(d.bluffGroups.size>=40)return@setOnClickListener
                h.haptic();d.checkpoint()
                if(d.bluffGroups.isEmpty())d.bluffGroups["Set "+UUID.randomUUID()]=ArrayList()
                d.bluffGroups["Set "+UUID.randomUUID()]=ArrayList()
                d.save();reconcileBluffs()
                val x=(d.bluffGroups.size-1)*px(h,width+8)
                carousel.post{if(d.reduceMotion)carousel.scrollTo(x,0) else carousel.smoothScrollTo(x,0)}
            }
            bluffToggle=h.pill("",false,Runnable{})
            bluffToggle.setOnClickListener{
                draft.bluffsExpanded=!draft.bluffsExpanded
                carousel.visibility=if(draft.bluffsExpanded)View.VISIBLE else View.GONE
                decorateBluffToggle();h.haptic()
            }
            decorateBluffToggle();h.fitLine(bluffToggle,10f,13f)
            browseHeader.addView(bluffToggle,LinearLayout.LayoutParams(0,px(h,headerSize),1f))
            carousel.visibility=if(draft.bluffsExpanded)View.VISIBLE else View.GONE
            reconcileBluffs()
            h.add(bluffSection,carousel,-1,-2,if(shortWindow)4 else 8)
            val restoreX=draft.bluffX
            carousel.post{
                carousel.scrollTo(restoreX,0)
                carousel.setOnScrollChangeListener{_,x,_,_,_->draft.bluffX=x}
            }
        }
        private fun decorateBluffToggle(){
            val count=d.bluffGroups.size
            bluffToggle.text=if(shortWindow)if(count==0)"Bluffs" else "Bluffs · $count"
                else when(count){0->"Demon Bluffs";1->"Demon Bluffs · 1 set";else->"Demon Bluffs · $count sets"}
            bluffToggle.contentDescription=(if(draft.bluffsExpanded)"Hide" else "Show")+" bluff sets"
            IconGlyph.apply(bluffToggle,if(draft.bluffsExpanded)"chevron-up" else "chevron-down",MainActivity.TEXT,18,true)
        }
        private fun reconcileBluffs(){
            val keepX=carousel.scrollX
            val wanted=ArrayList(d.bluffGroups.keys)
            if(wanted.isEmpty())wanted.add(emptyKey)
            for(old in ArrayList(cards.keys))if(old !in wanted){sets.removeView(cards.remove(old));last.remove(old)}
            for((index,key) in wanted.withIndex()){
                val value=if(key==emptyKey)emptyList() else d.bluffGroups[key]?:emptyList()
                val fingerprint=ArrayList(value)
                var existing=cards[key]
                if(existing==null||fingerprint!=last[key]){
                    if(existing!=null)sets.removeView(existing)
                    existing=bluffRow(h,d,if(key==emptyKey)null else key,value,Runnable{reconcileBluffs()},revealBack,width)
                    cards[key]=existing;last[key]=fingerprint
                    sets.addView(existing,min(index,sets.childCount-1))
                }else if(sets.indexOfChild(existing)!=index){sets.removeView(existing);sets.addView(existing,index)}
            }
            carousel.post{carousel.scrollTo(min(keepX,max(0,sets.width-carousel.width)),0)}
            decorateBluffToggle()
        }
        private fun mountCatalogue(){
            tokenGrid.tag="info-token-vertical";tokenCarousel.tag="info-token-carousel"
            tokenCarousel.isHorizontalScrollBarEnabled=false;tokenCarousel.isScrollbarFadingEnabled=true;tokenCarousel.clipToPadding=true;tokenCarousel.isFillViewport=false
            columns.gravity=Gravity.TOP;tokenCarousel.addView(columns,FrameLayout.LayoutParams(-2,-2))
            val tokenHeader=h.row();tokenHeader.gravity=Gravity.CENTER_VERTICAL
            val label=h.title(if(available<305)"Info Tokens" else "Information Tokens",17f)
            label.gravity=Gravity.CENTER_VERTICAL or Gravity.START
            h.fitMeasuredHeading(label,17f)
            tokenHeader.addView(label,LinearLayout.LayoutParams(0,px(h,headerSize),1f))
            if(narrow){addCustom.getChildAt(1).visibility=View.GONE;addCustom.tooltipText="New Custom"}
            tokenHeader.addView(addCustom,LinearLayout.LayoutParams(px(h,if(narrow)headerSize else 110),px(h,headerSize)).apply{leftMargin=px(h,5)})
            editLayout=h.pill("Edit Panel",false,Runnable{
                remember.run();InfoLayoutEditor.show(h,Runnable{h.restoreInfoParent();quickHub(h,d,draft)})
            })
            editLayout.contentDescription="Customize info layout";editLayout.setSingleLine(true);editLayout.setPadding(px(h,3),0,px(h,3),0)
            h.fitLine(editLayout,10f,13f);IconGlyph.apply(editLayout,"sliders-horizontal",MainActivity.TEXT,16,true)
            h.add(tokenSection,tokenHeader,-1,headerSize,if(shortWindow)3 else 8)
            for(section in h.uiPersonalization.infoOrder().subList(0,2))
                h.add(body,if(section=="bluffs")bluffSection else tokenSection,-1,-2,if(shortWindow)4 else 10)
            if(d.verticalInfoTokens)h.add(tokenSection,tokenGrid,-1,-2,8)
            else{
                h.add(tokenSection,tokenCarousel,-1,-2,8)
                tokenCarousel.contentDescription="Swipe horizontally for more information tokens"
                tokenCarousel.setOnScrollChangeListener{_,x,_,_,_->draft.infoX=x}
            }
            val pad=px(h,if(shortWindow)4 else 8);footer.setPadding(pad,pad,pad,pad)
            footer.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,14f);footer.tag="info-action-dock"
            main.addView(footer,LinearLayout.LayoutParams(if(wide)0 else -1,-2,if(wide)if(shortWindow)1.1f else 1f else 0f))
            show=h.pill("Show",true,Runnable{revealDraft()})
        }
        private fun revealDraft(){
            if(draft.front.isEmpty()&&draft.attachments.isEmpty())return
            remember.run()
            val reverse=draft.custom>=0&&draft.custom in draft.reversePreviews&&draft.back.isNotEmpty()
            val card=d.customInfo.optJSONArray(draft.custom)
            direct(h,d,if(reverse)draft.back else draft.front,if(reverse)draft.front else draft.back,ArrayList(draft.attachments),resume,
                if(draft.custom>=0)swatchColor(card,draft.front) else 0,
                artworkId(card,reverse),artworkId(card,!reverse))
        }
        private fun renderTile(i:Int){
            val t=tiles[i];val f=fronts[i];val on=draft.selected(f,backs[i],custom[i]);val ix=custom[i]
            val reversed=ix in draft.reversePreviews&&backs[i].isNotEmpty()
            val phrase=if(reversed)backs[i] else f
            var color=if(ix>=0)swatchColor(d.customInfo.optJSONArray(ix),f) else infoColor(f)
            if(color==0)color=0xff174e7a.toInt()
            t.typeface=infoTypeface(h)
            t.text=infoWords(h,phrase,false)
            surfaces[i].background=physicalCard(h,color,on,backs[i].isNotEmpty())
            t.contentDescription=InfoTextStyle.plain(phrase)+(if(on)", selected" else "")
            t.isSelected=on
        }
        private fun refresh(){
            for(i in tiles.indices)renderTile(i)
            val canShow=draft.front.isNotEmpty()||draft.attachments.isNotEmpty()
            show.isEnabled=canShow;show.alpha=if(canShow)1f else .48f
            refreshChips()
        }
        /** Turn only the text face; card surface, selection tick and menu stay
         * anchored. A perpendicular swipe leaves the catalogue's own scrolling
         * and long-hold reorder gesture available. */
        private fun turnPreview(i:Int,forward:Float=1f){
            val ix=custom[i]
            if(ix<0||backs[i].isEmpty())return
            val t=tiles[i]
            lastTapKey=""
            if(ix in draft.reversePreviews)draft.reversePreviews.remove(ix) else draft.reversePreviews.add(ix)
            h.haptic()
            t.animate().cancel()
            if(d.reduceMotion){
                t.translationX=0f;t.translationY=0f;t.alpha=1f;renderTile(i);return
            }
            val horizontal=d.verticalInfoTokens
            val distance=min(if(horizontal)t.width*.45f else t.height*.60f,px(h,48).toFloat())*forward
            val out=t.animate().alpha(0f).setDuration(95)
            if(horizontal)out.translationX(distance) else out.translationY(distance)
            out.withEndAction{
                // Nested edits can rebuild the catalogue before this animation finishes.
                if(i !in tiles.indices||tiles[i]!==t)return@withEndAction
                renderTile(i)
                if(horizontal)t.translationX=-distance else t.translationY=-distance
                t.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(140).start()
            }.start()
        }
        private fun swipeToTurn(tile:TextView,i:Int){
            val slop=ViewConfiguration.get(h).scaledTouchSlop
            tile.setOnTouchListener(object:View.OnTouchListener{
                var startX=0f;var startY=0f;var decision=0
                val horizontal=d.verticalInfoTokens
                override fun onTouch(v:View,e:MotionEvent):Boolean{
                    when(e.actionMasked){
                        MotionEvent.ACTION_DOWN->{
                            startX=e.rawX;startY=e.rawY;decision=0
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_MOVE->{
                            if(decision==0){
                                val dx=e.rawX-startX;val dy=e.rawY-startY
                                val axis=if(horizontal)dx else dy;val cross=if(horizontal)dy else dx
                                if(max(abs(axis),abs(cross))>slop){
                                    if(abs(axis)>abs(cross)*1.2f){
                                        decision=1;lastTapKey=""
                                        MotionEvent.obtain(e).also{it.action=MotionEvent.ACTION_CANCEL;v.onTouchEvent(it);it.recycle()}
                                    }else{
                                        decision=-1;v.parent?.requestDisallowInterceptTouchEvent(false)
                                    }
                                }
                            }
                            return decision==1
                        }
                        MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            val claimed=decision==1
                            if(claimed&&e.actionMasked==MotionEvent.ACTION_UP){
                                val axis=if(horizontal)e.rawX-startX else e.rawY-startY
                                if(abs(axis)>=max(slop*2f,px(h,22).toFloat()))turnPreview(i,if(axis<0)-1f else 1f)
                            }
                            decision=0
                            return claimed
                        }
                    }
                    return false
                }
            })
        }
        private fun customCell(tile:TextView,phrase:String,ix:Int):View{
            val holder=FrameLayout(h);holder.addView(tile,FrameLayout.LayoutParams(-1,-1))
            tile.background=null
            tile.setPadding(h.touchSize()+px(h,3),px(h,2),px(h,22),px(h,2))
            val manage=h.vectorButton("ellipsis","Manage "+InfoTextStyle.plain(phrase),Runnable{})
            manage.background=h.actionSurface(android.graphics.Color.TRANSPARENT,0,8f,IVORY)
            holder.addView(manage,FrameLayout.LayoutParams(h.touchSize(),-1,Gravity.START))
            manage.setOnClickListener{
                remember.run()
                val pop=ExpressiveChoices.Floating(h,manage,px(h,180),"Token Actions")
                val edit=h.actionRow("pencil","Edit",Runnable{pop.dialog.dismiss();quickEdit(h,d,ix,draft,resume)})
                edit.background=h.actionSurface(android.graphics.Color.TRANSPARENT,0,8f,MainActivity.TEXT)
                h.add(pop.body,edit,-1,48,0);pop.divider()
                val delete=h.actionRow("trash-2","Delete",Runnable{
                    pop.dialog.dismiss()
                    h.openBottom("Delete Info Token?",360){box->
                        val confirm=h.vertical();h.add(confirm,label(h,InfoTextStyle.plain(phrase),17,MainActivity.TEXT,true),-1,-2,8)
                        h.add(confirm,h.pill("Delete",true,Runnable{
                            d.checkpoint();d.customInfo.remove(ix);d.infoTokenOrder=InfoTokenOrdering.deleted(d.infoTokenOrder,ix).toMutableList();d.save()
                            val previews=draft.reversePreviews.filter{it!=ix}.map{if(it>ix)it-1 else it}
                            draft.reversePreviews.clear();draft.reversePreviews.addAll(previews)
                            if(draft.custom==ix){draft.front="";draft.back="";draft.custom=-1}
                            else if(draft.custom>ix)draft.custom--
                            resume.run()
                        }),-1,48,4)
                        h.add(confirm,h.pill("Cancel",false,Runnable{h.dismissUserSheet()}),-1,48,0)
                        scrollBody(h,box,confirm)
                    }
                })
                delete.background=h.actionSurface(android.graphics.Color.TRANSPARENT,0,8f,MainActivity.RED)
                (delete.getChildAt(0) as ImageView).setImageDrawable(IconGlyph.drawable(h,"trash-2",MainActivity.RED,22))
                (delete.getChildAt(1) as TextView).setTextColor(MainActivity.RED)
                h.add(pop.body,delete,-1,48,0);pop.show()
            }
            return holder
        }
        private fun rebuildCatalog(){
            var previousX=tokenCarousel.scrollX;val previousY=scroll.scrollY
            if(tiles.isEmpty())previousX=draft.infoX
            tokenGrid.removeAllViews();columns.removeAllViews();fronts.clear();backs.clear();custom.clear();tiles.clear();keys.clear();surfaces.clear()
            for(key in InfoTokenOrdering.reconcile(d.infoTokenOrder,UPSTREAM_MESSAGES.size,d.customInfo.length())){
                val index=key.substringAfter(':').toIntOrNull()?:continue
                if(key.startsWith("builtin:")){
                    fronts.add(UPSTREAM_MESSAGES[index]);backs.add("");custom.add(-1)
                }else{
                    val card=d.customInfo.optJSONArray(index)?:continue
                    fronts.add(card.optString(0));backs.add(card.optString(1));custom.add(index)
                }
                keys.add(key)
            }
            val verticalColumns=if(narrow)1 else if(!wide&&available>=510)3 else 2
            val height=if(d.verticalInfoTokens){
                if(shortWindow)max(headerSize+4,physicalTarget)
                else max(physicalTarget,if(h.uiPersonalization.infoSize("tokens")==6)82 else 66)
            }else max(physicalTarget,if(h.uiPersonalization.infoSize("tokens")==6)62 else 50)
            val grid=InfoCatalogueGrid(h,d.verticalInfoTokens,verticalColumns,rows,colWidth,height){order->
                d.infoTokenOrder=order.toMutableList();d.save()
            }
            if(d.verticalInfoTokens)h.add(tokenGrid,grid,-1,-2,0)
            else columns.addView(grid,LinearLayout.LayoutParams(-2,-2))
            for(i in fronts.indices){
                val ix=custom[i];val phrase=fronts[i];val back=backs[i];val key=keys[i]
                val tile=h.pillRaw(InfoTextStyle.plain(phrase),false,Runnable{
                    val now=SystemClock.uptimeMillis()
                    val quick=lastTapKey==key&&now-lastTapAt in 0..ViewConfiguration.getDoubleTapTimeout().toLong()
                    lastTapKey=if(quick)"" else key;lastTapAt=now
                    if(quick){draft.front=phrase;draft.back=back;draft.custom=ix;refresh();h.haptic();revealDraft()}
                    else{
                        if(draft.selected(phrase,back,ix)){draft.front="";draft.back="";draft.custom=-1}
                        else{draft.front=phrase;draft.back=back;draft.custom=ix}
                        h.haptic();refresh()
                    }
                })
                h.fitTwoLines(tile,10f,13f);tile.maxLines=3;tile.setPadding(px(h,15),px(h,2),px(h,22),px(h,2));tile.setTextColor(Color.WHITE);tiles.add(tile)
                val cell=if(ix>=0)customCell(tile,phrase,ix) else tile
                cell.transitionName=key;cell.tag="info-order:"+key
                surfaces.add(cell)
                if(back.isNotEmpty())swipeToTurn(tile,i)
                val flip:(()->Unit)?=if(back.isEmpty())null else ({turnPreview(i)})
                grid.addTile(key,cell,tile,flip){lastTapKey=""}
            }
            refresh()
            val keepX=previousX;val keepY=previousY;val reveal=draft.revealNew;draft.revealNew=false
            if(d.verticalInfoTokens)scroll.post{scroll.scrollTo(0,if(reveal)max(0,body.height-scroll.height) else keepY)}
            else{
                tokenCarousel.post{val edge=max(0,columns.width-tokenCarousel.width);tokenCarousel.scrollTo(if(reveal)edge else min(keepX,edge),0)}
                if(reveal)scroll.post{scroll.scrollTo(0,max(0,body.height-scroll.height))}
            }
        }
        private fun refreshChips(){
            val keepX=chipScroll.scrollX
            if(empty.parent==chips)chips.removeView(empty)
            for(old in ArrayList(chipViews.keys))if(old !in draft.attachments)chips.removeView(chipViews.remove(old))
            var pos=0
            for(id in draft.attachments){
                val r=d.role(id)?:continue
                var existing=chipViews[id]
                if(existing==null){
                    val token=GrimoireBoard.TokenView(h,d,r,if(r.evil())"evil" else "good",false,false,0)
                    token.contentDescription="Remove "+r.name
                    token.setOnClickListener{h.haptic();draft.attachments.remove(id);refresh()}
                    chipViews[id]=token;existing=token
                }
                if(existing.parent!=chips||chips.indexOfChild(existing)!=pos){
                    if(existing.parent==chips)chips.removeView(existing)
                    val cp=h.lp(if(shortWindow)actionCell else 58,if(shortWindow)actionCell else 58);cp.rightMargin=px(h,4)
                    chips.addView(existing,pos,cp)
                }
                pos++
            }
            if(chips.childCount==0)chips.addView(empty,LinearLayout.LayoutParams(-1,-1))
            chipScroll.post{chipScroll.scrollTo(min(keepX,max(0,chips.width-chipScroll.width)),0)}
        }
        private fun mountActions(){
            chipScroll.tag="info-attachment-field";chipScroll.isHorizontalScrollBarEnabled=false
            chipScroll.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,10f)
            chipScroll.setPadding(px(h,if(shortWindow)2 else 4),px(h,if(shortWindow)0 else 2),px(h,if(shortWindow)2 else 4),px(h,if(shortWindow)0 else 2))
            chipScroll.isFillViewport=true;chips.gravity=Gravity.CENTER_VERTICAL;chipScroll.addView(chips,FrameLayout.LayoutParams(-2,-1))
            val attach=h.playerManagerAction("plus","Attach","Attach character tokens",Runnable{
                remember.run()
                quickPicker(h,d,LinkedHashSet(draft.attachments),false,Consumer{ids->
                    draft.attachments.clear();draft.attachments.addAll(ids);h.dismissUserSheet();refresh()
                    val field=attachmentField
                    if(micro&&field!=null&&draft.attachments.isNotEmpty())scroll.post{
                        if(d.reduceMotion)scroll.scrollTo(0,field.top) else scroll.smoothScrollTo(0,field.top)
                    }
                },Runnable{h.dismissUserSheet()})
            })
            empty.gravity=Gravity.CENTER
            val attachBar=h.row()
            if(micro){
                val attached=h.vertical();attachmentField=attached
                val attachedTitle=h.text("Attachments",12f,MainActivity.MUTED,false)
                h.add(attached,attachedTitle,-1,-2,3);h.add(attached,chipScroll,-1,actionCell,3);h.add(body,attached,-1,-2,4)
            }else{
                val attachP=h.lp(if(shortWindow||narrow)actionCell else 70,actionCell)
                val fieldP=LinearLayout.LayoutParams(0,px(h,actionCell),1f)
                if(h.uiPersonalization.infoAttachRight()){
                    fieldP.rightMargin=px(h,6);attachBar.addView(chipScroll,fieldP);attachBar.addView(attach,attachP)
                }else{
                    fieldP.leftMargin=px(h,6);attachBar.addView(attach,attachP);attachBar.addView(chipScroll,fieldP)
                }
            }
            attachBar.tag="info-attachment-action"
            val character=h.playerManagerAction("eye","Character","Show character",Runnable{
                quickPicker(h,d,LinkedHashSet(),true,Consumer{ids->
                    val role=ids.firstOrNull()?.let{d.role(it)}?:return@Consumer
                    // The opaque private reveal owns its own window. Keep this picker
                    // mounted so closing the reveal restores its exact search/view state.
                    showCharacterFromInfo(h,d,role)
                },Runnable{h.dismissUserSheet()},null,false)
            })
            show.setPadding(px(h,4),0,px(h,4),0);h.fitLine(show,11f,14f)
            if(shortWindow||narrow){
                for(compact in listOf(attach,character)){
                    compact.getChildAt(1).visibility=View.GONE;compact.tooltipText=compact.contentDescription
                }
                setCompactActionIcon(h,character,"user-round")
                IconGlyph.apply(show,"eye",MainActivity.ON_ACCENT,22,false);show.tooltipText="Show"
            }
            val liveActions=mapOf("attach" to if(micro)attach else attachBar,"character" to character,"show" to show)
            val compactDefault=h.uiPersonalization.infoSize("character")==1&&h.uiPersonalization.infoSize("show")==1
            val actionGrid=HomeScriptGrid(h,if(micro)3 else if(narrow||compactDefault)2 else 3,actionCell,Consumer{})
            actionGrid.tag="info-action-grid"
            val actionOrder=ArrayList(h.uiPersonalization.infoOrder().subList(2,6)).apply{remove("custom")}
            if(shortWindow||narrow){
                actionOrder.remove("attach")
                if(micro&&h.uiPersonalization.infoAttachRight())actionOrder.add("attach") else actionOrder.add(0,"attach")
            }
            for(id in actionOrder)actionGrid.addTile(id,liveActions[id]?:continue,null,false,
                if(micro)1 else if(narrow||compactDefault)if(id=="attach")2 else 1 else if(shortWindow)if(id=="attach")4 else 1 else h.uiPersonalization.infoSize(id))
            h.add(footer,actionGrid,-1,-2,0)
            val editFooter=h.row();editFooter.gravity=Gravity.CENTER;editLayout.tooltipText="Customize info layout"
            editFooter.addView(editLayout,h.lp(132,48));h.add(body,editFooter,-1,60,4)
        }
    }

    @JvmStatic fun eligibleBluff(d:GrimoireData,id:String,excluded:Collection<String>):Boolean =
        eligibleBluff(d,id,excluded,false)
    @JvmStatic fun eligibleBluff(d:GrimoireData,id:String,excluded:Collection<String>,all:Boolean):Boolean =
        BluffScopeChooser.eligible(d,id,excluded,all)

    private fun bluffCardHeight(width:Int)=max(58,min(110,(width-32)/3))+68
    private fun bluffRow(h:MainActivity,d:GrimoireData,key:String?,current:List<String>,changed:Runnable,resume:Runnable,width:Int):LinearLayout {
        val box=h.card();box.setPadding(px(h,8),px(h,8),px(h,8),px(h,8))
        val row=h.row();val visible=ArrayList<String>()
        for(id in current)if(visible.size<3&&eligibleBluff(d,id,visible,true))visible.add(id)
        for(slot in 0..2){
            val id=visible.getOrElse(slot){""}
            val role=d.role(id)
            val token:View=if(role==null)h.pill("＋",false,Runnable{}) else GrimoireBoard.TokenView(h,d,role,"good",false,false,0)
            token.contentDescription=if(role==null)"Choose bluff" else role.name+", change bluff"
            token.setOnClickListener{
                val excluded=HashSet(visible);excluded.remove(id)
                quickPicker(h,d,LinkedHashSet(),true,Consumer{ids->
                    val updated=ArrayList(visible);val selected=ids.firstOrNull()
                    if(selected==null){if(slot<updated.size)updated.removeAt(slot)}
                    else if(!eligibleBluff(d,selected,excluded,true))return@Consumer
                    else if(slot<updated.size)updated[slot]=selected else updated.add(selected)
                    d.checkpoint();d.bluffGroups[key?:"Set "+UUID.randomUUID()]=updated
                    d.save();h.dismissUserSheet();changed.run()
                },Runnable{h.dismissUserSheet()},excluded)
            }
            h.weighted(row,token,4)
        }
        h.add(box,row,-1,max(58,min(110,(width-32)/3)),4)
        val actions=h.row()
        val show=h.pill("Show",true,Runnable{direct(h,d,if(visible.any{bluff->d.players.any{it.roleId==bluff}})"These are your bluffs" else "These characters are not in play","",ArrayList(visible),resume)})
        show.isEnabled=visible.isNotEmpty();show.alpha=if(visible.isEmpty()).48f else 1f;h.weighted(actions,show,3)
        if(key!=null)actions.addView(h.icon("×","Remove set",Runnable{d.checkpoint();d.deleteBluffGroup(key);d.save();changed.run()}),h.lp(48,48))
        h.add(box,actions,-1,48,0)
        box.layoutParams=LinearLayout.LayoutParams(px(h,width),px(h,bluffCardHeight(width))).apply{rightMargin=px(h,8)}
        return box
    }
    /** Android's own TYPE_FLOATING selection action mode remains in the IME
     * window, so formatting does not steal focus or change sheet geometry. */
    private fun installSelectionStyling(input:EditText){
        val items=listOf("Bold" to "**","Italic" to "*","Underline" to "__","Plain Text" to "")
        input.customSelectionActionModeCallback=object:ActionMode.Callback{
            override fun onCreateActionMode(mode:ActionMode,menu:Menu):Boolean{
                for((i,item) in items.withIndex())menu.add(0,0x6a100+i,i,item.first)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                return true
            }
            override fun onPrepareActionMode(mode:ActionMode,menu:Menu)=false
            override fun onActionItemClicked(mode:ActionMode,item:MenuItem):Boolean{
                val marker=items.getOrNull(item.itemId-0x6a100)?.second?:return false
                val change=InfoTextStyle.formatSelection(input.text.toString(),input.selectionStart,input.selectionEnd,marker)?:return true
                input.text.replace(change.start,change.end,change.replacement)
                input.setSelection(change.selectionStart,change.selectionEnd)
                // Keep ActionMode/selection, focus and keyboard intact.
                mode.invalidate()
                return true
            }
            override fun onDestroyActionMode(mode:ActionMode){}
        }
    }
    private fun quickEdit(h:MainActivity,d:GrimoireData,index:Int,draft:QuickDraft,resume:Runnable){
        val a=if(index<0)null else d.customInfo.optJSONArray(index)
        h.openBottom(if(index<0)"New Info Token" else "Edit Info Token",660){root->
            val body=h.vertical();val fields=h.vertical();val palette=h.vertical()
            val split=h.sheetWidthEstimateDp()>=410&&h.resources.configuration.screenHeightDp<500
            if(split){
                val pair=h.row();pair.gravity=Gravity.TOP;pair.addView(fields,LinearLayout.LayoutParams(0,-2,1f))
                pair.addView(palette,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=px(h,10)})
                h.add(body,pair,-1,-2,0)
            }else{h.add(body,fields,-1,-2,0);h.add(body,palette,-1,-2,0)}
            scrollBody(h,root,body)
            val f=field(h,"Front",a?.optString(0)?:"",500,true)
            val b=field(h,"Reverse (optional)",a?.optString(1)?:"",500,true)
            val frontRow=h.row();frontRow.gravity=Gravity.CENTER_VERTICAL
            frontRow.addView(f,LinearLayout.LayoutParams(0,-2,1f));h.add(fields,frontRow,-1,-2,6)
            val reverseSection=h.vertical()
            val reverseDetails=h.vertical().apply{visibility=View.GONE}
            var reverseExpanded=false
            val reverseToggle=h.pill("Reverse (optional)",false,Runnable{})
            reverseToggle.tag="info-reverse-toggle"
            h.add(reverseSection,reverseToggle,-1,48,8)
            h.add(reverseSection,reverseDetails,-1,-2,4)
            val reverseRow=h.row();reverseRow.gravity=Gravity.CENTER_VERTICAL
            reverseRow.addView(b,LinearLayout.LayoutParams(0,-2,1f));h.add(reverseDetails,reverseRow,-1,-2,3)
            h.sectionLine(palette,"Card Colour","palette",6)
            var chosen=initialSwatch(a)
            val tint=label(h,INFO_SWATCH_NAMES[chosen],13,MainActivity.MUTED,false)
            tint.gravity=Gravity.CENTER;h.add(palette,tint,-1,-2,4)
            val sliders=PigmentSlider(h,chosen)
            h.add(palette,sliders,-1,max(if(split)40 else 56,ceil(h.touchSize()/(h.resources.displayMetrics.density*h.layoutScale())).toInt()),5)
            val icons= arrayOf(artworkId(a,false),artworkId(a,true))
            var previewSide=0
            val previewCard=h.vertical();previewCard.gravity=Gravity.CENTER
            previewCard.setPadding(px(h,15),px(h,10),px(h,15),px(h,10))
            previewCard.tag="info-custom-preview"
            val artwork=InfoArtworkView(h);artwork.tag="info-custom-preview-art"
            val preview=h.text("",18f,IVORY,false);preview.gravity=Gravity.CENTER;preview.typeface=infoTypeface(h)
            h.add(previewCard,artwork,-1,if(split)64 else 76,0);h.add(previewCard,preview,-1,-2,5)
            lateinit var sides:AnimatedSegments
            val selectors=ArrayList<LinearLayout>()
            val selectorArt=ArrayList<InfoArtworkView>()
            val update=Runnable{
                val word=if(previewSide==0)get(f,500).ifEmpty{"Your message"} else get(b,500).ifEmpty{"Reverse message"}
                preview.text=infoWords(h,word,false)
                previewCard.background=physicalCard(h,INFO_SWATCHES[chosen],false,word,true,"none",get(b,500).isNotEmpty())
                artwork.bind(word,icons[previewSide]);artwork.visibility=if(icons[previewSide]=="none")View.GONE else View.VISIBLE
                for(i in selectors.indices){
                    val active=i==previewSide
                    val side=if(i==0)"Front" else "Reverse"
                    val text=artworkLabel(icons[i])
                    selectorArt[i].bind(if(i==0)get(f,500) else get(b,500),icons[i])
                    selectors[i].contentDescription="$side artwork: $text";selectors[i].tooltipText="$side artwork: $text"
                    selectors[i].background=h.bg(MainActivity.SURFACE,if(active)MainActivity.GOLD else MainActivity.LINE,9f)
                    selectors[i].isSelected=active
                }
            }
            for(i in 0..1){
                val button=h.row();button.gravity=Gravity.CENTER
                button.setPadding(px(h,3),px(h,3),px(h,3),px(h,3))
                val icon=InfoArtworkView(h);button.addView(icon,h.lp(40,38))
                selectors.add(button);selectorArt.add(icon)
                button.tag=if(i==0)"info-front-artwork" else "info-reverse-artwork"
                button.setOnClickListener{
                    previewSide=i;sides.setSelectedIndex(i,!d.reduceMotion);update.run()
                    val face=if(i==0)"Front" else "Reverse"
                    chooseArtwork(h,if(i==0)get(f,500) else get(b,500),face,icons[i]){selected->icons[i]=selected;update.run()}
                }
                val row=if(i==0)frontRow else reverseRow
                row.addView(button,LinearLayout.LayoutParams(h.touchSize(),h.touchSize()).apply{leftMargin=px(h,4)})
                val input=if(i==0)f else b
                installSelectionStyling(input)
            }
            sides=AnimatedSegments(h,arrayOf("Front","Reverse"),null,0){i->previewSide=i;update.run()}
            sides.visibility=View.GONE
            h.add(palette,sides,-1,44,8)
            update.run();h.add(palette,previewCard,-1,-2,8)
            h.add(if(split)fields else body,reverseSection,-1,-2,6)
            fun refreshDisclosure(){
                reverseToggle.text=if(get(b,500).isEmpty())"Reverse (optional)" else "Reverse message"
                reverseToggle.contentDescription=if(reverseExpanded)"Hide reverse face" else "Show reverse face"
                IconGlyph.apply(reverseToggle,if(reverseExpanded)"chevron-up" else "chevron-down",MainActivity.TEXT,18,true)
            }
            reverseToggle.setOnClickListener{
                if(!d.reduceMotion)android.transition.TransitionManager.beginDelayedTransition(body,
                    android.transition.AutoTransition().setDuration(170))
                reverseExpanded=!reverseExpanded
                reverseDetails.visibility=if(reverseExpanded)View.VISIBLE else View.GONE
                sides.visibility=if(reverseExpanded)View.VISIBLE else View.GONE
                previewSide=if(reverseExpanded)1 else 0
                sides.setSelectedIndex(previewSide,!d.reduceMotion)
                refreshDisclosure();update.run()
                if(reverseExpanded)reverseDetails.post{reverseDetails.requestRectangleOnScreen(
                    Rect(0,0,reverseDetails.width,reverseDetails.height),false)}
            }
            f.setOnFocusChangeListener{_,focused->if(focused&&previewSide!=0){
                previewSide=0;sides.setSelectedIndex(0,!d.reduceMotion);update.run()
            }}
            b.setOnFocusChangeListener{_,focused->if(focused&&previewSide!=1){
                previewSide=1;sides.setSelectedIndex(1,!d.reduceMotion);update.run()
            }}
            refreshDisclosure()
            h.watch(f){update.run()};h.watch(b){refreshDisclosure();update.run()}
            sliders.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(seek:SeekBar,progress:Int,fromUser:Boolean){
                    chosen=progress;tint.text=INFO_SWATCH_NAMES[progress];sliders.updateThumb(progress);update.run()
                    if(fromUser)h.haptic()
                }
                override fun onStartTrackingTouch(s:SeekBar){}
                override fun onStopTrackingTouch(s:SeekBar){}
            })
            val save=h.pill("Save",true,Runnable{
                val front=get(f,500)
                if(front.isEmpty()){h.toast("Enter the front message");return@Runnable}
                val card=JSONArray();card.put(front);card.put(get(b,500));card.put(chosen);card.put(icons[0]);card.put(icons[1])
                d.checkpoint();replace(d.customInfo,index,card);d.save()
                draft.front=front;draft.back=get(b,500);draft.custom=if(index<0)d.customInfo.length()-1 else index
                draft.reversePreviews.remove(draft.custom)
                draft.revealNew=index<0;resume.run()
            })
            pairedFooter(h,root,h.pill("Cancel",false,Runnable{h.dismissUserSheet()}),save)
        }
    }
    private fun quickPicker(h:MainActivity,d:GrimoireData,selected:LinkedHashSet<String>,single:Boolean,done:Consumer<List<String>>,cancel:Runnable,excluded:Set<String>?=null,allowClear:Boolean=true){
        h.openBottom("Characters",780){root->
            val body=h.vertical();val search=field(h,"Search characters","",80,false)
            val horizontalControls=h.sheetWidthEstimateDp()>=410&&h.resources.configuration.screenHeightDp<500
            val height=if(horizontalControls)max(h.touchSize(),px(h,34)) else max(h.touchSize(),px(h,48))
            val top=h.row()
            if(horizontalControls)top.addView(search,LinearLayout.LayoutParams(0,height,1.1f))
            else h.add(root,search,-1,SettingsHub.touchDp(h),6)
            var all=false
            val opts=h.row();opts.gravity=Gravity.CENTER_VERTICAL
            val scope=h.pill(if(excluded==null)"Script only" else "Not in play",false,Runnable{})
            scope.setPadding(px(h,5),0,px(h,5),0);h.fitLine(scope,10f,14f)
            scope.contentDescription=if(excluded==null)"Character scope: Script only. Switch to All characters" else "Bluff scope: Not in play. Switch to All"
            opts.addView(scope,LinearLayout.LayoutParams(0,height,1f))
            if(single&&allowClear){
                val clear=h.vectorButton("trash-2","Clear slot",Runnable{done.accept(emptyList())})
                opts.addView(clear,LinearLayout.LayoutParams(height,height).apply{leftMargin=px(h,4)})
            }
            val viewer=CharacterViewer(h,"info-picker",CharacterViewer.ICONS,false)
            val draw=Runnable{
                body.removeAllViews();val q=get(search,80).lowercase(Locale.ROOT)
                val roles=ArrayList<GrimoireData.Role>()
                for(r in if(all&&excluded==null)d.roles.values else d.scriptRoles()){
                    if(r.team!="fabled"&&r.team!="loric"&&r.name.lowercase(Locale.ROOT).contains(q)&&(excluded==null||eligibleBluff(d,r.id,excluded,all)))roles.add(r)
                }
                val active=HashMap<String,View>()
                viewer.rows(body,roles,false,viewer.abilities,Consumer{r->
                    h.haptic()
                    if(single){done.accept(listOf(r.id));return@Consumer}
                    if(!selected.add(r.id))selected.remove(r.id)
                    val tile=active[r.id]
                    if(tile!=null){tile.isSelected=r.id in selected;tile.background=h.bg(MainActivity.SURFACE,if(r.id in selected)MainActivity.GOLD else MainActivity.LINE,10f)}
                },Consumer{r->CharacterPanel.show(h,r)},java.util.function.BiConsumer{r,card->
                    active[r.id]=card.view;card.view.isSelected=r.id in selected
                    card.view.background=h.bg(MainActivity.SURFACE,if(r.id in selected)MainActivity.GOLD else MainActivity.LINE,10f)
                })
            }
            val viewOptions=viewer.controls(Runnable{draw.run();viewer.animate(body)})
            opts.addView(viewOptions,LinearLayout.LayoutParams(CharacterViewer.compactWidth(h),height).apply{leftMargin=px(h,5)})
            if(horizontalControls){
                top.addView(opts,LinearLayout.LayoutParams(0,height,1.2f).apply{leftMargin=px(h,6)})
                root.addView(top,LinearLayout.LayoutParams(-1,height))
            }else h.add(root,opts,-1,-2,5)
            scrollBody(h,root,body)
            scope.setOnClickListener{
                all=!all
                val current=if(excluded==null)if(all)"All characters" else "Script only" else if(all)"All" else "Not in play"
                val other=if(excluded==null)if(all)"Script only" else "All characters" else if(all)"Not in play" else "All"
                scope.text=current;scope.contentDescription=(if(excluded==null)"Character" else "Bluff")+" scope: $current. Switch to $other"
                scope.isSelected=all;scope.background=h.bg(if(all)MainActivity.RAISED else MainActivity.PANEL,if(all)MainActivity.GOLD else MainActivity.LINE,10f);draw.run()
            }
            scope.background=h.bg(MainActivity.PANEL,MainActivity.LINE,10f)
            h.watch(search){draw.run()};draw.run()
            if(!single)pairedFooter(h,root,h.pill("Cancel",false,cancel),h.pill("Attach",true,Runnable{done.accept(ArrayList(selected))}))
            else h.add(root,h.pill(if(allowClear)"Cancel" else "Close",false,cancel),-1,SettingsHub.touchDp(h),0)
        }
    }
    private fun setCompactActionIcon(h:MainActivity,button:LinearLayout,glyph:String){
        when(val icon=button.getChildAt(0)){
            is ImageView->icon.setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.TEXT,22))
            is TextView->IconGlyph.apply(icon,glyph,MainActivity.TEXT,22,false)
        }
    }
    private fun pairedFooter(h:MainActivity,root:LinearLayout,cancel:TextView,primary:TextView){
        val row=h.row()
        val height=if(h.resources.configuration.screenHeightDp<420)max(h.touchSize(),px(h,34)) else max(px(h,48),h.touchSize())
        row.addView(cancel,LinearLayout.LayoutParams(0,height,1f))
        row.addView(primary,LinearLayout.LayoutParams(0,height,1.35f).apply{leftMargin=px(h,8)})
        root.addView(row,LinearLayout.LayoutParams(-1,height))
    }
    @JvmStatic fun singleTokenTarget(xdpi:Float,ydpi:Float,density:Float,w:Int,ht:Int)=TokenReveal.singleTokenTarget(xdpi,ydpi,density,w,ht)
    @JvmStatic fun infoRows(heightDp:Int,landscape:Boolean)=TokenReveal.infoRows(heightDp,landscape)
    @JvmStatic private fun direct(h:MainActivity,d:GrimoireData,front:String,back:String,ids:List<String>,after:Runnable?){TokenReveal.present(h,d,front,back,ids,0)}
    @JvmStatic private fun direct(h:MainActivity,d:GrimoireData,front:String,back:String,ids:List<String>,after:Runnable?,customColor:Int,frontArtwork:String,backArtwork:String){TokenReveal.present(h,d,front,back,ids,customColor,frontArtwork,backArtwork)}
    private fun showCharacterFromInfo(h:MainActivity,d:GrimoireData,role:GrimoireData.Role){TokenReveal.role(h,d,role,"Return to characters")}
    private fun revealRole(h:MainActivity,d:GrimoireData,role:GrimoireData.Role){TokenReveal.role(h,d,role,"Return to grimoire")}
    @JvmStatic fun infoColor(front:String):Int=when(front.lowercase(Locale.ROOT)){
        "this is the demon","these are your minions"->0xff751f31.toInt()
        "these characters are not in play"->0xff174e7a.toInt()
        "this character selected you"->0xff225b43.toInt()
        "this player is"->0xff674189.toInt()
        "you are"->0xff43285e.toInt()
        "use your ability?","make a choice","did you vote today?"->0xff80431a.toInt()
        "did you nominate today?"->0xffa35017.toInt()
        else->0
    }
    @JvmStatic fun showPlayer(h:MainActivity,data:GrimoireData,p:GrimoireData.Player?)=TokenReveal.showPlayer(h,data,p)
    @JvmStatic fun presentRole(h:MainActivity,data:GrimoireData,role:GrimoireData.Role?){if(role!=null)revealRole(h,data,role)}
    @JvmStatic fun present(h:MainActivity,data:GrimoireData,front:String,back:String){direct(h,data,front,back,emptyList(),null)}
}
