package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.widget.TextView

/** Invisible 48dp touch surface for the actual thick corner resize affordance. */
internal class CornerResizeHandle(private val host:MainActivity):TextView(host){
    private val cornerPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val corner=Path()
    init{
        isFocusable=true;isClickable=true
        minWidth=host.dp(48f);minHeight=host.dp(48f)
        setBackgroundColor(0x00000000)
        contentDescription="Resize"
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val stroke=maxOf(2,host.dp(if(isPressed)5f else 4f)).toFloat()
        val margin=host.dp(5f).toFloat();val right=width-margin;val bottom=height-margin
        val arm=minOf(host.dp(19f).toFloat(),minOf(width,height)*.47f)
        val radius=minOf(host.dp(9f).toFloat(),arm/2f)
        corner.reset();corner.moveTo(right-arm,bottom);corner.lineTo(right-radius,bottom)
        corner.quadTo(right,bottom,right,bottom-radius);corner.lineTo(right,bottom-arm)
        cornerPaint.style=Paint.Style.STROKE;cornerPaint.strokeCap=Paint.Cap.ROUND
        cornerPaint.strokeJoin=Paint.Join.ROUND;cornerPaint.strokeWidth=stroke;cornerPaint.color=MainActivity.GOLD
        canvas.drawPath(corner,cornerPaint)
    }
    override fun drawableStateChanged(){super.drawableStateChanged();invalidate()}
}
