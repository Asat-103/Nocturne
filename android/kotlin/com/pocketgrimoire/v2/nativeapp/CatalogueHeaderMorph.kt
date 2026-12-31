package com.pocketgrimoire.v2.nativeapp

import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Collections
import java.util.WeakHashMap
import java.util.function.IntConsumer
import kotlin.math.abs

/** One in-place collapse geometry for Scripts and Glossary. Width-only
 * movement measures only the small selector; actual viewport-height change
 * remains coalesced to the next native frame. */
internal object CatalogueHeaderMorph {
    private val fitted=Collections.newSetFromMap(WeakHashMap<AnimatedSegments,Boolean>())
    private val morphWidths=WeakHashMap<AnimatedSegments,Int>()
    private data class Pending(var y:Int,var update:IntConsumer)
    private val pending=WeakHashMap<FrameLayout,Pending>()

    @JvmStatic fun fitSourceTabs(a:MainActivity,tabs:AnimatedSegments){
        if(tabs.labels.size!=3||tabs.glyphs.any{!it.isNullOrEmpty()}||!fitted.add(tabs))return
        tabs.addOnLayoutChangeListener{_,l,_,r,_,ol,_,or,_->if(r-l!=or-ol)fitText(a,tabs)}
        fitText(a,tabs)
    }
    @JvmStatic fun boundary(a:MainActivity)=maxOf(1,a.dp(110f))
    @JvmStatic fun canMorph(a:MainActivity,glossary:Boolean):Boolean{
        val w=AdaptiveWindow.of(a)
        return (!glossary||a.data.homebrewDiscovery)&&w.separatingHinge()==null&&!w.cataloguePane()&&!(w.widthDp>=600&&w.heightDp<480)
    }
    @JvmStatic fun queue(morph:FrameLayout?,y:Int,update:IntConsumer?){
        if(morph==null||update==null)return
        val existing=pending[morph]
        if(existing!=null){existing.y=y;existing.update=update;return}
        pending[morph]=Pending(y,update)
        morph.postOnAnimation{val p=pending.remove(morph);if(p!=null&&morph.isAttachedToWindow)p.update.accept(p.y)}
    }
    @JvmStatic fun fraction(a:MainActivity,y:Int,compact:Boolean):Float{
        if(a.data.reduceMotion)return if(compact){if(y<=a.dp(24f))0f else 1f}else{if(y>=a.dp(82f))1f else 0f}
        return (y.toFloat()/boundary(a)).coerceIn(0f,1f)
    }
    private fun smooth(value:Float):Float{val t=value.coerceIn(0f,1f);return t*t*(3-2*t)}
    private fun availableInk(label:TextView,text:String,limit:Float):Float{
        val paint=Paint(label.paint);paint.textSize=limit;val ink=Rect()
        paint.getTextBounds(text,0,text.length,ink)
        return maxOf(paint.measureText(text),ink.right.toFloat())-minOf(0,ink.left)
    }
    private fun applyTextFit(tabs:AnimatedSegments,size:Float){
        for(n in 0 until tabs.childCount){
            val label=tabs.getChildAt(n) as TextView
            if(label.autoSizeTextType!=TextView.AUTO_SIZE_TEXT_TYPE_NONE)label.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
            if(abs(label.textSize-size)>.15f)label.setTextSize(TypedValue.COMPLEX_UNIT_PX,size)
        }
    }
    private fun fitText(a:MainActivity,tabs:AnimatedSegments){
        val limit=13*a.resources.displayMetrics.density*a.uiScale()
        var fit=limit
        for(n in 0 until tabs.childCount){
            val label=tabs.getChildAt(n) as TextView
            val width=label.width-label.compoundPaddingLeft-label.compoundPaddingRight-3
            if(width<=0)return
            fit=minOf(fit,limit*width/maxOf(1f,availableInk(label,tabs.labels[n],limit)))
        }
        applyTextFit(tabs,fit)
    }
    /** Fit compact labels once so a moving track cannot feed repeated text
     * sizing and remeasurement into catalogue scroll. */
    private fun fitMorphText(a:MainActivity,tabs:AnimatedSegments,width:Int){
        if(tabs.labels.size!=3||tabs.glyphs.any{!it.isNullOrEmpty()}||morphWidths[tabs]==width)return
        morphWidths[tabs]=width
        val limit=13*a.resources.displayMetrics.density*a.uiScale()
        var fit=limit
        for(n in 0 until tabs.childCount){
            val label=tabs.getChildAt(n) as TextView
            val available=(width-tabs.paddingLeft-tabs.paddingRight)/tabs.childCount-label.compoundPaddingLeft-label.compoundPaddingRight-3
            fit=minOf(fit,limit*maxOf(1,available)/maxOf(1f,availableInk(label,tabs.labels[n],limit)))
        }
        applyTextFit(tabs,fit)
    }
    @JvmStatic fun apply(a:MainActivity,morph:FrameLayout?,title:TextView?,tabs:AnimatedSegments?,f:Float){
        if(morph==null||title==null||tabs==null||tabs.visibility!=View.VISIBLE)return
        val full=maxOf(1,morph.width);val target=maxOf(1,title.width)
        if(full<=1||target<=1)return
        fitMorphText(a,tabs,target)
        // Shrink entirely within the lower lane, then rise alongside Settings.
        val shrink=smooth(f/.30f);val rise=smooth((f-.30f)/.70f)
        val width=maxOf(1,Math.round(full+(target-full)*shrink))
        val top=Math.round(a.catalogueHeaderTopPx()*(1-rise));val left=Math.round(title.left*shrink)
        val p=tabs.layoutParams as FrameLayout.LayoutParams
        val controlHeight=a.catalogueControlHeightPx()
        if(p.width!=width||p.topMargin!=top||p.leftMargin!=left){
            p.width=width;p.topMargin=top;p.leftMargin=left
            if(tabs.width!=width||tabs.height!=controlHeight)tabs.measure(
                View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(controlHeight,View.MeasureSpec.EXACTLY))
            tabs.layout(left,top,left+width,top+controlHeight)
        }
        val shell=morph.layoutParams as LinearLayout.LayoutParams
        val height=controlHeight+top
        if(shell.height!=height){shell.height=height;morph.layoutParams=shell}
        title.alpha=1-shrink
        title.importantForAccessibility=if(shrink>=.9f)View.IMPORTANT_FOR_ACCESSIBILITY_NO else View.IMPORTANT_FOR_ACCESSIBILITY_YES
        tabs.alpha=1f;tabs.translationY=0f
    }
}
