package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.cos

/** One stable, padded physical token pivot shared by local and Town role draws. */
class DrawFlipSurface(private val h:MainActivity,slot:Int,role:GrimoireData.Role,
    private val startX:Float,private val startY:Float,private val startSize:Float):View(h){
    private val rear=h.ConcealedToken(h,slot,true).apply{ownShadow=false}
    private val face=GrimoireBoard.TokenView(h,h.data,role,if(role.evil())"evil" else "good",false,false,0).apply{setExternalShadow(true)}
    private val shadow=Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val contact=RadialGradient(0f,0f,1f,intArrayOf(0x7a000000,0x36000000,0),floatArrayOf(0f,.78f,1f),Shader.TileMode.CLAMP)
    private var rearImage:Bitmap?=null;private var frontImage:Bitmap?=null
    @JvmField var progress=0f
    private var cx=0f;private var cy=0f;private var size=0f;private var raster=0
    init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES;contentDescription="Concealed token $slot"}
    fun disposeRasters(){rearImage?.recycle();rearImage=null;frontImage?.recycle();frontImage=null;raster=0}
    fun prepare(w:Int,ht:Int,details:Int)=prepareRegion(RectF(0f,0f,w.toFloat(),maxOf(1,ht-details).toFloat()))
    fun prepareRegion(region:RectF){
        disposeRasters();size=maxOf(1f,minOf(minOf(region.width(),region.height())-h.dp(16f),h.dp(290f).toFloat()))
        cx=region.centerX();cy=region.centerY();raster=maxOf(1,Math.round(size))
        for(renderer in arrayOf(rear,face)){renderer.measure(MeasureSpec.makeMeasureSpec(raster,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(raster,MeasureSpec.EXACTLY));renderer.layout(0,0,raster,raster)}
        rearImage=Bitmap.createBitmap(raster,raster,Bitmap.Config.ARGB_8888).also{rear.draw(Canvas(it))}
        frontImage=Bitmap.createBitmap(raster,raster,Bitmap.Config.ARGB_8888).also{face.draw(Canvas(it))}
    }
    override fun onDraw(canvas:Canvas){
        if(raster<=0)return
        val pickup=minOf(1f,progress/.40f);val ease=1-(1-pickup)*(1-pickup)*(1-pickup)
        val x=startX+(cx-startX)*ease;val y=startY+(cy-startY)*ease;val d=startSize+(size-startSize)*ease
        val flipPhase=maxOf(0f,minOf(1f,(progress-.40f)/.60f));val eased=flipPhase*flipPhase*(3-2*flipPhase)
        val narrow=maxOf(.012f,abs(cos(Math.PI*eased)).toFloat());val front=eased>=.5f;val radius=d*.43f
        shadow.shader=contact;canvas.save();canvas.translate(x,y+d*.035f);canvas.scale(maxOf(1f,radius*narrow*1.13f),radius*1.13f);canvas.drawCircle(0f,0f,1f,shadow);canvas.restore();shadow.shader=null
        val image=(if(front)frontImage else rearImage)?:return
        canvas.save();canvas.translate(x,y);canvas.scale(narrow*d/raster,d/raster);canvas.translate(-raster/2f,-raster/2f);canvas.drawBitmap(image,0f,0f,bitmapPaint);canvas.restore()
    }
    override fun onDetachedFromWindow(){disposeRasters();super.onDetachedFromWindow()}
}

