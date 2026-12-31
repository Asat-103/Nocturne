package com.pocketgrimoire.v2.nativeapp

import kotlin.math.max
import kotlin.math.min

/** Pure shared geometry for concentric nested rounded surfaces. */
object CornerMath {
    @JvmStatic fun safe(n: Float): Float = if (n.isFinite()) max(0f,n) else 0f
    @JvmStatic fun nominalInner(outer: Float,inset: Float,factor: Float): Float {
        val f=safe(factor)
        return if (f==0f) 0f else max(0f,safe(outer)*f-safe(inset))/f
    }
    @JvmStatic fun insetRadii(outer: FloatArray?,left: Float,top: Float,right: Float,bottom: Float,
                              factor: Float,density: Float): FloatArray {
        require(outer?.size==4) { "Four outer corner radii required" }
        val h=floatArrayOf(safe(left),safe(right),safe(right),safe(left))
        val v=floatArrayOf(safe(top),safe(top),safe(bottom),safe(bottom))
        val f=safe(factor); val d=safe(density)
        return FloatArray(8) { component ->
            val i=component/2
            val radius=safe(outer!![i])*f
            max(0f,radius-(if(component%2==0) h[i] else v[i]))*d
        }
    }
    @JvmStatic fun limitRadii(radii: FloatArray?,width: Float,height: Float): FloatArray {
        require(radii?.size==8) { "Eight radius components required" }
        val out=FloatArray(8){safe(radii!![it])}
        val w=safe(width); val h=safe(height)
        val sums=floatArrayOf(out[0]+out[2],out[6]+out[4],out[1]+out[7],out[3]+out[5])
        var f=1f
        for (i in sums.indices) if (sums[i]>0) f=min(f,(if(i<2) w else h)/sums[i])
        for (i in out.indices) out[i]*=f
        return out
    }

    /** Child corner arcs sharing the parent's corner are inset concentrically,
     * using measured radii (after the parent has been capped). Non-aligned
     * corners remain independent, e.g. the inside ends of two side-by-side
     * actions. Insets are in actual pixels and may differ by axis. */
    @JvmStatic fun concentricRadii(outer: FloatArray, requested: FloatArray,
                                    left: Float, top: Float, right: Float, bottom: Float,
                                    childWidth: Float, childHeight: Float, proximity: Float): FloatArray {
        require(outer.size==8 && requested.size==8)
        val h=floatArrayOf(safe(left),safe(right),safe(right),safe(left))
        val v=floatArrayOf(safe(top),safe(top),safe(bottom),safe(bottom))
        val w=safe(childWidth);val ht=safe(childHeight)
        val result=limitRadii(requested,w,ht)
        for(i in 0..3) {
            val x=i*2;val y=x+1
            // Only the corners actually adjacent to the ancestor's corner
            // should inherit its arc. Deep/central controls are standalone.
            if(h[i]<=max(safe(outer[x]),safe(proximity)) && v[i]<=max(safe(outer[y]),safe(proximity))) {
                result[x]=min(result[x],min(w*.5f,max(0f,safe(outer[x])-h[i])))
                result[y]=min(result[y],min(ht*.5f,max(0f,safe(outer[y])-v[i])))
            }
        }
        return limitRadii(result,w,ht)
    }
    @JvmStatic fun uniformRadii(radius:Float):FloatArray = FloatArray(8){safe(radius)}
}

