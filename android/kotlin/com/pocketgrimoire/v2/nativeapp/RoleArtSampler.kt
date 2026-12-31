package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.roundToInt

/** Alpha-aware artwork prefilter. Never modifies or recycles the original. */
object RoleArtSampler {
    @JvmStatic fun fit(original: Bitmap?, targetWidth: Int, targetHeight: Int, trimTransparent: Boolean): Bitmap? {
        if (original == null || targetWidth < 1 || targetHeight < 1) return original
        val ow = original.width
        val oh = original.height
        if (ow < 1 || oh < 1) return original
        val crop = Rect(0, 0, ow, oh)
        if (trimTransparent && original.hasAlpha()) try {
            var l = ow; var t = oh; var r = -1; var b = -1
            val row = IntArray(ow)
            for (y in 0 until oh) {
                original.getPixels(row, 0, ow, 0, y, ow, 1)
                for (x in 0 until ow) if ((row[x] ushr 24) > 8) {
                    l = minOf(l,x); r = maxOf(r,x); t = minOf(t,y); b = maxOf(b,y)
                }
            }
            if (r >= l && b >= t) crop.set(maxOf(0,l-2), maxOf(0,t-2), minOf(ow,r+3), minOf(oh,b+3))
        } catch (_: RuntimeException) {}
        val inset = if (trimTransparent) maxOf(1,(minOf(targetWidth,targetHeight)*.04f).roundToInt()) else 0
        val factor = minOf((targetWidth-inset*2f)/maxOf(1,crop.width()),(targetHeight-inset*2f)/maxOf(1,crop.height()))
        val destW = maxOf(1,(crop.width()*factor).roundToInt())
        val destH = maxOf(1,(crop.height()*factor).roundToInt())
        var current = Bitmap.createBitmap(original,crop.left,crop.top,crop.width(),crop.height())
        // Repeated 2:1 downsampling preserves detailed alpha edges.
        while (current.width > destW*2 || current.height > destH*2) {
            val next = Bitmap.createScaledBitmap(current,maxOf(destW,(current.width+1)/2),maxOf(destH,(current.height+1)/2),true)
            if (next !== current && current !== original) current.recycle()
            current = next
        }
        val reduced = Bitmap.createScaledBitmap(current,destW,destH,true)
        if (reduced !== current && current !== original) current.recycle()
        val output = Bitmap.createBitmap(targetWidth,targetHeight,Bitmap.Config.ARGB_8888)
        output.eraseColor(Color.TRANSPARENT)
        val x = (targetWidth-destW)/2; val y = (targetHeight-destH)/2
        Canvas(output).drawBitmap(reduced,null,Rect(x,y,x+destW,y+destH),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        if (reduced !== original) reduced.recycle()
        return output
    }
}
