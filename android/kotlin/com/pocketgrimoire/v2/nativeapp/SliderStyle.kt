package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.*
import android.graphics.drawable.*
import android.os.Build
import android.view.Gravity
import android.widget.SeekBar
import kotlin.math.max

/** A single tactile native range affordance, shared across setup, preferences and grimoire.
 * Keeps native keyboard/accessibility semantics and original geometry. */
internal object SliderStyle {
    @JvmStatic fun track(h:MainActivity)=max(1,h.dp(9f))
    @JvmStatic fun drawTrack(h:MainActivity,c:Canvas,start:Float,end:Float,y:Float,color:Int,p:Paint){
        val left=minOf(start,end);val right=maxOf(start,end);val radius=track(h)/2f
        val r=RectF(left-radius,y-radius,right+radius,y+radius)
        p.shader=null;p.alpha=255;p.style=Paint.Style.FILL;p.color=color
        c.drawRoundRect(r,h.cornerPixels(radius),h.cornerPixels(radius),p)
        h.textureRound(c,r,h.cornerPixels(radius),color)
    }
    @JvmStatic fun notchColor(h:MainActivity,pigment:Int):Int {
        if(pigment==MainActivity.GOLD)return MainActivity.ON_ACCENT
        val y=.2126*Color.red(pigment)+.7152*Color.green(pigment)+.0722*Color.blue(pigment)
        return if(y>143)0xff211a24.toInt() else 0xfff7f2e7.toInt()
    }
    @JvmStatic fun drawThumb(h:MainActivity,c:Canvas,x:Float,y:Float,color:Int,press:Float,p:Paint){
        val hw=h.dp(6f)+h.dp(2f)*press;val hh=h.dp(14f)+h.dp(2f)*press;val rad=h.dp(h.corner(5f)).toFloat()
        val bounds=RectF(x-hw,y-hh,x+hw,y+hh)
        p.style=Paint.Style.FILL;p.shader=null;p.alpha=255;p.color=color
        c.drawRoundRect(bounds,rad,rad,p);h.textureRound(c,bounds,rad,color)
        if(AppearanceDesign.contrast(color,MainActivity.SURFACE)<1.6){
            p.color=MainActivity.MUTED;p.strokeWidth=max(1,h.dp(1f)).toFloat();p.style=Paint.Style.STROKE
            c.drawRoundRect(bounds,rad,rad,p);p.style=Paint.Style.FILL
        }
        p.color=notchColor(h,color);p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=max(1,h.dp(1.5f)).toFloat()
        c.drawLine(x,y-h.dp(5f),x,y+h.dp(5f),p)
    }
    @JvmStatic fun thumb(h:MainActivity,color:Int):Drawable=object:Drawable(){
        val paint=Paint(Paint.ANTI_ALIAS_FLAG);var press=0f;var anim:ValueAnimator?=null
        override fun getIntrinsicWidth()=h.dp(16f)
        override fun getIntrinsicHeight()=h.dp(32f)
        override fun isStateful()=true
        override fun onStateChange(state:IntArray):Boolean {
            val target=if(state.contains(android.R.attr.state_pressed))1f else 0f
            anim?.cancel()
            if(h.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()){press=target;invalidateSelf();return true}
            anim=ValueAnimator.ofFloat(press,target).apply{duration=120;addUpdateListener{press=it.animatedValue as Float;invalidateSelf()};start()}
            return true
        }
        override fun draw(canvas:Canvas){drawThumb(h,canvas,bounds.exactCenterX(),bounds.exactCenterY(),color,press,paint)}
        override fun setAlpha(alpha:Int){}
        override fun setColorFilter(colorFilter:ColorFilter?){}
        @Deprecated("Platform API") override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
    @JvmStatic fun install(h:MainActivity,s:SeekBar){
        val inactive=h.bg(MainActivity.LINE,0,4.5f).apply{setSize(0,track(h))}
        val active=h.bg(MainActivity.GOLD,0,4.5f).apply{setSize(0,track(h))}
        val bars=LayerDrawable(arrayOf(inactive,ClipDrawable(active,Gravity.START,ClipDrawable.HORIZONTAL))).apply{
            setId(0,android.R.id.background);setId(1,android.R.id.progress)
        }
        s.progressTintList=null;s.progressBackgroundTintList=null;s.thumbTintList=null
        s.progressDrawable=bars;s.thumb=thumb(h,MainActivity.GOLD);s.thumbOffset=h.dp(8f);s.splitTrack=false
        if(Build.VERSION.SDK_INT>=29)s.maxHeight=track(h)
        s.setPadding(h.dp(12f),0,h.dp(12f),0);s.minHeight=max(h.dp(48f),h.touchSize())
    }
    @JvmStatic fun create(h:MainActivity)=SeekBar(h).also{install(h,it)}
}
