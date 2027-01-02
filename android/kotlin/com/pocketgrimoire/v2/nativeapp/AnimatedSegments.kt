package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.*
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.IntConsumer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Shared segmented native control. Selection owns one continuous indicator;
 * generation stamps prevent a cancelled animation from dispatching a stale action. */
internal class AnimatedSegments(a:Activity, options:Array<String>, icons:Array<String?>?, initial:Int, callback:IntConsumer?) : LinearLayout(a) {
    @JvmField val owner=a
    @JvmField val app=a as? MainActivity
    @JvmField val labels=options.clone()
    @JvmField val glyphs=icons?.clone() ?: arrayOfNulls<String>(options.size)
    @JvmField val changed=callback
    @JvmField val indicatorPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    @JvmField val indicator=RectF()
    private var motion:ValueAnimator?=null
    private var selected=initial.coerceIn(0,options.lastIndex.coerceAtLeast(0))
    private var position=selected.toFloat()
    private var flex=0f
    private var afterAnimation=false
    private var generation=0
    private var queued=-1
    private var descriptions:Array<String>?=null
    private val density=resources.displayMetrics.density
    private val inset=max(2,Math.round(4*density))
    private val gap=max(1,Math.round(density))
    private var trackRadius=12f
    private val segments:Array<Segment>

    init{
        require(options.size>=2&&(icons==null||icons.size==options.size)){"segments"}
        orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
        setPadding(inset,0,inset,0);minimumHeight=Math.round(48*density)
        clipChildren=false;clipToPadding=false
        background=app?.bg(MainActivity.BG,MainActivity.LINE,12f)?:GradientDrawable().apply{
            setColor(MainActivity.BG);cornerRadius=12*density;setStroke(gap,MainActivity.LINE)
        }
        setWillNotDraw(false)
        segments=Array(options.size){ i->
            Segment(i).also{addView(it,LayoutParams(0,LayoutParams.MATCH_PARENT,1f))}
        }
        updateSelection();updateColors()
    }

