package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * One physical navigation surface. Its route/tool contents are interchangeable,
 * but the host is retained across page replacement and the outgoing glyphs
 * become noninteractive visual layers of that same surface while it changes.
 * The destination layout owns all hit targets from the beginning.
 */
internal class PersistentTabBar(private val h:MainActivity) {
    val frame=FrameLayout(h).apply {
        tag="persistent-tab-bar";clipChildren=false;clipToPadding=false
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private data class Ink(val key:String,val bitmap:Bitmap,val bounds:RectF,val alpha:Float)
    private data class Cell(val view:View,val dx:Float,val dy:Float,val sx:Float,val sy:Float,val alpha:Float,val decorative:Boolean=false)
    private data class Ghost(val ink:Ink,val drawable:BitmapDrawable,val start:RectF,val end:RectF)
    private var mounted:View?=null
    private var pending:List<Ink> = emptyList()
    private var ghosts=emptyList<Ghost>()
    private var live=emptyList<Cell>()
    private var motion:ValueAnimator?=null
    private var generation=0
    private fun bounds(v:View):RectF {
        val xy=IntArray(2);v.getLocationOnScreen(xy)
        // getLocationOnScreen includes the local pivot transform; account for its
        // scale in the extent, so retarget starts at the rendered rectangle.
        return RectF(xy[0].toFloat(),xy[1].toFloat(),xy[0]+v.width*v.scaleX,xy[1]+v.height*v.scaleY)
    }
    private fun key(view:View):String? {
        val tag=view.tag as? String
        if(tag?.startsWith("route-")==true)return tag
        if(tag in listOf("home-nav-indicator","grimoire-in-game-chip","grimoire-tab-outline"))return "decor-$tag"
        if(view is TextView&&view.isClickable&&view.parent is LinearLayout) {
            val tool=view.contentDescription?.toString() ?: return null
            return if(tag=="dock-home")"route-8" else "tool-$tool"
        }
        return null
    }
    private fun cells(root:View?):List<Pair<String,View>> {
        if(root==null)return emptyList()
        val result=ArrayList<Pair<String,View>>()
        fun walk(v:View){
            if(v.visibility!=View.VISIBLE)return
            val k=key(v);if(k!=null){result.add(k to v);return}
            if(v is ViewGroup)for(i in 0 until v.childCount)walk(v.getChildAt(i))
        }
        walk(root);return result
    }
    private fun canAnimate()=!h.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()
    private fun snapshot(key:String,v:View):Ink? {
        val b=bounds(v);if(v.width<1||v.height<1||v.alpha<=.01f)return null
        val viewport=bounds(frame);if(!RectF.intersects(b,viewport))return null
        val bitmap=Bitmap.createBitmap(v.width,v.height,Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bitmap));return Ink(key,bitmap,b,v.alpha)
    }
    /** Read the exact rendered state before replacing a root or retargeting. */
    fun capture() {
        if(!canAnimate()||mounted==null||frame.parent==null){finish();pending=emptyList();return}
        val xy=IntArray(2);frame.getLocationOnScreen(xy)
        val current=ghosts.mapNotNull {
            if(it.drawable.alpha<3)null else Ink(it.ink.key,it.ink.bitmap,RectF(it.drawable.bounds).apply{offset(xy[0].toFloat(),xy[1].toFloat())},it.drawable.alpha/255f)
        }
        // At most two layers per semantic slot survive rapid reversals. This
        // bounds bitmap memory while retaining both distinct glyph states.
        pending=(current+cells(mounted).mapNotNull{(key,v)->snapshot(key,v)})
            .groupBy{it.key}.values.flatMap{it.sortedByDescending(Ink::alpha).take(2)}
            .sortedByDescending(Ink::alpha).take(24)
        finish()
    }
    fun detach(){(frame.parent as? ViewGroup)?.removeView(frame)}
    fun mount(view:View,parent:FrameLayout,params:FrameLayout.LayoutParams) {
        val same=view===mounted
        if(frame.parent!==parent){detach();parent.addView(frame,FrameLayout.LayoutParams(params))}
        else frame.layoutParams=FrameLayout.LayoutParams(params)
        if(!same){
            finish()
            frame.removeAllViews()
            (view.parent as? ViewGroup)?.removeView(view)
            frame.addView(view,FrameLayout.LayoutParams(-1,-1))
            mounted=view
        }
        frame.elevation=view.elevation;frame.bringToFront()
        val source=pending;pending=emptyList()
        if(source.isEmpty()||!canAnimate())return
        val next=++generation
        // Perform before the first frame after the destination's real layout.
        // This avoids showing the newly laid-out toolbar for one frame.
        val listener=object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean{
                frame.viewTreeObserver.removeOnPreDrawListener(this)
                if(generation==next&&mounted===view&&frame.parent!=null)begin(source)
                return true
            }
        }
        frame.viewTreeObserver.addOnPreDrawListener(listener);frame.invalidate()
    }
    private fun begin(source:List<Ink>) {
        val target=cells(mounted).filter{(_,v)->v.width>0&&v.height>0}
        if(target.isEmpty()||!canAnimate())return
        val xy=IntArray(2);frame.getLocationOnScreen(xy)
        fun local(rect:RectF)=RectF(rect).apply{offset(-xy[0].toFloat(),-xy[1].toFloat())}
        fun distance(a:RectF,b:RectF):Float{val x=a.centerX()-b.centerX();val y=a.centerY()-b.centerY();return x*x+y*y}
        val ends=target.map{(k,v)->k to bounds(v)}
        live=target.map{(key,v)->
            val end=bounds(v)
            val match=source.filter{it.key==key}.maxByOrNull{it.alpha}?:source.minByOrNull{distance(it.bounds,end)}!!
            val start=if(key.startsWith("decor-"))end else match.bounds
            Cell(v,start.centerX()-end.centerX(),start.centerY()-end.centerY(),(start.width()/end.width()).coerceIn(.55f,1.6f),(start.height()/end.height()).coerceIn(.55f,1.6f),v.alpha,key.startsWith("decor-"))
        }
        ghosts=source.map{ink->
            val end=if(ink.key.startsWith("decor-"))ends.firstOrNull{it.first==ink.key}?.second?:ink.bounds else (ends.firstOrNull{it.first==ink.key}?:ends.minByOrNull{distance(ink.bounds,it.second)}!!).second
            val bitmap=BitmapDrawable(h.resources,ink.bitmap);bitmap.setFilterBitmap(true)
            frame.overlay.add(bitmap);Ghost(ink,bitmap,local(ink.bounds),local(end))
        }
        fun apply(f:Float){
            for(cell in live){if(!cell.decorative){cell.view.translationX=cell.dx*(1-f);cell.view.translationY=cell.dy*(1-f);cell.view.scaleX=1+(cell.sx-1)*(1-f);cell.view.scaleY=1+(cell.sy-1)*(1-f)};cell.view.alpha=cell.alpha*f}
            for(ghost in ghosts){
                val a=ghost.start;val b=ghost.end
                fun mix(x:Float,y:Float)=Math.round(x+(y-x)*f)
                ghost.drawable.setBounds(mix(a.left,b.left),mix(a.top,b.top),mix(a.right,b.right),mix(a.bottom,b.bottom))
                ghost.drawable.alpha=Math.round(255*ghost.ink.alpha*(1-f))
            }
        }
        apply(0f)
        val anim=ValueAnimator.ofFloat(0f,1f);motion=anim;anim.duration=260
        anim.interpolator=PathInterpolator(.22f,0f,.18f,1f)
        anim.addUpdateListener{if(motion===anim)apply(it.animatedValue as Float)}
        anim.addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){if(motion===anim)finish()}})
        anim.start()
    }
    private fun finish() {
        generation++
        val previous=motion;motion=null;previous?.cancel()
        for(cell in live){if(!cell.decorative){cell.view.translationX=0f;cell.view.translationY=0f;cell.view.scaleX=1f;cell.view.scaleY=1f};cell.view.alpha=cell.alpha}
        for(ghost in ghosts)frame.overlay.remove(ghost.drawable)
        live=emptyList();ghosts=emptyList()
    }
    companion object{
        /** Elevation follows the dock even though its parent is shared. */
        fun syncDock(dock:View?){
            val wrapper=dock?.parent as? FrameLayout ?: return
            if(wrapper.tag=="persistent-tab-bar"){wrapper.elevation=dock.elevation;wrapper.bringToFront()}
        }
    }
}
