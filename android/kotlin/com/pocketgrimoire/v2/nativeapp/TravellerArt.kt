package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.util.LruCache

/** Only used when a supplied neutral Traveller image is absent. A dual art
 * composite uses existing colour variants, or split-tints a supplied homebrew
 * raster; original pixels and alpha are never changed in place. */
internal object TravellerArt {
    private data class Key(val base:Bitmap,val blue:Bitmap?,val red:Bitmap?)
    private val cache=object:LruCache<Key,Bitmap>(4*1024*1024){
        override fun sizeOf(key:Key,value:Bitmap)=value.byteCount
    }
    @Synchronized fun split(base:Bitmap,blue:Bitmap?,red:Bitmap?):Bitmap {
        if(base.isRecycled || base.width<=0 || base.height<=0)return base
        val key=Key(base,blue,red);cache.get(key)?.let{return it}
        val result=Bitmap.createBitmap(base.width,base.height,Bitmap.Config.ARGB_8888)
        val c=Canvas(result);val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val dest=RectF(0f,0f,result.width.toFloat(),result.height.toFloat())
        fun tint(r:Float,g:Float,b:Float)=ColorMatrixColorFilter(floatArrayOf(
            .213f*r,.715f*r,.072f*r,0f,0f,
            .213f*g,.715f*g,.072f*g,0f,0f,
            .213f*b,.715f*b,.072f*b,0f,0f,
            0f,0f,0f,1f,0f))
        c.save();c.clipRect(0f,0f,result.width*.5f,result.height.toFloat())
        if(blue==null)p.colorFilter=tint(.27f,.64f,1f)
        c.drawBitmap(blue?:base,null,dest,p);c.restore()
        p.colorFilter=null;c.save();c.clipRect(result.width*.5f,0f,result.width.toFloat(),result.height.toFloat())
        if(red==null)p.colorFilter=tint(1f,.29f,.37f)
        c.drawBitmap(red?:base,null,dest,p);c.restore()
        cache.put(key,result);return result
    }
}
