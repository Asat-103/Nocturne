package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.widget.*
import java.util.Locale
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.TEAMS
import com.pocketgrimoire.v2.nativeapp.ScriptTools.LABELS
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CARD_PAD
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CARD_GAP
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dp
import com.pocketgrimoire.v2.nativeapp.ScriptTools.touch
import com.pocketgrimoire.v2.nativeapp.ScriptTools.space
import com.pocketgrimoire.v2.nativeapp.ScriptTools.cardLogicalWidth
import com.pocketgrimoire.v2.nativeapp.ScriptTools.logoHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.footerHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.concentric
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.press
import com.pocketgrimoire.v2.nativeapp.ScriptTools.t
import com.pocketgrimoire.v2.nativeapp.ScriptTools.button
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.placeIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.titleHeight
import com.pocketgrimoire.v2.nativeapp.ScriptTools.compactText
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CardShimmer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.authorLink
import com.pocketgrimoire.v2.nativeapp.ScriptTools.catalogueScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialEdition
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sameOfficial
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saveIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.inferType
import com.pocketgrimoire.v2.nativeapp.ScriptTools.column
import com.pocketgrimoire.v2.nativeapp.ScriptTools.row
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sectionHeading
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.pair
import com.pocketgrimoire.v2.nativeapp.ScriptTools.get
import com.pocketgrimoire.v2.nativeapp.ScriptTools.toast
import com.pocketgrimoire.v2.nativeapp.ScriptTools.open
import com.pocketgrimoire.v2.nativeapp.ScriptTools.SheetPageView
import com.pocketgrimoire.v2.nativeapp.ScriptTools.showCharacterReference
import com.pocketgrimoire.v2.nativeapp.ScriptTools.overviewRole
import com.pocketgrimoire.v2.nativeapp.ScriptTools.catalogueDetail
import com.pocketgrimoire.v2.nativeapp.ScriptTools.meta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.RoleLine

/** The same measured native script card skeleton and one-shot row reveal. */
internal open class ScriptCardSkeleton(
    a: Activity, @JvmField val still: Boolean, @JvmField val mode: Int
) : View(a) {
    @JvmField var plannedLogoHeight = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val visible = Rect()
    private val rect = RectF()
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; isClickable = false }

    private fun block(c: Canvas, l: Float, t: Float, r: Float, b: Float, corner: Float, highlight: Shader?) {
        if (r <= l || b <= t) return
        var radius = corner
        (context as? MainActivity)?.let {
            val density = resources.displayMetrics.density
            radius = it.corner(radius / Math.max(.01f, density)) * density
        }
        rect.set(l,t,r,b); paint.shader = null; paint.color = MainActivity.LINE
        c.drawRoundRect(rect,radius,radius,paint)
        if (highlight != null) { paint.shader = highlight; c.drawRoundRect(rect,radius,radius,paint); paint.shader = null }
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val p = dp(context,CARD_PAD.toFloat()).toFloat()
        val g = dp(context,CARD_GAP.toFloat()).toFloat()
        val logo = dp(context,(if (plannedLogoHeight > 0) plannedLogoHeight else logoHeight(context,mode)).toFloat()).toFloat()
        val title = titleHeight(context,mode).toFloat()
        val foot = dp(context,footerHeight(context).toFloat()).toFloat()
        val x = ((SystemClock.uptimeMillis()%1300)/1300f)*(w*2)-w
        val rad = dp(context,4f).toFloat()
        val h = if (still) null else LinearGradient(x,0f,x+w*.65f,0f,intArrayOf(0x00ffffff,0x2affffff,0x00ffffff),null,Shader.TileMode.CLAMP)
        block(c,p,p,w-p,p+logo,dp(context,concentric(context,16f,CARD_PAD.toFloat())).toFloat(),h)
        var y=p+logo+g
        block(c,p,y+dp(context,2f),w-p-dp(context,10f),y+Math.min(title-dp(context,2f),dp(context,14f).toFloat()),rad,h)
        if(mode!=1)block(c,p,y+dp(context,17f),Math.max(p+dp(context,6f),w-p-dp(context,24f)),y+title-dp(context,2f),rad,h)
        y+=title+g
        val save=dp(context,48f).toFloat();val gap=space(context,4f).toFloat()
        val statsRight=Math.max(p+dp(context,6f),w-p-save-gap)
        if(mode==0){
            block(c,p,y+dp(context,4f),statsRight,y+dp(context,14f),rad,h)
            block(c,p,y+dp(context,18f),Math.max(p+dp(context,6f),statsRight-dp(context,6f)),y+dp(context,28f),rad,h)
            block(c,p,y+dp(context,32f),Math.max(p+dp(context,6f),statsRight-dp(context,12f)),y+dp(context,42f),rad,h)
        }else{
            block(c,p,y+dp(context,2f),Math.max(p+dp(context,8f),statsRight-dp(context,45f)),y+dp(context,12f),rad,h)
            block(c,p,y+dp(context,15f),Math.max(p+dp(context,8f),statsRight-dp(context,56f)),y+dp(context,25f),rad,h)
            block(c,statsRight-dp(context,38f),y+dp(context,15f),statsRight,y+dp(context,25f),rad,h)
        }
        block(c,w-p-save/2-dp(context,9f),y+foot/2-dp(context,11f),w-p-save/2+dp(context,9f),y+foot/2+dp(context,11f),dp(context,3f).toFloat(),h)
        if(!still && isAttachedToWindow && isShown && alpha>.01f && getLocalVisibleRect(visible)) postInvalidateOnAnimation()
    }
}