    fun setTrackRadius(radius:Float):AnimatedSegments {
        trackRadius=max(0f,radius)
        if(app!=null)background=app.bg(MainActivity.BG,MainActivity.LINE,trackRadius)
        else (background as? GradientDrawable)?.cornerRadius=trackRadius*density
        invalidate();return this
    }
    fun setSelectionActionAfterAnimation(value:Boolean):AnimatedSegments{afterAnimation=value;return this}
    fun setContentDescriptions(names:Array<String>?):AnimatedSegments {
        if(names!=null&&names.size==segments.size){descriptions=names.clone();updateSelection()}
        return this
    }
    fun setOptionTypefaces(faces:Array<Typeface?>?):AnimatedSegments {
        require(faces!=null&&faces.size==segments.size){"option fonts"}
        for(i in faces.indices){
            val segment=segments[i];faces[i]?.let{segment.typeface=it}
            val lp=segment.layoutParams as LayoutParams
            lp.weight=1f
            segment.layoutParams=lp
        }
        requestLayout()
        return this
    }
    fun selectedIndex()=selected
    fun indicatorPosition()=position
    fun indicatorBounds()=RectF(indicator)
    private fun reduced()=(app?.data?.reduceMotion==true)||!ValueAnimator.areAnimatorsEnabled()
    private fun mix(a:Int,b:Int,f0:Float):Int {
        val f=f0.coerceIn(0f,1f)
        return Color.argb(Math.round(Color.alpha(a)+(Color.alpha(b)-Color.alpha(a))*f),
            Math.round(Color.red(a)+(Color.red(b)-Color.red(a))*f),
            Math.round(Color.green(a)+(Color.green(b)-Color.green(a))*f),
            Math.round(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f))
    }
    private fun updateColors(){
        for(i in segments.indices){
            val active=max(0f,1-abs(position-i));val color=mix(MainActivity.TEXT,MainActivity.ON_ACCENT,active)
            segments[i].setTextColor(color);segments[i].glyph?.setTint(color);segments[i].invalidate()
        }
        invalidate()
    }
    private fun updateSelection(){
        for(i in segments.indices){
            val child=segments[i];val active=i==selected;child.isSelected=active
            val desc=descriptions?.get(i)?:if(labels[i].isEmpty())glyphs[i] else labels[i]
            child.contentDescription=desc.toString()+if(active)", selected" else ""
        }
    }
    fun setSelectedIndex(index:Int,animate:Boolean){select(index,animate,false)}
    fun setLabel(index:Int,label:String?){
        if(index !in labels.indices||label==null||label==labels[index])return
        labels[index]=label;segments[index].refreshText();updateSelection();requestLayout()
    }
    private fun select(index:Int,animate:Boolean,notify:Boolean){
        if(index !in segments.indices||index==selected)return
        val ticket=++generation
        motion?.cancel();queued=-1;selected=index;updateSelection()
        if(notify&&afterAnimation)queued=index
        if(!animate||reduced()||!isLaidOut){
            position=index.toFloat();flex=0f;updateColors();finish(ticket)
        }else{
            motion=ValueAnimator.ofFloat(position,index.toFloat()).apply{
                duration=210;interpolator=PathInterpolator(.22f,.08f,.18f,1f)
                addUpdateListener{position=it.animatedValue as Float;flex=kotlin.math.sin(Math.PI*it.animatedFraction).toFloat();updateColors()}
                addListener(object:AnimatorListenerAdapter(){
                    override fun onAnimationEnd(animation:Animator){if(ticket==generation){position=selected.toFloat();flex=0f;updateColors();finish(ticket)}}
                })
                start()
            }
        }
        if(notify&&!afterAnimation)changed?.accept(index)
    }
    private fun finish(ticket:Int){if(ticket!=generation)return;val next=queued;queued=-1;if(next>=0)changed?.accept(next)}
    override fun dispatchDraw(c:Canvas){
        val i=Math.floor(position.toDouble()).toInt().coerceIn(0,segments.lastIndex);val j=min(segments.lastIndex,i+1)
        val f=(position-i).coerceIn(0f,1f);val from=segments[i];val to=segments[j]
        val l=from.left+(to.left-from.left)*f+gap;val r=from.right+(to.right-from.right)*f-gap
        val top=inset.toFloat();val bottom=(height-inset).toFloat()
        if(r>l&&bottom>top){
            val spread=min(2*density,(r-l)*.018f)*flex
            indicator.set(max(inset.toFloat(),l-spread),top,min(width-inset.toFloat(),r+spread),bottom)
            val outer=if(app==null)trackRadius*density else app.dp(app.corner(trackRadius)).toFloat()
            val radius=min((bottom-top)/2,min((r-l)/2,max(0f,outer-inset-gap)))
            indicatorPaint.color=MainActivity.GOLD;c.drawRoundRect(indicator,radius,radius,indicatorPaint)
            app?.textureRound(c,indicator,radius,MainActivity.GOLD)
        }
        super.dispatchDraw(c)
    }
    override fun onDetachedFromWindow(){
        generation++;queued=-1;motion?.cancel();motion=null;position=selected.toFloat();flex=0f;updateColors();super.onDetachedFromWindow()
    }
    private inner class Segment(val index:Int):TextView(owner){
        val glyph:Drawable?
        init{
            gravity=Gravity.CENTER;isSingleLine=true;ellipsize=TextUtils.TruncateAt.END
            setPadding(gap*2,0,gap*2,0);includeFontPadding=false;textSize=13f
            if(app!=null){typeface=AppTypography.bold(app,app.data.bodyFont);setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,13*density*app.uiScale())}
            val scale=app?.uiScale()?:1f
            setAutoSizeTextTypeUniformWithConfiguration(max(1,Math.round(9*density*scale)),max(2,Math.round(13*density*scale)),1,android.util.TypedValue.COMPLEX_UNIT_PX)
            val icon=glyphs[index]
            glyph=if(icon.isNullOrEmpty())null else IconGlyph.drawable(owner,icon,MainActivity.TEXT,if(labels[index].isEmpty())20 else 15)
            refreshText()
            isFocusable=true;isClickable=true;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES
            app?.pressFeedback(this)
            setOnClickListener{
                if(index!=selected){app?.haptic();select(index,true,true);sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED)}
            }
        }
        fun refreshText(){
            val label=UiLabels.display(labels[index])?:labels[index]
            val art=glyph
            text=if(art==null)label else SpannableString(if(label.isEmpty())"\uFFFC" else "\uFFFC\u2009 $label").apply{
                setSpan(ImageSpan(art,ImageSpan.ALIGN_CENTER),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        override fun onInitializeAccessibilityNodeInfo(info:AccessibilityNodeInfo){
            super.onInitializeAccessibilityNodeInfo(info)
            info.className="android.widget.RadioButton";info.isCheckable=true;info.isChecked=index==selected;info.isSelected=index==selected
        }
    }
}
