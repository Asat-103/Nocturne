package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import android.widget.ImageView
import java.util.WeakHashMap

/** Photoshop-style HSL lightness desaturation: (min + max)/2, independent
 * of hue, unlike the standard luminance matrix which makes red and blue
 * pigments look near-black. Preserve original alpha and untouched colors. */
object ArtworkDesaturation {
    private val cache=object:LruCache<Bitmap,Bitmap>(8*1024*1024) {
        override fun sizeOf(key:Bitmap,value:Bitmap)=value.byteCount
    }
    // Non-raster placeholders cannot use an exact per-pixel conversion.
    private val fallback=ColorMatrixColorFilter(floatArrayOf(
        1f/3,1f/3,1f/3,0f,0f,
        1f/3,1f/3,1f/3,0f,0f,
        1f/3,1f/3,1f/3,0f,0f,
        0f,0f,0f,1f,0f))
    private data class Binding(var requested:Boolean,var forced:Boolean,var original:Bitmap?=null,var gray:Bitmap?=null)
    private val bindings=WeakHashMap<ImageView,Binding>()
    @JvmStatic fun pixel(color:Int):Int {
        val r=(color ushr 16) and 255;val g=(color ushr 8) and 255;val b=color and 255
        val light=(minOf(r,g,b)+maxOf(r,g,b)+1)/2
        return (color and 0xff000000.toInt()) or (light shl 16) or (light shl 8) or light
    }
    @JvmStatic @Synchronized fun bitmap(source:Bitmap):Bitmap {
        if(source.isRecycled)return source
        cache.get(source)?.let{return it}
        val w=source.width;val h=source.height
        val read=if(source.config==Bitmap.Config.HARDWARE)source.copy(Bitmap.Config.ARGB_8888,false)?:return source else source
        val pixels=IntArray(w*h);read.getPixels(pixels,0,w,0,0,w,h)
        if(read!==source)read.recycle()
        for(i in pixels.indices)pixels[i]=pixel(pixels[i])
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888).also{it.density=source.density;cache.put(source,it)}
    }
    @JvmStatic fun managed(view:ImageView)=bindings.containsKey(view)
    @JvmStatic @JvmOverloads fun apply(view:ImageView,enabled:Boolean,forced:Boolean=false) {
        val old=bindings[view]
        val state=old?:Binding(enabled,forced).also{bindings[view]=it}
        state.requested=enabled;state.forced=forced
        val current=(view.drawable as? BitmapDrawable)?.bitmap
        if(current==null){state.original=null;state.gray=null;view.colorFilter=if(enabled||forced)fallback else null;return}
        if(current!==state.gray){state.original=current;state.gray=null}
        view.clearColorFilter()
        val original=state.original?:current
        val target=if(enabled||forced)(state.gray?:bitmap(original).also{state.gray=it}) else original
        if(current!==target){view.setImageBitmap(target);(view.drawable as? BitmapDrawable)?.apply{isFilterBitmap=true;setAntiAlias(true)}}
    }
    @JvmStatic fun refresh(view:ImageView,enabled:Boolean) { apply(view,enabled,bindings[view]?.forced==true) }
    /** A pending role-art load replaces the raster but not its privacy policy. */
    @JvmStatic fun refreshedArt(view:ImageView) {
        bindings[view]?.let{apply(view,it.requested,it.forced)}
    }
}