/** Local draw's one-time reveal; the same physical flip renderer is also used by Town. */
object LocalDrawReveal {
    @JvmStatic fun begin(h:MainActivity,startX:Float,startY:Float,startSize:Float,slot:Int){
        val data=h.data
        if(!data.drawActive||!data.drawChosen||data.drawIndex>=data.hiddenDrawCount())return
        val actual=data.drawOrder[data.drawIndex];val shown=data.disguises.getOrDefault(actual,actual)
        val role=data.role(shown)?:run{h.showDrawHandover();return}
        val frame=h.root;val stage=FrameLayout(h);h.drawStage=stage;stage.background=h.velvet();stage.isClickable=true
        frame.addView(stage,FrameLayout.LayoutParams(-1,-1))
        for(i in 0 until frame.childCount-1)frame.getChildAt(i).importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val flip=DrawFlipSurface(h,slot,role,startX,startY,startSize);stage.addView(flip,FrameLayout.LayoutParams(-1,-1))
        val details=h.vertical();details.gravity=Gravity.CENTER_HORIZONTAL;details.setPadding(h.dp(18f),h.dp(8f),h.dp(18f),h.dp(12f))
        val title=h.title(role.name,24f);title.setTextColor(0xfff5e8ce.toInt());h.add(details,title,-2,-2,8)
        val ability=h.text(role.ability,15f,0xfff5e8ce.toInt(),false);ability.gravity=Gravity.CENTER;h.add(details,ability,-1,-2,10)
        val name=h.edit("Player name",data.seats[data.drawIndex]);details.addView(name,LinearLayout.LayoutParams(-1,h.setupTouch(48)).apply{bottomMargin=h.dp(8f)})
        val confirm=h.pill("Confirm & hide",true){if(h.data.drawRevealed&&h.drawStage===stage){data.seats[data.drawIndex]=name.text.toString().trim{it<=' '};data.drawIndex++;data.drawChosen=false;data.drawRevealed=false;data.save();h.showDrawHandover()}}
        val below=h.scroll(details);below.isFillViewport=false;below.visibility=View.INVISIBLE;below.alpha=0f;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val sideReveal=frame.width>frame.height*1.25f;val wideReveal=sideReveal&&AdaptiveWindow.forScene(h,"draw").widthDp>=720
        if(wideReveal){below.isFillViewport=true;details.gravity=Gravity.CENTER}
        val reserve=h.setupTouch(52)+h.dp(16f)
        val panelW=if(sideReveal){if(wideReveal)minOf(h.dp(520f),Math.round(frame.width*.48f)) else Math.round(frame.width*.54f)}else minOf(frame.width,h.dp(620f))
        val panelH=if(sideReveal)maxOf(1,frame.height-reserve-h.dp(8f))else minOf(maxOf(h.dp(140f),(frame.height*.39f).toInt()),maxOf(1,frame.height-reserve-h.dp(100f)))
        val detailP=FrameLayout.LayoutParams(panelW,panelH,if(sideReveal)Gravity.RIGHT or Gravity.TOP else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        if(sideReveal)detailP.topMargin=h.dp(4f)else detailP.bottomMargin=reserve
        stage.addView(below,detailP)
        val confirmP=FrameLayout.LayoutParams(maxOf(1,panelW-h.dp(36f)),h.setupTouch(52),Gravity.BOTTOM or (if(sideReveal)Gravity.RIGHT else Gravity.CENTER_HORIZONTAL))
        confirmP.bottomMargin=if(sideReveal)h.dp(12f)else reserve;confirmP.rightMargin=if(sideReveal)h.dp(18f)else 0;confirm.visibility=View.INVISIBLE;stage.addView(confirm,confirmP)
        if(!sideReveal){detailP.bottomMargin=reserve+h.setupTouch(52)+h.dp(4f);detailP.height=minOf(detailP.height,maxOf(1,frame.height-detailP.bottomMargin-h.dp(100f)));below.layoutParams=detailP}
        fun region()=if(sideReveal)RectF(0f,0f,(stage.width-panelW).toFloat(),(stage.height-reserve).toFloat())else RectF(0f,0f,stage.width.toFloat(),(stage.height-detailP.height-detailP.bottomMargin).toFloat())
        val privacy=h.mountDrawBw(stage){if(h.drawStage===stage&&data.drawRevealed){flip.prepareRegion(region());flip.invalidate()}}
        if(sideReveal){val bwP=privacy.layoutParams as FrameLayout.LayoutParams;bwP.gravity=Gravity.BOTTOM or Gravity.LEFT;bwP.leftMargin=h.dp(12f);bwP.rightMargin=0;privacy.layoutParams=bwP}
        privacy.isEnabled=false
        stage.post{
            if(h.root!==frame||h.drawStage!==stage)return@post
            flip.prepareRegion(region())
            val finish=Runnable{
                if(h.root===frame&&h.drawStage===stage&&data.drawChosen){
                    data.drawRevealed=true;privacy.isEnabled=true;confirm.visibility=View.VISIBLE;flip.contentDescription="Revealed token ${role.name}";below.visibility=View.VISIBLE;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    if(data.reduceMotion)below.alpha=1f else below.animate().alpha(1f).setDuration(170).start();h.haptic()
                }
            }
            if(data.reduceMotion){flip.progress=1f;flip.invalidate();finish.run();return@post}
            val motion=ValueAnimator.ofFloat(0f,1f);motion.duration=570;motion.interpolator=LinearInterpolator()
            motion.addUpdateListener{anim->if(h.root!==frame||h.drawStage!==stage)anim.cancel()else{flip.progress=anim.animatedValue as Float;flip.invalidate()}}
            motion.addListener(object:AnimatorListenerAdapter(){var cancelled=false;override fun onAnimationCancel(a:Animator){cancelled=true};override fun onAnimationEnd(a:Animator){if(!cancelled)finish.run()}});motion.start()
        }
        h.haptic()
    }
}
