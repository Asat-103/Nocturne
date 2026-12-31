package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import java.util.Locale
import kotlin.math.min

/** Sourced public-domain print impressions reduced to transparent ink.
 * They are not redrawn in code. The print tint remains independent of the role.
 * See historical-ink/SOURCES.txt for original scans and attribution. */
object InfoEngraving {
    private const val INK=0xffeed9ae.toInt()
    @JvmStatic fun draw(c:Canvas,p:Paint,phrase:String,host:MainActivity) {
        val s=phrase.lowercase(Locale.ROOT)
        val key=when {
            s.contains("not in play")->"eyes"
            s.contains("selected you")||s.contains("vote")||s.contains("nominate")->"hands"
            s.contains("player is")||s=="you are"->"eye"
            s.contains("demon")||s.contains("minions")->"demon"
            else->"compass"
        }
        val plate=host.data.image("historical-ink/$key.webp")?:return
        val extent=when(key){"eyes","demon"->2.00f;"hands"->1.72f;else->1.38f}
        val scale=min(extent/plate.width,1.48f/plate.height)
        val w=plate.width*scale;val h=plate.height*scale
        val color=p.color;val alpha=p.alpha;val shader=p.shader;val filter=p.colorFilter;val style=p.style
        p.style=Paint.Style.FILL;p.shader=null;p.color=INK
        p.colorFilter=PorterDuffColorFilter(INK,PorterDuff.Mode.SRC_IN)
        p.alpha=if(key=="hands")174 else 143
        val wasFilter=p.isFilterBitmap;p.isFilterBitmap=true
        c.drawBitmap(plate,null,RectF(-w*.5f,-h*.5f,w*.5f,h*.5f),p)
        p.isFilterBitmap=wasFilter;p.colorFilter=filter;p.shader=shader;p.style=style;p.color=color;p.alpha=alpha
    }
}
