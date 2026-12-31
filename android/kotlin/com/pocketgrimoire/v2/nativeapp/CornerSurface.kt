package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import kotlin.math.abs

/**
 * Shape policy: standalone controls keep one uniform nominal radius; joined
 * pieces retain the explicitly provided eight components. Concentric geometry
 * is opt-in, and only a genuinely full, symmetrically inset rectangle can
 * derive its uniform radius from a measured enclosing surface.
 *
 * In particular, a button near a corner of a scrolled or clipped sheet is
 * not itself a nested border. It must not inherit a single square corner.
 */
internal open class CornerSurface : GradientDrawable {
    private var nominal=0f
    private var explicit:FloatArray?=null
    private var nested=false
    private var applying=false
    private var geometryStamp=Long.MIN_VALUE
    private var shapeEpoch=0
    constructor():super()
    constructor(orientation:Orientation,colors:IntArray):super(orientation,colors)

    companion object {
        /** Mark only deliberate inset plates; apply to both ripple and content. */
        @JvmStatic fun <T:Drawable> concentric(drawable:T):T {
            if(drawable is CornerSurface) drawable.enableConcentric()
            if(drawable is LayerDrawable)for(i in 0 until drawable.numberOfLayers)drawable.getDrawable(i)?.let{concentric(it)}
            return drawable
        }
        private fun owner(d:Drawable):View?{
            var callback=d.callback
            repeat(8){when(callback){is View->return callback as View;is Drawable->callback=(callback as Drawable).callback;else->return null}}
            return null
        }
        private fun surface(d:Drawable?):GradientDrawable?=when(d){
            is CornerSurface->d
            is GradientDrawable->if(d.shape==RECTANGLE)d else null
            is LayerDrawable->{var found:GradientDrawable?=null;for(i in 0 until d.numberOfLayers){if(d.getId(i)==android.R.id.mask)continue;found=surface(d.getDrawable(i));if(found!=null)break};found}
            else->null
        }
        private fun uniformRadius(g:GradientDrawable,w:Int,h:Int):Float?{
            if(g is CornerSurface)g.applyShape()
            val mixed=g.cornerRadii
            if(mixed==null)return CornerStyles.cap(g.cornerRadius,w.toFloat(),h.toFloat())
            if(mixed.size!=8)return null
            val actual=CornerMath.limitRadii(mixed,w.toFloat(),h.toFloat())
            return actual[0].takeIf{r->actual.all{abs(it-r)<.01f}}
        }
    }
    private fun enableConcentric(){nested=true;geometryStamp=Long.MIN_VALUE;applyShape()}
    override fun setCornerRadius(radius:Float){nominal=CornerMath.safe(radius);explicit=null;geometryStamp=Long.MIN_VALUE;applyShape()}
    override fun setCornerRadii(radii:FloatArray?){explicit=radii?.clone();nominal=0f;geometryStamp=Long.MIN_VALUE;applyShape()}
    override fun onBoundsChange(bounds:Rect){super.onBoundsChange(bounds);applyShape()}
    override fun draw(canvas:Canvas){applyShape();super.draw(canvas)}

    private data class ParentInset(val radius:Float,val inset:Float,val signature:Long)
    private fun measureFullInset(b:Rect):ParentInset?{
        val v=owner(this)?:return null
        if(v.width<=0||v.height<=0||abs(v.width-b.width())>2||abs(v.height-b.height())>2)return null
        val tolerance=maxOf(1f,v.resources.displayMetrics.density*1.25f)
        var x=b.left.toFloat();var y=b.top.toFloat();var child=v
        for(depth in 0 until 12){
            val p=child.parent as? View?:break
            x+=child.left-p.scrollX;y+=child.top-p.scrollY
            val g=surface(p.background)
            if(g!=null&&g!==this&&p.width>0&&p.height>0){
                val pb=g.bounds
                val left=x-pb.left;val top=y-pb.top;val right=pb.right-x-b.width();val bottom=pb.bottom-y-b.height()
                if(pb.width()>0&&pb.height()>0&&left>=-.5f&&top>=-.5f&&right>=-.5f&&bottom>=-.5f){
                    // A deliberate perimeter inset, not a small card/button by one edge.
                    val radius=uniformRadius(g,pb.width(),pb.height())
                    if(radius!=null&&radius>0f){
                        val inset=maxOf(left,right,top,bottom)
                        if(abs(left-right)<=tolerance&&abs(top-bottom)<=tolerance&&inset<=radius+tolerance){
                            var signature=System.identityHashCode(g).toLong()
                            signature=signature*31+radius.toRawBits();signature=signature*31+inset.toRawBits()
                            return ParentInset(radius,maxOf(0f,inset),signature)
                        }
                        return null
                    }
                    // A shaped mixed ancestor is a separate joined element and never
                    // supplies independent radii to an ordinary inner control.
                    if(g.cornerRadii?.any{it>0f}==true)return null
                }
            }
            child=p
        }
        return null
    }
    private fun applyShape(){
        if(applying)return
        applying=true
        try{
            val b=bounds
            val measured=b.width()>0&&b.height()>0
            val parent=if(measured&&nested&&explicit==null)measureFullInset(b)else null
            // For the overwhelmingly common standalone/mixed shape we do not
            // scan view ancestors on every draw or react to their scrolling.
            var stamp=b.width().toLong()*1099511628211L+b.height()
            stamp=stamp*31+(parent?.signature?:0L)
            if(stamp==geometryStamp)return
            geometryStamp=stamp
            val given=explicit
            if(given!=null){
                val target=if(measured)CornerMath.limitRadii(given,b.width().toFloat(),b.height().toFloat())else given.clone()
                if(!target.contentEquals(cornerRadii?:FloatArray(0))){super.setCornerRadii(target);shapeEpoch++}
            }else{
                var radius=if(measured)CornerStyles.cap(nominal,b.width().toFloat(),b.height().toFloat())else nominal
                if(parent!=null)radius=minOf(radius,maxOf(0f,parent.radius-parent.inset))
                if(cornerRadii!=null||java.lang.Float.compare(radius,cornerRadius)!=0){super.setCornerRadius(radius);shapeEpoch++}
            }
        }finally{applying=false}
    }
}
