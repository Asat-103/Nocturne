package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.nocturne.core.TableLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A compact, on-demand editor using the exact board placement solver. Only numbered
 * outlines are drawn; the preview never includes names or private characters. */
internal class ArrangementCustomization(private val h:MainActivity, private val onChange:Runnable) {
    private val data get()=h.data
    private val seatCount get()=data.players.size.coerceAtLeast(1)
    private var initiated=false
    private val preview=Preview().apply{tag="grim-arrangement-preview"}
    private lateinit var spacing:SeekBar
    private lateinit var spacingLabel:TextView
    private lateinit var dimensions:TextView
    private lateinit var rotation:SeekBar
    private lateinit var rotationLabel:TextView
    private var updatePosted=false
    private val updateBoard=Runnable{updatePosted=false;h.board?.requestLayout()}

    fun refresh(){preview.invalidate()}
    private fun begin(){
        if(!initiated){
            data.checkpoint()
            data.clearSeatPositions()
            initiated=true
        }
    }
    private fun changed(){
        preview.postInvalidateOnAnimation()
        val dim="Width ${data.arrangeStretchX}%   •   Height ${data.arrangeStretchY}%"
        val space="Seat spacing • ${data.arrangeSpacing}%"
        val rot="Seat rotation • ${data.arrangeFirst}/${(seatCount-1).coerceAtLeast(0)}"
        if(dimensions.text!=dim)dimensions.text=dim
        if(spacingLabel.text!=space)spacingLabel.text=space
        if(::rotation.isInitialized){
            if(rotation.progress!=data.arrangeFirst)rotation.progress=data.arrangeFirst
            if(rotationLabel.text!=rot)rotationLabel.text=rot
        }
        // Do not remeasure the full token tree for every pointer event.
        if(!updatePosted){updatePosted=true;preview.postDelayed(updateBoard,32)}
    }
    // Avoid the Activity.finish() implicit receiver in with(h) UI callbacks.
    private fun finishArrangementGesture(){
        if(!initiated)return
        initiated=false
        preview.removeCallbacks(updateBoard);updatePosted=false
        data.save();h.board?.let{it.requestLayout();it.invalidate();it.post{if(h.board===it)h.statusChanged()}};onChange.run()
    }
    private fun rotate(by:Int){
        begin();data.arrangeFirst=Math.floorMod(data.arrangeFirst+by,seatCount);changed();finishArrangementGesture();h.haptic()
    }
    fun view():LinearLayout=with(h){
        val root=vertical()
        val detail=vertical().apply{visibility=View.GONE;setPadding(dp(4f),dp(6f),dp(4f),dp(6f))}
        val expand=pill("Fine-tune arrangement",false,Runnable{})
        fun paintHeader(){
            val open=detail.visibility==View.VISIBLE
            IconGlyph.apply(expand,if(open)"chevron-up" else "chevron-down",MainActivity.TEXT,18,true)
            expand.contentDescription=if(open)"Collapse arrangement editor" else "Expand arrangement editor"
        }
        paintHeader();expand.setOnClickListener{
            detail.visibility=if(detail.visibility==View.VISIBLE)View.GONE else View.VISIBLE
            paintHeader()
            if(detail.visibility==View.VISIBLE)preview.invalidate()
        }
        add(root,expand,-1,44,0)
        val controls=row().apply{tag="grim-arrangement-rotate-controls"}
        weighted(controls,vectorButton("undo-2","Move first seat back",Runnable{rotate(-1)}),2)
        weighted(controls,pill("Reset",false,Runnable{
            begin();data.arrangeFirst=0;data.arrangeStretchX=100;data.arrangeStretchY=100;data.arrangeSpacing=100
            spacing.progress=6;changed();finishArrangementGesture();haptic()
        }),2)
        weighted(controls,vectorButton("rotate-cw","Move first seat forward",Runnable{rotate(1)}),2)
        add(detail,controls,-1,48,5)
        add(detail,text("Drag Seat 1 or the gold rotation grip across the preview to rotate. Drag the diagonal grip to stretch. Swipe elsewhere to scroll.",12f,MainActivity.MUTED,false),-1,-2,7)
        add(detail,preview,-1,305,5)
        dimensions=text("",11f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER}
        add(detail,dimensions,-1,-2,5)
        rotationLabel=text("",12f,MainActivity.TEXT,false)
        add(detail,rotationLabel,-1,-2,3)
        rotation=expressiveSlider().apply{
            max=(seatCount-1).coerceAtLeast(1);progress=data.arrangeFirst.coerceIn(0,max)
            keyProgressIncrement=1;isEnabled=seatCount>1;contentDescription="Rotate starting seat";tag="grim-seat-rotation"
        }
        rotation.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onProgressChanged(b:SeekBar,value:Int,fromUser:Boolean){
                if(!fromUser||value==data.arrangeFirst||seatCount<=1)return
                begin();data.arrangeFirst=value.coerceIn(0,seatCount-1);changed()
                if(!b.isPressed)finishArrangementGesture()
            }
            override fun onStopTrackingTouch(b:SeekBar){finishArrangementGesture()}
        })
        add(detail,rotation,-1,44,5)
        spacingLabel=text("",12f,MainActivity.TEXT,false)
        add(detail,spacingLabel,-1,-2,3)
        spacing=expressiveSlider().apply{
            max=6;progress=(data.arrangeSpacing-70)/5;keyProgressIncrement=1;contentDescription="Seat spacing, 70 to 100 percent"
        }
        spacing.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onProgressChanged(b:SeekBar,value:Int,fromUser:Boolean){
                if(!fromUser||data.arrangeSpacing==70+value*5)return
                begin();data.arrangeSpacing=70+value*5;changed()
                if(!b.isPressed)finishArrangementGesture()
            }
            override fun onStopTrackingTouch(b:SeekBar){finishArrangementGesture()}
        })
        add(detail,spacing,-1,44,0);add(root,detail,-1,-2,0)
        dimensions.text="Width ${data.arrangeStretchX}%   ·   Height ${data.arrangeStretchY}%"
        spacingLabel.text="Seat spacing · ${data.arrangeSpacing}%"
        rotationLabel.text="Seat rotation • ${data.arrangeFirst}/${(seatCount-1).coerceAtLeast(0)}"
        root.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){}
            override fun onViewDetachedFromWindow(v:View){finishArrangementGesture()}
        })
        root
    }
    private inner class Preview:View(h){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect=RectF()
        private val table=TableLayout()
        private val outline=RectF()
        private var lastFirst=-1
        private var targets=FloatArray(0)
        private var origins=FloatArray(0)
        private var movingSince=0L
        private fun mix(index:Int,now:Long):Float{
            val p=((now-movingSince)/120f).coerceIn(0f,1f)
            val ease=1f-(1f-p)*(1f-p)
            return if(index in origins.indices)origins[index]+(targets[index]-origins[index])*ease else targets[index]
        }
        private var handleX=0f
        private var handleY=0f
        private var rotationX=0f
        private var rotationY=0f
        private var firstSeatX=0f
        private var firstSeatY=0f
        private var firstSeatHit=0f
        private var downX=0f
        private var downY=0f
        private var initialX=100
        private var initialY=100
        private var initialFirst=0
        // Choose the axis once, after the drag slop; moving across the available
        // board width or height rotates by one full cycle of the seat count.
        private var rotationAxis=0
        private var stretch=false
        private var moved=false
        private var ownsGesture=false
        private var activePointer=-1
        init{
            isFocusable=true;isClickable=true
            contentDescription="Visual arrangement editor. Drag Seat 1 or the top-left rotation grip across the preview to rotate. Drag the bottom-right stretch grip to resize. Swipe elsewhere to scroll."
            setBackground(h.bg(MainActivity.PANEL,MainActivity.LINE,12f))
        }
        override fun onDraw(canvas:Canvas){
            super.onDraw(canvas)
            val board=h.board
            val w=board?.width?.takeIf{it>0}?:h.dp(320f)
            val ht=board?.height?.takeIf{it>0}?:h.dp(480f)
            val pad=h.dp(21f).toFloat()
            val displayScale=minOf((width-2*pad).coerceAtLeast(1f)/w,(height-2*pad).coerceAtLeast(1f)/ht)
            val dw=w*displayScale;val dh=ht*displayScale
            rect.set((width-dw)/2,(height-dh)/2,(width+dw)/2,(height+dh)/2)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(1f).toFloat();paint.color=MainActivity.LINE
            canvas.drawRoundRect(rect,h.dp(5f).toFloat(),h.dp(5f).toFloat(),paint)
            table.measureBoardCustomized(w,ht,h.dp(8f),resources.displayMetrics.density,seatCount,data.arrangeMode,
                data.tokenSize,data.showNames,h.uiPersonalization.automaticTokenScale(),data.arrangeFirst,
                data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing)
            val now=SystemClock.uptimeMillis()
            val count=seatCount*2
            if(targets.size!=count){targets=FloatArray(count);origins=FloatArray(0);lastFirst=-1}
            if(lastFirst!=data.arrangeFirst && lastFirst>=0 && !data.reduceMotion){
                origins=FloatArray(count){mix(it,now)};movingSince=now
            }else if(lastFirst<0||data.reduceMotion){origins=FloatArray(0)}
            lastFirst=data.arrangeFirst
            for(i in 0 until seatCount){targets[i*2]=table.x(i);targets[2*i+1]=table.y(i)}
            if(origins.isNotEmpty()&&now-movingSince<120)postInvalidateOnAnimation()
            else origins=FloatArray(0)
            val radius=(table.face()*displayScale*.46f).coerceIn(h.dp(5f).toFloat(),h.dp(19f).toFloat())
            for(i in 0 until seatCount){
                val x=rect.left+mix(i*2,now)*displayScale;val y=rect.top+mix(i*2+1,now)*displayScale
                if(i==0){firstSeatX=x;firstSeatY=y;firstSeatHit=maxOf(h.dp(21f).toFloat(),radius)}
                paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(if(i==0)1.8f else 1f).toFloat()
                paint.color=if(i==0)MainActivity.GOLD else MainActivity.MUTED
                canvas.drawCircle(x,y,radius,paint)
                paint.style=Paint.Style.FILL;paint.textAlign=Paint.Align.CENTER;paint.textSize=(radius*1.02f).coerceAtLeast(h.dp(7f).toFloat())
                canvas.drawText((i+1).toString(),x,y-(paint.ascent()+paint.descent())*.5f,paint)
            }
            // A visible resize handle outside the seat shape. The dashed-free outline
            // shows the active stretch area; both axes can be adjusted in one drag.
            val sx=(rect.width()/2-h.dp(9f))*data.arrangeStretchX/100f
            val sy=(rect.height()/2-h.dp(9f))*data.arrangeStretchY/100f
            outline.set(rect.centerX()-sx,rect.centerY()-sy,rect.centerX()+sx,rect.centerY()+sy)
            handleX=outline.right;handleY=outline.bottom
            rotationX=outline.left;rotationY=outline.top
            // Deliberately separate the two grips from the seat preview itself.
            // Only the highlighted Seat 1 and these grips own arrangement drags.
            val rr=h.dp(13f).toFloat();val ring=h.dp(7f).toFloat()
            paint.style=Paint.Style.FILL;paint.color=MainActivity.PANEL
            canvas.drawCircle(rotationX,rotationY,rr,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(2f).toFloat();paint.color=MainActivity.GOLD
            canvas.drawCircle(rotationX,rotationY,rr,paint)
            canvas.drawArc(rotationX-ring,rotationY-ring,rotationX+ring,rotationY+ring,35f,285f,false,paint)
            val ax=rotationX+ring*.766f;val ay=rotationY-ring*.643f
            canvas.drawLine(ax,ay,ax-h.dp(4f),ay,paint);canvas.drawLine(ax,ay,ax,ay-h.dp(4f),paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(1f).toFloat();paint.color=MainActivity.GOLD
            val r=h.dp(10f).toFloat()
            canvas.drawLine(handleX-r,handleY,handleX,handleY,paint);canvas.drawLine(handleX,handleY-r,handleX,handleY,paint)
            paint.style=Paint.Style.FILL;paint.color=MainActivity.PANEL;canvas.drawCircle(handleX,handleY,h.dp(13f).toFloat(),paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(2f).toFloat();paint.color=MainActivity.GOLD;canvas.drawCircle(handleX,handleY,h.dp(13f).toFloat(),paint)
            canvas.drawLine(handleX-r*.55f,handleY+r*.55f,handleX+r*.55f,handleY-r*.55f,paint)
            canvas.drawLine(handleX-r*.2f,handleY+r*.55f,handleX-r*.55f,handleY+r*.55f,paint);canvas.drawLine(handleX-r*.55f,handleY+r*.55f,handleX-r*.55f,handleY+r*.2f,paint)
            canvas.drawLine(handleX+r*.2f,handleY-r*.55f,handleX+r*.55f,handleY-r*.55f,paint);canvas.drawLine(handleX+r*.55f,handleY-r*.55f,handleX+r*.55f,handleY-r*.2f,paint)
        }
        override fun onTouchEvent(e:MotionEvent):Boolean{
            if(e.actionMasked==MotionEvent.ACTION_DOWN){
                // Only highlighted Seat 1 and the explicit grips may take gesture
                // ownership. Ordinary preview touches defer to the parent scroller.
                val x=e.x;val y=e.y;val hit=h.dp(24f)
                val resize=hypot((x-handleX).toDouble(),(y-handleY).toDouble())
                val rotate=hypot((x-rotationX).toDouble(),(y-rotationY).toDouble())
                val first=hypot((x-firstSeatX).toDouble(),(y-firstSeatY).toDouble())
                val onFirst=seatCount>1&&firstSeatHit>0f&&first<=firstSeatHit
                val rotateHit=seatCount>1&&rotate<=hit
                stretch=resize<=hit&&resize<=rotate&&(!onFirst||resize<=first)
                ownsGesture=rect.width()>0f&&(stretch||onFirst||rotateHit)
                if(!ownsGesture)return false
                activePointer=e.getPointerId(0)
            }else if(!ownsGesture)return false
            val pointer=e.findPointerIndex(activePointer)
            if(e.actionMasked==MotionEvent.ACTION_MOVE&&pointer<0)return true
            val at=if(pointer>=0)pointer else 0
            val ex=e.getX(at);val ey=e.getY(at)
            if(!ex.isFinite()||!ey.isFinite())return true
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downX=ex;downY=ey;initialX=data.arrangeStretchX;initialY=data.arrangeStretchY
                    initialFirst=data.arrangeFirst;rotationAxis=0;moved=false
                    return true
                }
                MotionEvent.ACTION_MOVE->{
                    if(!moved&&hypot((ex-downX).toDouble(),(ey-downY).toDouble())<h.dp(5f))return true
                    var nextX=data.arrangeStretchX;var nextY=data.arrangeStretchY;var nextFirst=data.arrangeFirst
                    if(stretch){
                        nextX=(initialX+(ex-downX)/maxOf(1f,rect.width()*.5f)*100).roundToInt().coerceIn(60,100)
                        nextY=(initialY+(ey-downY)/maxOf(1f,rect.height()*.5f)*100).roundToInt().coerceIn(60,100)
                    }else{
                        val dx=ex-downX;val dy=ey-downY
                        if(rotationAxis==0)rotationAxis=if(abs(dx)>=abs(dy))1 else 2
                        val fraction=if(rotationAxis==1)dx/maxOf(1f,rect.width()) else dy/maxOf(1f,rect.height())
                        nextFirst=Math.floorMod(initialFirst+(fraction*seatCount).roundToInt(),seatCount)
                    }
                    if(nextX!=data.arrangeStretchX||nextY!=data.arrangeStretchY||nextFirst!=data.arrangeFirst){
                        if(!moved){begin();moved=true;h.haptic()}
                        data.arrangeStretchX=nextX;data.arrangeStretchY=nextY;data.arrangeFirst=nextFirst;changed()
                    }
                    return true
                }
                MotionEvent.ACTION_POINTER_UP->{if(e.getPointerId(e.actionIndex)==activePointer){activePointer=-1;ownsGesture=false;parent?.requestDisallowInterceptTouchEvent(false);if(moved)finishArrangementGesture();moved=false};return true}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{activePointer=-1;ownsGesture=false;
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if(moved)finishArrangementGesture()else if(e.actionMasked==MotionEvent.ACTION_UP)performClick()
                    return true
                }
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
}