internal open class NativeScriptCard(
    @JvmField val a: Activity,@JvmField val data:GrimoireData,
    @JvmField val use:Consumer<org.json.JSONArray>,@JvmField val save:Consumer<org.json.JSONArray>,
    @JvmField val refresh:Runnable?,@JvmField val onUse:Runnable?,@JvmField val mode:Int
):FrameLayout(a){
    @JvmField var content:LinearLayout?=null
    private lateinit var titleRow:LinearLayout
    private lateinit var footer:LinearLayout
    private lateinit var stats:LinearLayout
    private lateinit var logoBox:FrameLayout
    private lateinit var heading:TextView
    private lateinit var by:TextView
    private lateinit var details:TextView
    private lateinit var likes:TextView
    private lateinit var bookmarkBox:FrameLayout
    @JvmField val shimmer=ScriptTools.CardShimmer(a,data.reduceMotion,mode)
    @JvmField var bound=false
    @JvmField var revealed=false
    @JvmField var interactive=false
    @JvmField var boundJson=""
    @JvmField var fullTitle=""
    @JvmField var raster:AsyncCatalogueLogo?=null
    @JvmField var rowReady:Runnable?=null
    @JvmField var plannedLogoHeight=0
    fun planLogo(height:Int){plannedLogoHeight=height;shimmer.plannedLogoHeight=height}
    private var bindTicket=0L
    init{
        background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.SURFACE,MainActivity.LINE,16),null)
        clipChildren=true;isFocusable=false;isClickable=false
        addView(shimmer,LayoutParams(-1,-1))
    }

    private fun ensureContent(){
        if(content!=null)return
        val c=column(a);content=c
        val pad=dp(a,CARD_PAD.toFloat());c.setPadding(pad,pad,pad,pad);addView(c,0,LayoutParams(-1,-1))
        logoBox=FrameLayout(a);c.addView(logoBox,LinearLayout.LayoutParams(-1,dp(a,(if(plannedLogoHeight>0)plannedLogoHeight else logoHeight(a,mode)).toFloat())))
        logoBox.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        titleRow=row(a);titleRow.gravity=Gravity.CENTER_VERTICAL
        c.addView(titleRow,LinearLayout.LayoutParams(-1,titleHeight(a,mode)).apply{topMargin=dp(a,CARD_GAP.toFloat())})
        heading=compactText(a,"",13,MainActivity.TEXT,true).apply{
            setSingleLine(false);maxLines=if(mode==1)1 else 2;breakStrategy=Layout.BREAK_STRATEGY_SIMPLE
            hyphenationFrequency=Layout.HYPHENATION_FREQUENCY_NONE;gravity=(if(mode==1)Gravity.CENTER_VERTICAL else Gravity.BOTTOM) or Gravity.START
            setLineSpacing(-dp(a,1f).toFloat(),1f);ellipsize=TextUtils.TruncateAt.END
        }
        titleRow.addView(heading,LinearLayout.LayoutParams(0,-1,1f));heading.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->fitHeading()}
        likes=compactText(a,"",10,MainActivity.MUTED,false).apply{tag="script-likes";gravity=Gravity.CENTER_VERTICAL or Gravity.START;compoundDrawablePadding=dp(a,3f)}
        footer=row(a);footer.gravity=Gravity.CENTER_VERTICAL
        c.addView(footer,LinearLayout.LayoutParams(-1,dp(a,footerHeight(a).toFloat())).apply{topMargin=dp(a,CARD_GAP.toFloat())})
        stats=column(a);stats.gravity=if(mode==0)Gravity.CENTER_VERTICAL else Gravity.TOP;stats.setPadding(0,if(mode==0)0 else dp(a,1f),0,0)
        by=compactText(a,"",11,MainActivity.MUTED,false).apply{
            setSingleLine(false);setLineSpacing(-dp(a,.65f).toFloat(),1f);breakStrategy=Layout.BREAK_STRATEGY_SIMPLE;hyphenationFrequency=Layout.HYPHENATION_FREQUENCY_NONE
            setSingleLine(true);maxLines=1
        }
        details=compactText(a,"",10,MainActivity.MUTED,false).apply{tag="script-meta"}
        stats.addView(by,LinearLayout.LayoutParams(-1,-2))
        val detailParams=LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(a,1f)}
        val metrics=row(a);metrics.gravity=Gravity.CENTER_VERTICAL
        details.setSingleLine(true);details.setAutoSizeTextTypeUniformWithConfiguration(8,10,1,TypedValue.COMPLEX_UNIT_SP)
        metrics.addView(details,LinearLayout.LayoutParams(0,-2,1f));metrics.addView(likes,LinearLayout.LayoutParams(-2,-2).apply{leftMargin=space(a,4f)});stats.addView(metrics,detailParams)
        footer.addView(stats,LinearLayout.LayoutParams(0,-1,1f))
        bookmarkBox=FrameLayout(a);footer.addView(bookmarkBox,LinearLayout.LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,4f)})
        c.visibility=INVISIBLE;c.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability=FOCUS_BLOCK_DESCENDANTS
    }
    fun titleLines(text:String,width:Int):Int=StaticLayout.Builder.obtain(text,0,text.length,heading.paint,Math.max(1,width))
        .setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build().lineCount
    fun fitHeading(){
        if(mode==1){if(heading.text.toString()!=fullTitle)heading.text=fullTitle;return}
        val w=heading.width-heading.paddingLeft-heading.paddingRight
        if(w<=0||fullTitle.isEmpty())return
        var candidate=fullTitle
        if(titleLines(candidate,w)>2){
            while(titleLines(candidate+"…",w)>2){
                val cut=candidate.lastIndexOf(' ')
                if(cut<=0){candidate=fullTitle;break}
                candidate=candidate.substring(0,cut).trim()
            }
            if(candidate!=fullTitle)candidate+="…"
        }
        if(heading.text.toString()!=candidate)heading.text=candidate
    }
    fun compactLikes(score:Int):String=when{
        score<1000 -> score.toString()
        score<10000 -> String.format(Locale.ROOT,"%.1fk",score/1000f)
        score<1000000 -> "${Math.round(score/1000f)}k"
        else -> String.format(Locale.ROOT,"%.1fM",score/1000000f)
    }
    fun prepare(item:org.json.JSONObject)=prepare(item,false)
    fun prepare(item:org.json.JSONObject,force:Boolean){
        if(!bound||(!force&&boundJson==item.toString()))return
        ++bindTicket;bound=false;revealed=false;interactive=false;boundJson="";raster=null
        content?.let{it.animate().cancel();it.alpha=0f;it.scaleX=1f;it.scaleY=1f;it.visibility=INVISIBLE;it.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;logoBox.removeAllViews()}
        shimmer.animate().cancel();shimmer.alpha=1f;shimmer.visibility=VISIBLE;isClickable=false;isFocusable=false;contentDescription=null;descendantFocusability=FOCUS_BLOCK_DESCENDANTS
    }
    fun complete()=bound&&raster?.isReady()==true
    fun suspendReveal(){
        val c=content?:return;if(!bound)return
        revealed=false;interactive=false;c.animate().cancel();c.alpha=0f;c.scaleX=1f;c.scaleY=1f;c.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        shimmer.animate().cancel();shimmer.alpha=1f;shimmer.visibility=VISIBLE;isFocusable=false;isClickable=false;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    override fun onDetachedFromWindow(){suspendReveal();super.onDetachedFromWindow()}
    override fun onInterceptTouchEvent(event:MotionEvent):Boolean=!interactive||super.onInterceptTouchEvent(event)
    fun reveal(delay:Long,animate:Boolean){
        if(revealed||!complete())return
        val c=content?:return;revealed=true;val ticket=bindTicket;c.animate().cancel();shimmer.animate().cancel()
        val enable=Runnable{
            if(ticket==bindTicket&&bound&&revealed){shimmer.visibility=GONE;shimmer.alpha=0f;c.alpha=1f;c.scaleX=1f;c.scaleY=1f;c.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_AUTO
                descendantFocusability=FOCUS_AFTER_DESCENDANTS;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_AUTO;interactive=true;isFocusable=true;isClickable=true}
        }
        if(!animate||data.reduceMotion||!android.animation.ValueAnimator.areAnimatorsEnabled()){enable.run();return}
        c.pivotX=width/2f;c.pivotY=height/2f;c.alpha=0f;c.scaleX=.965f;c.scaleY=.965f
        shimmer.animate().alpha(0f).setStartDelay(delay).setDuration(160).start()
        c.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(delay).setDuration(220).setInterpolator(android.view.animation.PathInterpolator(.2f,0f,.1f,1f)).withEndAction(enable).start()
    }
    fun bind(item:org.json.JSONObject,rowIndex:Int,animate:Boolean){
        ensureContent();val c=content!!;val ticket=++bindTicket;revealed=false;interactive=false;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        boundJson=item.toString();val script=catalogueScript(item)
        val title=if(script==null)item.optString("name","Untitled") else meta(script).optString("name","Untitled")
        val edition=officialEdition(title);val official=if(sameOfficial(data,script,edition))edition.orEmpty() else ""
        logoBox.removeAllViews()
        val logoTitle=if(mode==1||official.isEmpty())title else ScriptIdentity.officialTitle(official)?:title
        val own=AsyncCatalogueLogo(a,logoTitle,mode==1,Color.red(MainActivity.BG)>160,data.reduceMotion,rowIndex);raster=own
        own.setVisibilityAnchor(this);logoBox.addView(own,LayoutParams(-1,-1))
        fullTitle=title.replace(Regex("\\s+")," ").trim();heading.text=fullTitle;heading.post(::fitHeading)
        var author=item.optString("author",if(script==null)"Unknown author" else meta(script).optString("author","Unknown author"))
        if(author.trim().isEmpty())author=if(official.isEmpty())"Unknown author" else "The Pandemonium Institute"
        by.text=author;authorLink(by,author,a,data,use,save)
        var type=item.optString("script_type");val version=item.optString("version")
        if(type.isEmpty()&&script!=null)type=inferType(data,script)
        if(mode==0&&type.equals("Teensyville",true)&&cardLogicalWidth(a,mode)<175)type="Teensy"
        details.text=type+(if(version.isEmpty())"" else " · v"+version)
        // Botcscripts VersionSerializer exposes score from script__num_votes;
        // favourites are a distinct, unexposed count. Do not mislabel saves.
        val score=item.optInt("score",0).coerceAtLeast(0)
        likes.visibility=if(score>0)VISIBLE else GONE
        likes.text=if(score>0)compactLikes(score) else ""
        likes.contentDescription=if(score>0)"$score likes on botcscripts.com" else null
        if(score>0){likes.setCompoundDrawables(IconGlyph.drawable(a,"material:favorite",MainActivity.MUTED,11),null,null,null);likes.maxLines=1}
        bookmarkBox.removeAllViews()
        val bookmark=saveIcon(a,data,script,save,refresh)
        bookmark.background=RippleDrawable(ColorStateList.valueOf(0x227f7f7f),null,shape(a,Color.WHITE,0,Math.round(concentric(a,16f,CARD_PAD.toFloat()))))
        bookmarkBox.addView(bookmark,LayoutParams(-1,-1))
        contentDescription="Open "+title+", by "+author
        setOnClickListener{if(script==null)toast(a,"This script has no JSON content.") else catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse)}
        if(script!=null){
            val pane=AdaptiveCataloguePane.of(this);val key=GrimoireData.scriptIdentity(script)
            if(pane!=null){pane.register(key,this);pane.restore(key){catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse)}}
            else if(a is MainActivity&&a.screen=="home"&&a.currentHomeTab==1&&!a.scriptsSaved)AdaptiveCataloguePane.restoreCompact(a,this,"scripts:discover",key){catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse)}
        }
        isFocusable=false;isClickable=false;press(a,this);bound=true
        c.animate().cancel();c.visibility=VISIBLE;c.alpha=0f;c.scaleX=1f;c.scaleY=1f;c.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;descendantFocusability=FOCUS_BLOCK_DESCENDANTS
        shimmer.animate().cancel();shimmer.alpha=1f;shimmer.visibility=VISIBLE
        val openLabel=contentDescription.toString()
        own.setReadyListener{if(ticket==bindTicket&&own===raster&&bound){contentDescription=openLabel+(if(own.isFallback())", text logo fallback" else "");rowReady?.run()?:reveal(Math.min(5,rowIndex)*44L,animate)}}
        if(complete())rowReady?.run()?:reveal(0,animate)
    }
}

