package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.nocturne.core.TableLayout
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A compact, on-demand editor using the exact board placement solver. Only numbered
 * outlines are drawn; the preview never includes names or private characters. */
internal class ArrangementCustomization(private val h:MainActivity, private val onChange:Runnable) {
    private val data get()=h.data
    private val seatCount get()=data.players.size.coerceAtLeast(1)
    private var initiated=false
    private val preview=Preview()
    private lateinit var spacing:SeekBar
    private lateinit var spacingLabel:TextView
    private lateinit var dimensions:TextView
    fun refresh(){preview.invalidate()}
    private fun begin(){
        if(!initiated){
            data.checkpoint()
            data.clearSeatPositions()
            initiated=true
        }
    }
    private fun changed(){
        preview.invalidate()
        dimensions.text="Width ${data.arrangeStretchX}%   ·   Height ${data.arrangeStretchY}%"
        spacingLabel.text="Seat spacing · ${data.arrangeSpacing}%"
        h.board?.requestLayout()
    }
    // Avoid the Activity.finish() implicit receiver in with(h) UI callbacks.
    private fun finishArrangementGesture(){
        if(!initiated)return
        initiated=false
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
        add(detail,text("Drag around the numbered seats to rotate the starting seat. Drag the corner handle to stretch.",12f,MainActivity.MUTED,false),-1,-2,7)
        add(detail,preview,-1,305,5)
        dimensions=text("",11f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER}
        add(detail,dimensions,-1,-2,5)
        val controls=row()
        weighted(controls,vectorButton("undo-2","Move first seat back",Runnable{rotate(-1)}),2)
        weighted(controls,pill("Reset",false,Runnable{
            begin();data.arrangeFirst=0;data.arrangeStretchX=100;data.arrangeStretchY=100;data.arrangeSpacing=100
            spacing.progress=6;changed();finishArrangementGesture();haptic()
        }),2)
        weighted(controls,vectorButton("rotate-cw","Move first seat forward",Runnable{rotate(1)}),2)
        add(detail,controls,-1,44,8)
        spacingLabel=text("",12f,MainActivity.TEXT,false)
        add(detail,spacingLabel,-1,-2,3)
        spacing=expressiveSlider().apply{
            max=6;progress=(data.arrangeSpacing-70)/5;keyProgressIncrement=1;contentDescription="Seat spacing, 70 to 100 percent"
        }
        spacing.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){begin()}
            override fun onProgressChanged(b:SeekBar,value:Int,fromUser:Boolean){
                if(!fromUser)return
                begin();data.arrangeSpacing=70+value*5;changed()
                if(!b.isPressed)finishArrangementGesture()
            }
            override fun onStopTrackingTouch(b:SeekBar){finishArrangementGesture()}
        })
        add(detail,spacing,-1,44,0);add(root,detail,-1,-2,0)
        dimensions.text="Width ${data.arrangeStretchX}%   ·   Height ${data.arrangeStretchY}%"
        spacingLabel.text="Seat spacing · ${data.arrangeSpacing}%"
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
        private var handleX=0f
        private var handleY=0f
        private var downX=0f
        private var downY=0f
        private var initialX=100
        private var initialY=100
        private var initialFirst=0
        private var lastAngle=0.0
        private var sweep=0.0
        private var stretch=false
        private var moved=false
        private var activePointer=-1
        init{
            isFocusable=true;isClickable=true
            contentDescription="Visual arrangement editor. Swipe around seats to change first seat, drag bottom right handle to stretch. Arrow controls also move the first seat."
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
            val radius=(table.face()*displayScale*.46f).coerceIn(h.dp(5f).toFloat(),h.dp(19f).toFloat())
            for(i in 0 until seatCount){
                val x=rect.left+table.x(i)*displayScale;val y=rect.top+table.y(i)*displayScale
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
            if(e.actionMasked==MotionEvent.ACTION_DOWN)activePointer=e.getPointerId(0)
            val pointer=e.findPointerIndex(activePointer)
            if(e.actionMasked==MotionEvent.ACTION_MOVE&&pointer<0)return true
            val at=if(pointer>=0)pointer else 0
            val ex=e.getX(at);val ey=e.getY(at)
            if(!ex.isFinite()||!ey.isFinite())return true
            val angle=atan2((ey-rect.centerY()).toDouble(),(ex-rect.centerX()).toDouble())
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downX=ex;downY=ey;initialX=data.arrangeStretchX;initialY=data.arrangeStretchY
                    initialFirst=data.arrangeFirst;lastAngle=angle;sweep=0.0;moved=false
                    stretch=hypot((ex-handleX).toDouble(),(ey-handleY).toDouble())<h.dp(30f)
                    return true
                }
                MotionEvent.ACTION_MOVE->{
                    if(!moved&&hypot((ex-downX).toDouble(),(ey-downY).toDouble())<h.dp(5f))return true
                    if(!moved){begin();moved=true;h.haptic()}
                    if(stretch){
                        data.arrangeStretchX=(initialX+(ex-downX)/maxOf(1f,rect.width()*.5f)*100).roundToInt().coerceIn(60,100)
                        data.arrangeStretchY=(initialY+(ey-downY)/maxOf(1f,rect.height()*.5f)*100).roundToInt().coerceIn(60,100)
                    }else{
                        var delta=angle-lastAngle
                        if(delta>Math.PI)delta-=2*Math.PI
                        if(delta< -Math.PI)delta+=2*Math.PI
                        sweep+=delta;lastAngle=angle
                        data.arrangeFirst=Math.floorMod(initialFirst+(sweep*seatCount/(2*Math.PI)).roundToInt(),seatCount)
                    }
                    changed();return true
                }
                MotionEvent.ACTION_POINTER_UP->{if(e.getPointerId(e.actionIndex)==activePointer){activePointer=-1;if(moved)finishArrangementGesture();moved=false};return true}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{activePointer=-1;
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
