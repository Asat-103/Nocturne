package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Offline artwork shared by all character-type headers and tile decorations.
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

/** Draw a subtle type mark under the tile's content rather than adding a
 * clickable overlay, layout child or a second background. Selection borders,
 * recycling, role art and touch targets are therefore unaffected. */
internal class CharacterTypeTile(context:Context,vertical:Boolean,private val enabled:Boolean):LinearLayout(context) {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect=RectF()
    private var team:String?=null
    init{orientation=if(vertical)VERTICAL else HORIZONTAL;setWillNotDraw(!enabled)}
    fun bindType(value:String?){
        val next=CharacterTypeArtwork.teamForLabel(value)
        if(team!=next){team=next;invalidate()}
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        if(!enabled||width<=0||height<=0)return
        val art=CharacterTypeArtwork.bitmap(context,team)?:return
        val density=resources.displayMetrics.density
        val cap=min(min(width*.52f,height*.76f),72f*density)
        if(cap<16f*density)return
        val scale=cap/maxOf(art.width,art.height)
        val w=art.width*scale;val h=art.height*scale
        val inset=6f*density
        val left=if(layoutDirection==LAYOUT_DIRECTION_RTL)inset else width-w-inset
        val top=(height-h-inset).coerceAtLeast(inset)
        rect.set(left,top,left+w,top+h)
        // At 5-7% opacity the cue is subordinate to both icon and ability.
        ink.alpha=if(Color.red(MainActivity.BG)>160)13 else 18
        canvas.drawBitmap(art,null,rect,ink)
    }
}