/** Native vector page fit/pan/zoom with unchanged gesture and clamp rules. */
internal open class NativeSheetPageView(a:Activity,@JvmField val interactive:Boolean):View(a){
    @JvmField var picture:Picture?=null
    @JvmField var zoom=1f
    @JvmField var panX=0f
    @JvmField var panY=0f
    private var downX=0f;private var downY=0f;private var lastX=0f;private var lastY=0f
    private var dragging=false;private var scaled=false
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pinch=ScaleGestureDetector(a,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(detector:ScaleGestureDetector):Boolean{
            scaled=true;val old=zoom;zoom=Math.max(1f,Math.min(5f,zoom*detector.scaleFactor));val f=zoom/old
            panX=(panX+width/2f-detector.focusX)*f-width/2f+detector.focusX
            panY=(panY+height/2f-detector.focusY)*f-height/2f+detector.focusY
            clamp();invalidate();return true
        }
    })
    init{contentDescription="Script sheet. "+if(interactive)"Pinch to zoom, drag to pan, tap to fit." else "Tap to enlarge.";isFocusable=true}
    fun fit()=Math.min((width-2f)/ScriptSheetPdf.W,(height-2f)/ScriptSheetPdf.H)
    fun clamp(){
        val f=Math.max(.001f,fit())*zoom
        val maxX=Math.max(0f,(ScriptSheetPdf.W*f-width)/2);val maxY=Math.max(0f,(ScriptSheetPdf.H*f-height)/2)
        panX=Math.max(-maxX,Math.min(maxX,panX));panY=Math.max(-maxY,Math.min(maxY,panY))
    }
    fun setPage(p:Picture?){picture=p;zoom=1f;panX=0f;panY=0f;invalidate()}
    fun zoomBy(factor:Float){zoom=Math.max(1f,Math.min(5f,zoom*factor));clamp();invalidate()}
    fun reset(){zoom=1f;panX=0f;panY=0f;invalidate()}
    override fun onDraw(c:Canvas){
        super.onDraw(c);val f=Math.max(.001f,fit())*zoom;val w=f*ScriptSheetPdf.W;val h=f*ScriptSheetPdf.H
        val x=(width-w)/2+panX;val y=(height-h)/2+panY
        val now=picture
        if(now==null){paint.color=MainActivity.SURFACE;c.drawRoundRect(RectF(x,y,x+w,y+h),dp(context,7f).toFloat(),dp(context,7f).toFloat(),paint)
            paint.color=MainActivity.LINE;val pad=w*.07f
            for(i in 0 until 12){val yy=y+h*.10f+i*h*.063f;c.drawRoundRect(RectF(x+pad,yy,x+w-pad,yy+h*.024f),3f,3f,paint)}
            return
        }
        c.save();c.clipRect(0,0,width,height);c.translate(x,y);c.scale(f,f);c.clipRect(0,0,ScriptSheetPdf.W,ScriptSheetPdf.H);c.drawPicture(now);c.restore()
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(!interactive)return super.onTouchEvent(e)
        pinch.onTouchEvent(e)
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{downX=e.x;lastX=e.x;downY=e.y;lastY=e.y;dragging=false;scaled=false}
            MotionEvent.ACTION_MOVE->{
                if(!pinch.isInProgress&&!scaled){
                    if(Math.hypot((e.x-downX).toDouble(),(e.y-downY).toDouble())>dp(context,5f))dragging=true
                    if(dragging&&zoom>1){panX+=e.x-lastX;panY+=e.y-lastY;clamp();invalidate()}
                };lastX=e.x;lastY=e.y
            }
            MotionEvent.ACTION_UP->{if(!dragging&&!scaled){if(zoom>1)reset()else zoomBy(2.5f);performClick()}}
        }
        return true
    }
    override fun performClick():Boolean{super.performClick();return true}
}

