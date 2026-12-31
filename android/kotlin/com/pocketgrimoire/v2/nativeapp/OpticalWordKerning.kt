package com.pocketgrimoire.v2.nativeapp

import java.nio.ByteBuffer
import java.util.Arrays
import kotlin.math.*

/** Baseline-relative horizontal silhouette kerning from immutable bundled glyph profiles. */
object OpticalWordKerning {
    private const val N=224;private const val MIN=-1.2f;private const val STEP=.008f
    private const val TOP_PAD=.003f;private const val FACE_GAP=.026f
    private val GLYPHS=HashMap<Int,ShortArray>().apply{
        for(s in SkullHorizontalGlyphs.ROWS){val buf=ByteBuffer.wrap(s);val row=ShortArray(buf.remaining()/2){buf.short};put(row[0].toInt(),row)}
    }
    class Contour(metric:SkullLayout.Metric,scale:Float){
        @JvmField val width=metric.w*scale;@JvmField val factor=scale
        @JvmField val left=FloatArray(N){Float.POSITIVE_INFINITY};@JvmField val right=FloatArray(N){Float.NEGATIVE_INFINITY};@JvmField val known:Boolean
        init{
            var cursor=0;var minX=Int.MAX_VALUE;var all=true;val glyphs=ArrayList<ShortArray>();var i=0
            while(i<metric.text.length){val cp=metric.text.codePointAt(i);i+=Character.charCount(cp);val g=GLYPHS[cp];if(g==null){all=false;break};minX=min(minX,cursor+g[2]);cursor+=g[1];glyphs.add(g)}
            known=all&&glyphs.isNotEmpty()
            if(!known)stamp(-metric.top*scale,(metric.h-metric.top)*scale,0f,width)
            else{cursor=0;val unit=scale/SkullLayoutData.EM;for(g in glyphs){for(k in 0 until g[4].toInt()){val l=g[5+k*2];val r=g[6+k*2];if(l>r)continue;val y=-(g[3]+k+1)*SkullHorizontalGlyphs.STEP*unit;val b=-(g[3]+k)*SkullHorizontalGlyphs.STEP*unit;stamp(y,b,(cursor+l-minX)*unit,(cursor+r-minX)*unit)};cursor+=g[1]}}
        }
        private fun stamp(y:Float,b:Float,l:Float,r:Float){val from=max(0,floor((y-TOP_PAD-MIN)/STEP).toInt());val to=min(N-1,floor((b+TOP_PAD-MIN)/STEP).toInt());for(k in from..to){left[k]=min(left[k],l);right[k]=max(right[k],r)}}
    }
    @JvmStatic fun advance(a:Contour,b:Contour):Float{val scale=min(a.factor,b.factor);val large=max(a.factor,b.factor);if(!a.known||!b.known)return a.width+.052f*large
        var safety=Float.NEGATIVE_INFINITY;val facing=FloatArray(N);var count=0
        for(k in 0 until N){if(!a.right[k].isFinite()||!b.left[k].isFinite())continue;val d=a.right[k]-b.left[k];facing[count++]=d;safety=max(safety,d+FACE_GAP*large)}
        if(count==0)return a.width+.045f*large;Arrays.sort(facing,0,count);val typical=facing[((count-1)*.55f).toInt()];val optical=typical+.10f*scale;return max(.06f,max(a.width-.30f*scale,max(safety,optical)))
    }
    @JvmStatic fun residualGap(a:Contour,b:Contour,advance:Float):Float{if(!a.known||!b.known)return 0f;val gap=FloatArray(N);var count=0;for(k in 0 until N)if(a.right[k].isFinite()&&b.left[k].isFinite())gap[count++]=advance+b.left[k]-a.right[k];if(count==0)return 0f;Arrays.sort(gap,0,count);return gap[count/2]/max(.01f,min(a.factor,b.factor))}
    @JvmStatic fun clearance(a:Contour,b:Contour):Float{var req=Float.NEGATIVE_INFINITY;val margin=FACE_GAP*max(a.factor,b.factor);for(k in 0 until N)if(a.right[k].isFinite()&&b.left[k].isFinite())req=max(req,a.right[k]-b.left[k]+margin);return req}
}
