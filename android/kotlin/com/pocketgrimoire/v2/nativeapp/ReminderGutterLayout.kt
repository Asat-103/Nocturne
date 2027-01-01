package com.pocketgrimoire.v2.nativeapp

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/** The physical gutter is a reserved edge of the covered playing surface, not
 * a second window. Its coordinates share the board's drag hit testing. */
internal class ReminderGutterLayout(
    val side:String,val open:Boolean,val play:RectF,val strip:RectF,
    val grip:RectF,val inner:RectF
) {
    val enabled get()=!strip.isEmpty
    val horizontal get()=side=="top"||side=="bottom"
    fun contains(x:Float,y:Float)=enabled&&open&&strip.contains(x,y)
    fun length()=if(horizontal)inner.width() else inner.height()
    fun cross()=if(horizontal)inner.height() else inner.width()
    fun capacity(size:Int,gap:Int):Int=max(1,((length()+gap)/(size+gap)).toInt())
    fun itemCenter(index:Int,size:Int,gap:Int):FloatArray {
        val offset=size/2f+index*(size+gap)
        return if(horizontal)floatArrayOf(inner.left+offset,inner.centerY())
        else floatArrayOf(inner.centerX(),inner.top+offset)
    }
    companion object {
        fun resolve(w:Int,h:Int,density:Float,mode:String,preferred:String,open:Boolean):ReminderGutterLayout{
            val board=RectF(0f,0f,w.toFloat(),h.toFloat())
            if(mode=="off"||w<24*density||h<24*density)return ReminderGutterLayout(preferred,false,board,RectF(),RectF(),RectF())
            val side=if(preferred in listOf("bottom","top","left","right"))preferred else if(w>h*1.16f)"right" else "bottom"
            val horizontal=side=="top"||side=="bottom"
            val cross=if(horizontal)h else w
            val parallel=if(horizontal)w else h
            val margin=max(4f,8*density)
            // Stay shallow on a small horizontally folded half-window.
            val desired=if(open)90*density else 42*density
            val extent=min(desired,cross*(if(open).29f else .17f)).coerceAtLeast(min(30*density,cross*.18f))
            val strip=RectF(margin,margin,w-margin,h-margin)
            when(side){
                "bottom"->{strip.top=max(strip.top,strip.bottom-extent);board.bottom=strip.top}
                "top"->{strip.bottom=min(strip.bottom,strip.top+extent);board.top=strip.bottom}
                "left"->{strip.right=min(strip.right,strip.left+extent);board.left=strip.right}
                else->{strip.left=max(strip.left,strip.right-extent);board.right=strip.left}
            }
            val grip=RectF(strip)
            val gripLength=min(48*density,parallel*.20f)
            if(horizontal)grip.right=min(grip.right,grip.left+gripLength) else grip.bottom=min(grip.bottom,grip.top+gripLength)
            val inner=RectF(strip)
            if(horizontal)inner.left=grip.right+3*density else inner.top=grip.bottom+3*density
            // Keep room for next-page affordance, if needed.
            if(horizontal)inner.right=max(inner.left,inner.right-gripLength) else inner.bottom=max(inner.top,inner.bottom-gripLength)
            inner.inset(min(3*density,inner.width()*.1f),min(3*density,inner.height()*.1f))
            return ReminderGutterLayout(side,open,board,strip,grip,inner)
        }
    }
}