internal open class NativeSheetViewer(@JvmField val a:Activity,interactive:Boolean):LinearLayout(a){
    @JvmField val pageView=ScriptTools.SheetPageView(a,interactive)
    @JvmField val nav=row(a)
    @JvmField var pages:List<Picture> = emptyList()
    @JvmField var current=0
    @JvmField var printOutput=false
    @JvmField val previous=iconAction(a,"chevron-left","Previous sheet page"){select(current-1)}
    @JvmField val next=iconAction(a,"chevron-right","Next sheet page"){select(current+1)}
    @JvmField val counter=compactText(a,"",12,MainActivity.MUTED,true).apply{gravity=Gravity.CENTER}
    init{
        orientation=VERTICAL;addView(pageView,LayoutParams(-1,0,1f));placeIcon(nav,previous);nav.addView(counter,LayoutParams(0,touch(a),1f));placeIcon(nav,next)
        if(interactive){val fit=button(a,"Fit",false,pageView::reset);fit.contentDescription="Fit whole sheet";nav.addView(fit,LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,6f)})
            val plus=iconAction(a,"plus","Zoom in"){pageView.zoomBy(1.5f)};nav.addView(plus,LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,6f)})}
        addView(nav,LayoutParams(-1,touch(a)));nav.visibility=if(interactive)VISIBLE else GONE
    }
    fun setPages(pages:List<Picture>,index:Int,zoomReader:Boolean){
        this.pages=pages;current=Math.max(0,Math.min(index,pages.size-1));nav.visibility=if(zoomReader||pages.size>1)VISIBLE else GONE;select(current)
    }
    fun select(idx:Int){
        if(pages.isEmpty())return
        current=Math.max(0,Math.min(idx,pages.size-1));pageView.setPage(pages[current]);counter.text="${current+1} / ${pages.size}"
        counter.contentDescription="Page ${current+1} of ${pages.size}"+if(printOutput&&current==pages.size-1)", reverse logo cover" else ""
        previous.isEnabled=current>0;next.isEnabled=current<pages.size-1;previous.alpha=if(current>0)1f else .42f;next.alpha=if(current<pages.size-1)1f else .42f
    }
}

