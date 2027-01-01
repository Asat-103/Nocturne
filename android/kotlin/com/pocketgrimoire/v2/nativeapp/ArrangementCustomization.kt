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
import kotlin.math.floor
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
    private var geometryDirty=false
    private val updateBoard=Runnable{updatePosted=false;h.board?.requestLayout()}

    fun refresh(){preview.resetRotation();preview.invalidate()}
    private fun begin(){
        if(!initiated){
            data.checkpoint()
            data.clearSeatPositions()
            geometryDirty=false
            initiated=true
        }
    }
    private fun changed(oldFirst:Int=data.arrangeFirst,rotationDelta:Int=0,geometryChanged:Boolean=true,directMotion:Boolean=false){
        if(rotationDelta!=0){
            if(!directMotion)preview.rotationChanged(rotationDelta)
            if(!geometryChanged&&!directMotion)h.board?.animateArrangementRotation(oldFirst,data.arrangeFirst,rotationDelta)
        }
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
        // Pure rotation owns its own shared board animation. Only geometry
        // changes need the coalesced resize/spacing relayout.
        if(geometryChanged){
            geometryDirty=true
            if(!updatePosted){updatePosted=true;preview.postDelayed(updateBoard,32)}
        }
    }
    // Avoid the Activity.finish() implicit receiver in with(h) UI callbacks.
    private fun finishArrangementGesture(){
        if(!initiated)return
        initiated=false
        preview.removeCallbacks(updateBoard);updatePosted=false
        data.save();h.board?.let{if(geometryDirty)it.requestLayout();it.invalidate();it.post{if(h.board===it)h.statusChanged()}};onChange.run()
        geometryDirty=false
    }
    private fun rotate(by:Int){
        if(seatCount<=1)return
        begin();val old=data.arrangeFirst;data.arrangeFirst=Math.floorMod(old+by,seatCount)
        changed(old,by,false);finishArrangementGesture();h.haptic()
    }
    fun view():LinearLayout=with(h){
        val root=vertical()
        val detail=vertical().apply{visibility=View.GONE;setPadding(dp(4f),dp(6f),dp(4f),dp(6f))}
        val expand=pill("Fine-Tune Arrangement",false,Runnable{})
        fun paintHeader(){
            val open=detail.visibility==View.VISIBLE
            IconGlyph.apply(expand,if(open)"chevron-up" else "chevron-down",MainActivity.TEXT,18,true)
            expand.contentDescription=if(open)"Collapse arrangement editor" else "Expand arrangement editor"
        }
        paintHeader();expand.setOnClickListener{
            if(!data.reduceMotion){
                // Capturing the entire More content lets every following card
                // follow the changing height rather than jumping at the end.
                var ancestor:View?=root
                while(ancestor!=null&&ancestor.tag!="grim-more-body")ancestor=ancestor.parent as? View
                val scene=(ancestor as? android.view.ViewGroup)?:root
                android.transition.TransitionManager.beginDelayedTransition(scene,android.transition.ChangeBounds().setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator()))
            }
            detail.visibility=if(detail.visibility==View.VISIBLE)View.GONE else View.VISIBLE
            paintHeader()
            if(detail.visibility==View.VISIBLE)preview.invalidate()
        }
        add(root,expand,-1,44,0)
        val controls=row().apply{tag="grim-arrangement-rotate-controls"}
        val back=vectorButton("undo-2","Move first seat back",Runnable{rotate(-1)})
        IconGlyph.apply(back,"undo-2",MainActivity.TEXT,27,false)
        weighted(controls,back,2)
        weighted(controls,pill("Reset",false,Runnable{
            val old=data.arrangeFirst
            val resized=data.arrangeStretchX!=100||data.arrangeStretchY!=100||data.arrangeSpacing!=100
            if(old!=0||resized){
                begin();data.arrangeFirst=0;data.arrangeStretchX=100;data.arrangeStretchY=100;data.arrangeSpacing=100
                spacing.progress=6;changed(old,-old,resized);finishArrangementGesture();haptic()
            }
        }),2)
        val forward=vectorButton("rotate-cw","Move first seat forward",Runnable{rotate(1)})
        IconGlyph.apply(forward,"rotate-cw",MainActivity.TEXT,27,false)
        weighted(controls,forward,2)
        for(i in 0 until controls.childCount){
            val control=controls.getChildAt(i);control.layoutParams=control.layoutParams.apply{height=dp(56f)}
        }
        add(detail,controls,-1,56,5)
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
                begin();val old=data.arrangeFirst;data.arrangeFirst=value.coerceIn(0,seatCount-1)
                changed(old,data.arrangeFirst-old,false)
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
            override fun onViewDetachedFromWindow(v:View){preview.finishDirect();finishArrangementGesture()}
        })
        root
    }
    private inner class Preview:View(h){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect=RectF()
        private val table=TableLayout()
        private val outline=RectF()
        // All seats share one unwrapped phase. Interpolating the phase along
        // neighboring anchors avoids independent chords crossing and clustering
        // when repeated taps retarget an in-flight rotation.
        private var phaseCount=0
        private var phaseFrom=0f
        private var phaseTarget=0f
        private var phaseSince=0L
        private var phaseDuration=0L
        private var directTracking=false
        private var settlingDirect=false
        private var directPhase=0f
        private var renderedPhase=0f
        private var lastDirectStep=0
        private var fingerOffsetX=0f
        private var fingerOffsetY=0f
        private var lastPointerAngle=0.0
        private var dragAngle=0.0
        private var nearCenter=false
        private var polarPath=false
        private var pathCenterX=0f
        private var pathCenterY=0f
        private var pathAngles=DoubleArray(0)
        private var pathRadii=FloatArray(0)
        private val fullTurn=2.0*Math.PI
        private fun phase(now:Long):Float{
            if(directTracking)return directPhase
            if(data.reduceMotion||phaseDuration==0L)return phaseTarget
            val p=((now-phaseSince)/phaseDuration.toFloat()).coerceIn(0f,1f)
            val ease=1f-(1f-p)*(1f-p)
            return phaseFrom+(phaseTarget-phaseFrom)*ease
        }
        fun resetRotation(){
            phaseCount=seatCount;phaseFrom=data.arrangeFirst.toFloat();phaseTarget=phaseFrom;phaseDuration=0L;directTracking=false;settlingDirect=false
        }
        fun rotationChanged(delta:Int){
            if(data.reduceMotion){resetRotation();return}
            settlingDirect=false
            val now=SystemClock.uptimeMillis()
            if(phaseCount!=seatCount){
                phaseCount=seatCount;phaseFrom=(data.arrangeFirst-delta).toFloat();phaseTarget=phaseFrom;phaseDuration=0L
            }
            phaseFrom=phase(now)
            phaseTarget+=delta
            phaseSince=now
            phaseDuration=(150f+abs(phaseTarget-phaseFrom)*16f).toLong().coerceIn(150L,280L)
        }
        /** Build a physical angle/radius map from the same canonical anchors
         * as the board. A fallback grid or column path uses its polyline instead. */
        private fun configurePath(w:Int,ht:Int){
            pathCenterX=w*.5f;pathCenterY=ht*.5f
            val n=seatCount
            if(pathAngles.size!=n+1){pathAngles=DoubleArray(n+1);pathRadii=FloatArray(n)}
            polarPath=data.arrangeMode!="columns"&&n>=3
            if(!polarPath)return
            for(i in 0 until n){
                val x=table.x(i)-pathCenterX;val y=table.y(i)-pathCenterY
                var theta=kotlin.math.atan2(y.toDouble(),x.toDouble())
                if(i>0)while(theta<pathAngles[i-1])theta+=fullTurn
                pathAngles[i]=theta;pathRadii[i]=hypot(x.toDouble(),y.toDouble()).toFloat()
                if(pathRadii[i]<1f||(i>0&&pathAngles[i]-pathAngles[i-1]<.005))polarPath=false
            }
            pathAngles[n]=pathAngles[0]+fullTurn
            if(pathAngles[n]-pathAngles[n-1]<.005)polarPath=false
        }
        private fun coordinate(index:Int,axis:Int,phase:Float):Float{
            val position=index+phase
            val segment=floor(position).toInt()
            val fraction=position-segment
            val a=Math.floorMod(segment,seatCount);val b=Math.floorMod(segment+1,seatCount)
            if(polarPath){
                val theta=pathAngles[a]+(pathAngles[a+1]-pathAngles[a])*fraction
                val radius=pathRadii[a]+(pathRadii[b]-pathRadii[a])*fraction
                val x=pathCenterX+radius*kotlin.math.cos(theta).toFloat()
                val y=pathCenterY+radius*kotlin.math.sin(theta).toFloat()
                return if(axis==0)x else y
            }
            val from=if(axis==0)table.x(a) else table.y(a)
            val to=if(axis==0)table.x(b) else table.y(b)
            return from+(to-from)*fraction
        }
        private fun angleForPhase(value:Float):Double{
            val whole=floor(value).toInt();val fraction=value-whole
            val index=Math.floorMod(whole,seatCount);val turns=Math.floorDiv(whole,seatCount)
            return pathAngles[index]+(pathAngles[index+1]-pathAngles[index])*fraction+turns*fullTurn
        }
        private fun phaseForAngle(value:Double):Float{
            val turn=floor((value-pathAngles[0])/fullTurn).toInt()
            val angle=value-turn*fullTurn
            var index=0
            while(index<seatCount-1&&angle>=pathAngles[index+1])index++
            val fraction=((angle-pathAngles[index])/(pathAngles[index+1]-pathAngles[index])).coerceIn(0.0,1.0)
            return (turn*seatCount+index+fraction).toFloat()
        }
        private fun pointerAngle(x:Float,y:Float)=kotlin.math.atan2((y-rect.centerY()).toDouble(),(x-rect.centerX()).toDouble())
        private fun beginDirect(){
            directTracking=true;settlingDirect=false;directPhase=renderedPhase
            phaseFrom=directPhase;phaseDuration=0L
            // The stored target may be in flight when the highlighted seat
            // is grabbed. Keep its unwrapped integer order while starting
            // from exactly the last drawn position.
            lastDirectStep=phaseTarget.roundToInt()
            nearCenter=false
            if(polarPath){
                dragAngle=angleForPhase(directPhase)
                lastPointerAngle=pointerAngle(downX-fingerOffsetX,downY-fingerOffsetY)
            }
        }
        private fun followDirect(x:Float,y:Float):Float{
            val fingerX=x-fingerOffsetX;val fingerY=y-fingerOffsetY
            if(polarPath){
                val radius=hypot((fingerX-rect.centerX()).toDouble(),(fingerY-rect.centerY()).toDouble())
                // No meaningful angle at the center. Resume without an
                // arbitrary half-turn when the pointer leaves this dead zone.
                if(radius<maxOf(h.dp(6f).toDouble(),minOf(rect.width(),rect.height())*.08)){nearCenter=true;return directPhase}
                val now=pointerAngle(fingerX,fingerY)
                if(nearCenter){nearCenter=false;lastPointerAngle=now;return directPhase}
                var delta=now-lastPointerAngle
                while(delta>Math.PI)delta-=fullTurn
                while(delta< -Math.PI)delta+=fullTurn
                lastPointerAngle=now;dragAngle+=delta
                return phaseForAngle(dragAngle)
            }
            // Columns/grid: project to neighboring segments in screen
            // space. Local search + a small continuity cost prevents jumping
            // to a distant crossing segment at the middle of the table.
            val scale=rect.width()/maxOf(1f,pathCenterX*2f)
            val center=floor(directPhase).toInt();var nearest=directPhase;var best=Float.POSITIVE_INFINITY
            val tolerance=h.dp(2f).toFloat()
            for(k in center-2..center+2){
                val a=Math.floorMod(k,seatCount);val b=Math.floorMod(k+1,seatCount)
                val ax=rect.left+table.x(a)*scale;val ay=rect.top+table.y(a)*scale
                val vx=(table.x(b)-table.x(a))*scale;val vy=(table.y(b)-table.y(a))*scale
                val len=vx*vx+vy*vy
                if(len<.01f)continue
                val t=(((fingerX-ax)*vx+(fingerY-ay)*vy)/len).coerceIn(0f,1f)
                val dx=fingerX-ax-vx*t;val dy=fingerY-ay-vy*t
                val candidate=k+t;val jump=candidate-directPhase
                val cost=dx*dx+dy*dy+jump*jump*tolerance*tolerance
                if(cost<best){best=cost;nearest=candidate}
            }
            return nearest
        }
        fun finishDirect(){
            if(!directTracking)return
            directTracking=false
            phaseFrom=directPhase;phaseTarget=lastDirectStep.toFloat();phaseSince=SystemClock.uptimeMillis()
            settlingDirect=!data.reduceMotion&&abs(phaseTarget-phaseFrom)>.01f
            phaseDuration=if(settlingDirect)135L else 0L
            h.board?.finishArrangementScrub(lastDirectStep)
            postInvalidateOnAnimation()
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
        private var scrubSteps=0
        // Choose the axis once, after the drag slop; moving across the available
        // board width or height rotates by one full cycle of the seat count.
        private var rotationAxis=0
        private var seatDrag=false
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
                data.tokenSize,data.showNames,h.uiPersonalization.automaticTokenScale(),0,
                data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing)
            configurePath(w,ht)
            val now=SystemClock.uptimeMillis()
            if(phaseCount!=seatCount||Math.floorMod(phaseTarget.roundToInt(),seatCount)!=data.arrangeFirst){
                phaseCount=seatCount;phaseFrom=data.arrangeFirst.toFloat();phaseTarget=phaseFrom;phaseDuration=0L
            }
            val rotationPhase=phase(now)
            val seatAlpha=255
            if(phaseDuration>0L&&now-phaseSince<phaseDuration)postInvalidateOnAnimation()
            else if(phaseDuration>0L){
                // Rebase at rest to avoid ever accumulating large floating-point phases.
                phaseTarget=data.arrangeFirst.toFloat();phaseFrom=phaseTarget;phaseDuration=0L;settlingDirect=false
            }
            renderedPhase=rotationPhase
            val radius=(table.face()*displayScale*.46f).coerceIn(h.dp(5f).toFloat(),h.dp(19f).toFloat())
            for(i in 0 until seatCount){
                val x=rect.left+coordinate(i,0,rotationPhase)*displayScale;val y=rect.top+coordinate(i,1,rotationPhase)*displayScale
                if(i==0){firstSeatX=x;firstSeatY=y;firstSeatHit=maxOf(h.dp(21f).toFloat(),radius)}
                paint.style=Paint.Style.STROKE;paint.strokeWidth=h.dp(if(i==0)1.8f else 1f).toFloat()
                paint.color=if(i==0)MainActivity.GOLD else MainActivity.MUTED
                paint.alpha=seatAlpha
                canvas.drawCircle(x,y,radius,paint)
                paint.style=Paint.Style.FILL;paint.textAlign=Paint.Align.CENTER;paint.textSize=(radius*1.02f).coerceAtLeast(h.dp(7f).toFloat())
                canvas.drawText((i+1).toString(),x,y-(paint.ascent()+paint.descent())*.5f,paint)
            }
            paint.alpha=255
            // A visible resize handle outside the seat shape. The dashed-free outline
            // shows the active stretch area; both axes can be adjusted in one drag.
            val sx=(rect.width()/2-h.dp(9f))*data.arrangeStretchX/100f
            val sy=(rect.height()/2-h.dp(9f))*data.arrangeStretchY/100f
            outline.set(rect.centerX()-sx,rect.centerY()-sy,rect.centerX()+sx,rect.centerY()+sy)
            handleX=outline.right;handleY=outline.bottom
            rotationX=outline.left;rotationY=outline.top
            // Deliberately separate the two grips from the seat preview itself.
            // Only the highlighted Seat 1 and these grips own arrangement drags.
            val rr=h.dp(20f).toFloat();val ring=h.dp(11f).toFloat()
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
                val rotateHit=seatCount>1&&rotate<=h.dp(30f)
                stretch=resize<=hit&&resize<=rotate&&(!onFirst||resize<=first)
                seatDrag=!stretch&&onFirst&&(!rotateHit||first<=rotate)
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
                    fingerOffsetX=ex-firstSeatX;fingerOffsetY=ey-firstSeatY
                    initialFirst=data.arrangeFirst;rotationAxis=0;scrubSteps=0;moved=false
                    return true
                }
                MotionEvent.ACTION_MOVE->{
                    if(!moved&&hypot((ex-downX).toDouble(),(ey-downY).toDouble())<h.dp(5f))return true
                    if(seatDrag){
                        if(!moved){begin();moved=true;beginDirect();h.haptic()}
                        directPhase=followDirect(ex,ey)
                        val step=directPhase.roundToInt()
                        val delta=step-lastDirectStep
                        if(delta!=0){
                            val old=data.arrangeFirst
                            lastDirectStep=step;phaseTarget=step.toFloat()
                            data.arrangeFirst=Math.floorMod(step,seatCount)
                            changed(old,delta,false,directMotion=true)
                            // Keep the laid-out canonical slots synchronized at
                            // integer boundaries. Fractional frames remain pure
                            // translations; release cannot expose stale slots.
                            h.board?.requestLayout()
                        }
                        h.board?.scrubArrangementPhase(directPhase)
                        postInvalidateOnAnimation()
                        return true
                    }
                    var nextX=data.arrangeStretchX;var nextY=data.arrangeStretchY;var nextFirst=data.arrangeFirst;var delta=0
                    if(stretch){
                        nextX=(initialX+(ex-downX)/maxOf(1f,rect.width()*.5f)*100).roundToInt().coerceIn(60,100)
                        nextY=(initialY+(ey-downY)/maxOf(1f,rect.height()*.5f)*100).roundToInt().coerceIn(60,100)
                    }else{
                        val dx=ex-downX;val dy=ey-downY
                        if(rotationAxis==0)rotationAxis=if(abs(dx)>=abs(dy))1 else 2
                        val fraction=if(rotationAxis==1)dx/maxOf(1f,rect.width()) else dy/maxOf(1f,rect.height())
                        val steps=(fraction*seatCount).roundToInt()
                        delta=steps-scrubSteps;scrubSteps=steps
                        nextFirst=Math.floorMod(initialFirst+steps,seatCount)
                    }
                    val resized=nextX!=data.arrangeStretchX||nextY!=data.arrangeStretchY
                    if(resized||delta!=0||nextFirst!=data.arrangeFirst){
                        if(!moved){begin();moved=true;h.haptic()}
                        val old=data.arrangeFirst
                        data.arrangeStretchX=nextX;data.arrangeStretchY=nextY;data.arrangeFirst=nextFirst
                        changed(old,delta,resized)
                    }
                    return true
                }
                MotionEvent.ACTION_POINTER_UP->{if(e.getPointerId(e.actionIndex)==activePointer){activePointer=-1;ownsGesture=false;parent?.requestDisallowInterceptTouchEvent(false);if(moved){finishDirect();finishArrangementGesture()};moved=false};return true}
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{activePointer=-1;ownsGesture=false;
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if(moved){finishDirect();finishArrangementGesture()}else if(e.actionMasked==MotionEvent.ACTION_UP)performClick()
                    return true
                }
            }
            return true
        }
        override fun performClick():Boolean{super.performClick();return true}
    }
}
