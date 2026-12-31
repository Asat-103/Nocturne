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
}