internal open class NativeTagWrap(@JvmField val activity:Activity):ViewGroup(activity){
    private val gap=dp(activity,5f)
    fun append(value:String){
        val chip=t(activity,value,12,MainActivity.TEXT,true);chip.setPadding(dp(activity,8f),dp(activity,5f),dp(activity,8f),dp(activity,5f))
        chip.background=shape(activity,MainActivity.SURFACE,MainActivity.LINE,7);addView(chip,LayoutParams(-2,-2))
    }
    override fun onMeasure(w:Int,h:Int){
        val width=Math.max(1,MeasureSpec.getSize(w));var x=0;var y=0;var line=0
        for(i in 0 until childCount){val child=getChildAt(i);child.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.AT_MOST),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));val cw=child.measuredWidth;val ch=child.measuredHeight
            if(x>0&&x+cw>width){y+=line+gap;x=0;line=0};x+=cw+gap;line=Math.max(line,ch)}
        setMeasuredDimension(resolveSize(width,w),resolveSize(y+line,h))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        var x=0;var y=0;var line=0
        for(i in 0 until childCount){val child=getChildAt(i);val cw=child.measuredWidth;val ch=child.measuredHeight
            if(x>0&&x+cw>width){y+=line+gap;x=0;line=0};child.layout(x,y,x+cw,y+ch);x+=cw+gap;line=Math.max(line,ch)}
    }
}
internal open class NativeDescriptionBlock(@JvmField val a:Activity):LinearLayout(a){
    @JvmField val description:TextView
    @JvmField val toggle:Button
    @JvmField var expanded=true
    @JvmField var hasNotes=false
    init{
        orientation=VERTICAL
        val heading=row(a);val title=sectionHeading(a,"Description","file-text","",MainActivity.GOLD);heading.addView(title,LayoutParams(0,-2,1f))
        toggle=button(a,"Collapse",false){expanded=!expanded;applyState()};heading.addView(toggle,LayoutParams(-2,touch(a)).apply{leftMargin=space(a,6f)})
        toggle.visibility=GONE;add(this,heading,2)
        description=t(a,"",14,MainActivity.TEXT,false);description.setLineSpacing(dp(a,2f).toFloat(),1f);description.maxLines=Int.MAX_VALUE;description.ellipsize=null;add(this,description,5)
    }
    fun applyState(){
        description.maxLines=Int.MAX_VALUE;description.ellipsize=null;description.visibility=if(!hasNotes||expanded)VISIBLE else GONE
        toggle.text=if(expanded)"Collapse" else "Expand";IconGlyph.apply(toggle,if(expanded)"chevron-up" else "chevron-down",MainActivity.TEXT,17,true)
        toggle.contentDescription=if(expanded)"Collapse description" else "Expand description";toggle.visibility=if(hasNotes)VISIBLE else GONE
    }
    fun setNotes(text:String?){
        val wasNotes=hasNotes;hasNotes=text!=null&&text.trim().isNotEmpty();if(!wasNotes)expanded=true
        description.setOnClickListener(null);description.text=if(hasNotes)text else "No notes for this version.";applyState();visibility=VISIBLE
    }
    fun setStatus(text:String,retry:Runnable?){
        hasNotes=false;expanded=true;description.text=text;description.setOnClickListener(if(retry==null)null else OnClickListener{retry.run()});applyState();visibility=VISIBLE
    }
}

