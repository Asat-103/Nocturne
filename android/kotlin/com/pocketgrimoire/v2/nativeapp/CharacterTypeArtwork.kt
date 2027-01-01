package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

/** Offline artwork shared by all character-type type headers.
 * The seven tightly cropped, alpha-preserving marks are decoded at most once
 * per process. They are decorative: the role/type text remains accessible. */
object CharacterTypeArtwork {
    private val labels=mapOf(
        "townsfolk" to "townsfolk", "outsider" to "outsider", "outsiders" to "outsider",
        "minion" to "minion", "minions" to "minion", "demon" to "demon", "demons" to "demon",
        "traveller" to "traveller", "travellers" to "traveller",
        "traveler" to "traveller", "travelers" to "traveller",
        "fabled" to "fabled", "loric" to "loric"
    )
    private val loaded=HashMap<String,Bitmap?>()
    @JvmStatic fun teamForLabel(label:String?):String?=label?.trim()?.lowercase(Locale.ROOT)?.let(labels::get)
    @JvmStatic @Synchronized fun bitmap(context:Context,team:String?):Bitmap? {
        val type=teamForLabel(team)?:return null
        if(loaded.containsKey(type))return loaded[type]
        val result=try{context.assets.open("character-types/$type.webp").use{BitmapFactory.decodeStream(it)}}catch(_:Exception){null}
        loaded[type]=result
        return result
    }
    /** Keep original colours (including both Traveller alignments), without
     * squashing artwork that is narrower or taller than the square bound. */
    @JvmStatic fun drawable(context:Context,team:String?,sizePx:Int):BitmapDrawable? {
        val art=bitmap(context,team)?:return null
        val size=sizePx.coerceAtLeast(1)
        val scale=size.toFloat()/maxOf(art.width,art.height)
        return BitmapDrawable(context.resources,art).apply{
            setFilterBitmap(true);setAntiAlias(true)
            setBounds(0,0,maxOf(1,(art.width*scale).roundToInt()),maxOf(1,(art.height*scale).roundToInt()))
        }
    }
    @JvmStatic fun applyHeader(label:TextView,team:String?,sizePx:Int,gapPx:Int):Boolean {
        val art=drawable(label.context,team,sizePx)?:return false
        label.setCompoundDrawables(art,null,null,null);label.compoundDrawablePadding=gapPx
        return true
    }
}
