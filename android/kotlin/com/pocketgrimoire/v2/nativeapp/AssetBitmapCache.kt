package com.pocketgrimoire.v2.nativeapp

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.IOException
import kotlin.math.max

/** Shared immutable originals and exact downsample pipeline, bounded by byte size.
 * No cache eviction recycles an image a live view could still be using. */
internal class AssetBitmapCache(private val assets: AssetManager) {
    private val originals = cache(ORIGINAL_LIMIT)
    private val display = cache(DISPLAY_LIMIT)
    private val unavailable = LruCache<String,Boolean>(512)

    private fun decode(path:String):Bitmap? {
        if(unavailable[path]!=null) return null
        val bitmap = try { assets.open(path).use { BitmapFactory.decodeStream(it) } } catch (_:IOException){null}
        if(bitmap==null) unavailable.put(path,true)
        return bitmap
    }
    @Synchronized fun original(path:String):Bitmap? = originals[path] ?: decode(path)?.also { originals.put(path,it) }
    @Synchronized fun display(path:String,target:Int):Bitmap? {
        if(target<=0)return original(path)
        val key="$path|$target";display[key]?.let{return it}
        val cached=originals[path]
        val source=cached ?: decode(path) ?: return null
        var current=source
        var maxSize=max(current.width,current.height)
        while(maxSize>target*2L){
            val w=max(1,current.width/2);val h=max(1,current.height/2)
            val next=Bitmap.createScaledBitmap(current,w,h,true)
            if(next!==current&&current!==source)current.recycle()
            current=next;maxSize=max(w,h)
        }
        if(maxSize>target){
            val f=target.toFloat()/maxSize
            val next=Bitmap.createScaledBitmap(current,max(1,Math.round(current.width*f)),max(1,Math.round(current.height*f)),true)
            if(next!==current&&current!==source)current.recycle()
            current=next
        }
        if(cached==null&&current!==source)source.recycle()
        display.put(key,current)
        return current
    }
    @Synchronized fun originalBytes()=originals.size()
    @Synchronized fun displayBytes()=display.size()
    companion object {
        const val ORIGINAL_LIMIT=24*1024*1024
        const val DISPLAY_LIMIT=6*1024*1024
        private fun cache(limit:Int)=object:LruCache<String,Bitmap>(limit) {
            override fun sizeOf(key:String,b:Bitmap)=b.byteCount
        }
    }
}