internal open class NativeRosterOverview(
    @JvmField val a:Activity,lines:List<ScriptTools.RoleLine>,
    initialCap:Int,abilities:Boolean
):ViewGroup(a){
    @JvmField val roster=column(a)
    @JvmField val supplemental=column(a)
    @JvmField val roleCount=lines.size
    @JvmField val coreCount=lines.count{it.team in listOf("townsfolk","outsider","minion","demon")}
    @JvmField var capHeight=initialCap
    @JvmField var fittedScale=1f
    @JvmField var childW=0
    @JvmField var childH=0
    private var lastWidth=-1;private var lastCap=-1
    private var supplementH=0
    private var primaryMeasuredH=0
    private val supplementGap get()=if(coreCount>0&&supplemental.childCount>0)dp(a,10f) else 0
    init{
        clipChildren=false;clipToPadding=false
        roster.tag="script-fitted-main";roster.clipChildren=false
        supplemental.tag="script-fitted-support";supplemental.clipChildren=false
        addView(roster,LayoutParams(-1,-2));addView(supplemental,LayoutParams(-1,-2))
        for(k in TEAMS.indices){
            val group=lines.filter{it.team==TEAMS[k]};if(group.isEmpty())continue
            // The four starting character types are the actual fit criterion.
            // Travellers and support characters use readable, normal-sized
            // rows below this block and remain available via ordinary scroll.
            val target=if(k<4)roster else supplemental
            val headingRow=row(a).apply{gravity=Gravity.CENTER_VERTICAL}
            val heading=compactText(a,LABELS[k].uppercase(Locale.ROOT),12,MainActivity.GOLD,true)
            CharacterTypeArtwork.applyHeader(heading,TEAMS[k],dp(a,17f),dp(a,4f))
            heading.gravity=Gravity.CENTER_VERTICAL
            headingRow.addView(heading,LinearLayout.LayoutParams(-2,dp(a,19f)))
            val rule=View(a);rule.setBackgroundColor(MainActivity.LINE)
            headingRow.addView(rule,LinearLayout.LayoutParams(0,Math.max(1,dp(a,1f)),1f).apply{leftMargin=dp(a,7f)})
            headingRow.addView(compactText(a,group.size.toString(),11,MainActivity.MUTED,false),LinearLayout.LayoutParams(-2,dp(a,19f)).apply{leftMargin=dp(a,6f)})
            add(target,headingRow,if(target.childCount==0)0 else 6)
            val left=column(a);val right=column(a);val pair=row(a);pair.gravity=Gravity.TOP
            val split=(group.size+1)/2
            for(j in group.indices)add(if(j<split)left else right,overviewRole(a,group[j],abilities),2)
            pair.addView(left,LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=dp(a,7f)})
            pair.addView(right,LinearLayout.LayoutParams(0,-2,1f));add(target,pair,1)
        }
        isFocusable=true;isClickable=true;contentDescription="$roleCount character script overview. Open readable character reference."
        setOnClickListener{showCharacterReference(a,lines)}
    }
    fun setCapHeight(cap:Int){
        val next=Math.max(dp(a,140f),cap);if(next!=capHeight){capHeight=next;requestLayout()}
    }
    override fun onMeasure(ws:Int,hs:Int){
        val w=MeasureSpec.getSize(ws).coerceAtLeast(1)
        if(w!=lastWidth||capHeight!=lastCap||roster.isLayoutRequested||childW<=0){
            // Start at the actual available width, rather than measuring a
            // phone against an unnecessarily wide virtual sheet. Test only
            // readable sizes; dense scripts scroll instead of becoming tiny.
            val floor=.90f
            var bestW=w;var best=1f;var bestScore=Float.NEGATIVE_INFINITY
            if(coreCount>0){
                var candidate=w
                while(candidate<=(w/floor).toInt()){
                    roster.measure(MeasureSpec.makeMeasureSpec(candidate,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
                    val naturalH=roster.measuredHeight.coerceAtLeast(1)
                    val fit=minOf(1f,w.toFloat()/candidate,capHeight.toFloat()/naturalH).coerceAtLeast(floor)
                    val actualFit=minOf(fit,w.toFloat()/candidate).coerceAtLeast(floor)
                    val scroll=maxOf(0f,naturalH*actualFit-capHeight)
                    val score=actualFit-scroll/(maxOf(1,capHeight)*4f)
                    if(score>bestScore){bestScore=score;bestW=candidate;best=actualFit}
                    candidate+=maxOf(1,dp(a,12f))
                }
            }
            childW=bestW
            roster.measure(MeasureSpec.makeMeasureSpec(childW,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
            childH=roster.measuredHeight
            fittedScale=best
            primaryMeasuredH=Math.ceil((childH*fittedScale).toDouble()).toInt()
            lastWidth=w;lastCap=capHeight
        }
        supplemental.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
        supplementH=supplemental.measuredHeight
        setMeasuredDimension(resolveSize(w,ws),resolveSize(maxOf(1,primaryMeasuredH+supplementGap+supplementH),hs))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val left=maxOf(0,Math.round((width-childW*fittedScale)/2))
        roster.pivotX=0f;roster.pivotY=0f;roster.scaleX=fittedScale;roster.scaleY=fittedScale
        roster.layout(left,0,left+childW,childH)
        val top=primaryMeasuredH+supplementGap
        supplemental.layout(0,top,width,top+supplementH)
    }
}
