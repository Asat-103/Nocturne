package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import java.util.Locale
import kotlin.math.min

/** Historical print impressions and letterpress-inspired symbols, shaded by the
 * card ink rather than the artwork. Source rights: historical-ink/SOURCES.txt. */
object InfoEngraving {
    private const val INK=0xffeed9ae.toInt()
    data class Choice(val id:String,val label:String)
    private val catalogue=listOf(
        Choice("auto","Automatic"),Choice("none","No artwork"),
        Choice("eye","Eye"),Choice("eyes","Eyes"),Choice("hands","Open hands"),
        Choice("demon","Horned demon"),Choice("compass","Compass"),
        Choice("question","Question"),Choice("exclamation","Exclamation"),
        Choice("danger","Danger"),Choice("horns","Horns"),
        Choice("thumb-up","Thumbs up"),Choice("thumb-down","Thumbs down"),
        Choice("point","Pointing hand"),Choice("fist","Fist"),Choice("stop","Stop"),Choice("pray","Praying hands"),
        Choice("sun","Sun"),Choice("moon","Moon"),Choice("hourglass","Hourglass"),
        Choice("plus","Plus"),Choice("minus","Minus"),
        Choice("star","Asterisk"),Choice("cross","Cross"),Choice("skull","Skull")
    )
    @JvmStatic fun choices():List<Choice> = catalogue
    @JvmStatic fun symbols():List<Pair<String,String>> = catalogue.map{it.id to it.label}
    @JvmStatic fun assetPath(id:String):String? = if(id!="none"&&id!="auto"&&catalogue.any{it.id==id})"historical-ink/$id.webp" else null
    private fun automatic(phrase:String):String {
        val s=phrase.lowercase(Locale.ROOT)
        return when {
            s.contains("not in play")->"eyes"
            s.contains("selected you")||s.contains("vote")||s.contains("nominate")->"hands"
            s.contains("player is")||s=="you are"->"eye"
            s.contains("demon")||s.contains("minions")->"demon"
            else->"compass"
        }
    }
    @JvmStatic fun draw(c:Canvas,p:Paint,phrase:String,host:MainActivity) = drawSelected(c,p,automatic(phrase),host)
    @JvmStatic fun drawSelected(c:Canvas,p:Paint,id:String,host:MainActivity) {
        val extent=when(id){"eyes","demon","horns"->2.00f;"hands"->1.72f;else->1.56f}
        drawSymbol(c,p,host,id,RectF(-extent*.5f,-.74f,extent*.5f,.74f))
    }
    @JvmStatic fun drawSymbol(c:Canvas,p:Paint,host:MainActivity,id:String,rect:RectF) {
        val path=assetPath(id)?:return
        val plate=host.data.image(path)?:return
        if(rect.width()<=0f||rect.height()<=0f)return
        val scale=min(rect.width()/plate.width,rect.height()/plate.height)
        val w=plate.width*scale;val h=plate.height*scale
        val color=p.color;val alpha=p.alpha;val shader=p.shader;val filter=p.colorFilter;val style=p.style
        val wasFilter=p.isFilterBitmap
        try {
            p.style=Paint.Style.FILL;p.shader=null;p.color=INK
            p.colorFilter=PorterDuffColorFilter(INK,PorterDuff.Mode.SRC_IN)
            p.alpha=if(id=="hands")174 else 164
            p.isFilterBitmap=true
            c.drawBitmap(plate,null,RectF(rect.centerX()-w*.5f,rect.centerY()-h*.5f,rect.centerX()+w*.5f,rect.centerY()+h*.5f),p)
        }finally{
            p.isFilterBitmap=wasFilter;p.colorFilter=filter;p.shader=shader;p.style=style;p.color=color;p.alpha=alpha
        }
    }
}
