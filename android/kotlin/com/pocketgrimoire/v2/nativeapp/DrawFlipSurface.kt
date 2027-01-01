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
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.cos

/** One stable, padded physical token pivot shared by local and Town role draws. */
internal class DrawFlipSurface(private val h:MainActivity,slot:Int,role:GrimoireData.Role,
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
    /** Update the final pivot without regenerating the artwork on every IME frame. */
    fun retargetRegion(region:RectF){
        size=maxOf(1f,minOf(minOf(region.width(),region.height())-h.dp(16f),h.dp(290f).toFloat()))
        cx=region.centerX();cy=region.centerY();invalidate()
    }
    fun tokenBounds():RectF=RectF(cx-size/2,cy-size/2,cx+size/2,cy+size/2)
    fun prepareRegion(region:RectF){
        disposeRasters();retargetRegion(region);raster=maxOf(1,Math.round(size))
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
internal object LocalDrawReveal {
    @JvmStatic fun begin(h:MainActivity,startX:Float,startY:Float,startSize:Float,slot:Int){
        val data=h.data
        if(!data.drawActive||!data.drawChosen||data.drawIndex>=data.hiddenDrawCount())return
        val actual=data.drawOrder[data.drawIndex];val shown=data.disguises.getOrDefault(actual,actual)
        val role=data.role(shown)?:run{h.showDrawHandover();return}
        val frame=h.root?:return
        // Keep portrait/landscape intent stable while the IME resizes the scene.
        val sideReveal=frame.width>frame.height*1.25f
        val wideReveal=sideReveal&&AdaptiveWindow.forScene(h,"draw").widthDp>=720
        var measureStage:((Int,Int)->Unit)?=null
        val region=RectF()
        val stage=object:FrameLayout(h){
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                measureStage?.invoke(MeasureSpec.getSize(widthMeasureSpec),MeasureSpec.getSize(heightMeasureSpec))
                super.onMeasure(widthMeasureSpec,heightMeasureSpec)
            }
        };stage.tag="local-draw-reveal";h.drawStage=stage;stage.background=h.velvet();stage.isClickable=true
        frame.addView(stage,FrameLayout.LayoutParams(-1,-1))
        for(i in 0 until frame.childCount-1)frame.getChildAt(i).importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val flip=DrawFlipSurface(h,slot,role,startX,startY,startSize);flip.tag="local-draw-token";stage.addView(flip,FrameLayout.LayoutParams(-1,-1))
        val details=h.vertical();details.gravity=Gravity.CENTER_HORIZONTAL;details.setPadding(h.dp(18f),h.dp(8f),h.dp(18f),h.dp(8f))
        val title=h.titleRaw(role.name,24f);title.setTextColor(0xfff5e8ce.toInt());title.text=TravellerInk.text(role.name,role.team,false);h.add(details,title,-2,-2,6)
        val ability=h.text(role.ability,15f,0xfff5e8ce.toInt(),false);ability.tag="local-draw-ability";ability.gravity=Gravity.CENTER;h.add(details,ability,-1,-2,10)
        val actions=h.vertical();actions.setPadding(h.dp(18f),h.dp(4f),h.dp(18f),h.dp(12f))
        val name=h.edit("Player name",data.seats[data.drawIndex]);name.tag="local-draw-name";actions.addView(name,LinearLayout.LayoutParams(-1,h.setupTouch(48)).apply{bottomMargin=h.dp(8f)})
        name.setSingleLine(true);name.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        val confirm=h.pill("Confirm & Hide",true){if(h.data.drawRevealed&&h.drawStage===stage){
            (h.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(name.windowToken,0)
            data.seats[data.drawIndex]=name.text.toString().trim{it<=' '};data.drawIndex++;data.drawChosen=false;data.drawRevealed=false;data.save();h.showDrawHandover()
        }};confirm.tag="local-draw-confirm";confirm.visibility=View.INVISIBLE
        val controls=h.row();controls.gravity=Gravity.CENTER_VERTICAL;controls.addView(confirm,LinearLayout.LayoutParams(0,h.setupTouch(52),1f))
        val below=h.scroll(details);below.tag="local-draw-details";below.isFillViewport=false;below.visibility=View.INVISIBLE;below.alpha=0f;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val detailP=FrameLayout.LayoutParams(-1,-2,Gravity.TOP or Gravity.LEFT)
        stage.addView(below,detailP)
        val actionScroll=h.scroll(actions);actionScroll.tag="local-draw-actions";actionScroll.visibility=View.INVISIBLE;actionScroll.alpha=0f
        actionScroll.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val actionP=FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM or Gravity.RIGHT)
        stage.addView(actionScroll,actionP)
        val privacy=h.mountDrawBw(stage){if(h.drawStage===stage&&data.drawRevealed){flip.prepareRegion(region);flip.invalidate()}}
        // On portrait the same lower-right control belongs to the confirm row,
        // so the name and confirm remain adjacent even with a short viewport.
        if(!sideReveal){stage.removeView(privacy);controls.addView(privacy,LinearLayout.LayoutParams(h.setupTouch(48),h.setupTouch(48)).apply{leftMargin=h.dp(8f)})}
        else {val bwP=privacy.layoutParams as FrameLayout.LayoutParams;bwP.gravity=Gravity.BOTTOM or Gravity.LEFT;bwP.leftMargin=h.dp(12f);bwP.rightMargin=0;bwP.bottomMargin=h.dp(32f);privacy.layoutParams=bwP}
        actions.addView(controls,LinearLayout.LayoutParams(-1,-2));privacy.isEnabled=false
        name.setOnEditorActionListener{_,action,_ -> if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE){(h.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(name.windowToken,0);name.clearFocus();true}else false}
        var lastViewportHeight=-1
        measureStage={width,height->
            val actionW=maxOf(1,if(sideReveal){if(wideReveal)minOf(h.dp(520f),Math.round(width*.46f)) else Math.round(width*.46f)}else minOf(width,h.dp(620f)))
            actions.measure(View.MeasureSpec.makeMeasureSpec(actionW,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            val bottomInset=h.dp(if(height>=h.dp(500f))24f else 8f)
            if(sideReveal)(privacy.layoutParams as? FrameLayout.LayoutParams)?.bottomMargin=bottomInset+h.dp(8f)
            val actionH=minOf(actions.measuredHeight,maxOf(1,if(sideReveal)height-bottomInset else (height-bottomInset)*45/100)).coerceAtLeast(1)
            actionP.width=actionW;actionP.height=actionH;actionP.bottomMargin=bottomInset;actionP.rightMargin=if(sideReveal)0 else maxOf(0,(width-actionW)/2)
            val artworkW=maxOf(1,if(sideReveal)width-actionW else width)
            val detailW=maxOf(1,minOf(artworkW,h.dp(620f)))
            val artworkH=maxOf(1,if(sideReveal)height-h.setupTouch(48)-h.dp(16f)-bottomInset else height-actionH-bottomInset-h.dp(12f))
            details.measure(View.MeasureSpec.makeMeasureSpec(detailW,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            val roleH=minOf(details.measuredHeight,maxOf(1,artworkH*47/100))
            val roleGap=h.dp(4f)
            val tokenH=maxOf(1,artworkH-roleH-roleGap)
            region.set(0f,0f,artworkW.toFloat(),tokenH.toFloat())
            flip.retargetRegion(region)
            val tokenBottom=flip.tokenBounds().bottom.toInt()
            detailP.width=detailW;detailP.height=roleH
            detailP.leftMargin=maxOf(0,(artworkW-detailW)/2);detailP.topMargin=minOf(maxOf(0,artworkH-roleH),tokenBottom+roleGap)
            if(height!=lastViewportHeight){lastViewportHeight=height
                if(name.hasFocus())actionScroll.post{if(name.hasFocus())actionScroll.scrollTo(0,maxOf(0,actions.height-actionScroll.height))}
            }
        }
        stage.post{
            if(h.root!==frame||h.drawStage!==stage)return@post
            flip.prepareRegion(region)
            val finish=Runnable{
                if(h.root===frame&&h.drawStage===stage&&data.drawChosen){
                    data.drawRevealed=true;privacy.isEnabled=true;confirm.visibility=View.VISIBLE;flip.contentDescription="Revealed token ${role.name}";below.visibility=View.VISIBLE;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;actionScroll.visibility=View.VISIBLE;actionScroll.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    if(data.reduceMotion){below.alpha=1f;actionScroll.alpha=1f}else{below.animate().alpha(1f).setDuration(170).start();actionScroll.animate().alpha(1f).setDuration(170).start()};h.haptic()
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
