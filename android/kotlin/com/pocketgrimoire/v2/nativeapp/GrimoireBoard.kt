package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.*
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.*
import com.nocturne.core.TableLayout
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/**
 * Native Storyteller board. Layout is authored by TableLayout; the ViewGroup
 * owns clipping, real circular hit-testing, drags and attachment feedback.
 * TokenView and Chip retain their established JVM names for Android consumers.
 */
class GrimoireBoard(c:Context,private val data:GrimoireData,private val host:Host):ViewGroup(c) {
    interface Host {
        fun select(i:Int)
        fun swap(a:Int,b:Int)
        fun moveReminder(from:Int,index:Int,to:Int)
        fun selectReminder(owner:Int,index:Int)
        fun selectSupport(id:String)
        fun haptic()
        fun statusChanged() {}
        fun radialAction(seat:Int,action:String) {}
        fun radialReminderAction(owner:Int,index:Int,action:String) {}
        fun radialSupportAction(id:String,action:String) {}
        fun selectUnseated(uid:String) {}
        fun radialUnseatedAction(uid:String,action:String) {}
    }
    private val nodes=ArrayList<LinearLayout>()
    private var arrangementAnimator:ValueAnimator?=null
    private var arrangementPhase=0f
    private var arrangementTarget=0f
    private var arrangementLayoutFirst=0
    private var arrangementFade=false
    private var arrangementPolar=false
    private var arrangementScrubbing=false
    private var arrangementAnimating=false
    private var radialPlan:PlayerRadialMenu.Plan?=null
    private var radialSelected=-1
    private var radialProgress=0f
    private var radialAnimator:ValueAnimator?=null
    private var radialIcons:List<android.graphics.drawable.Drawable?> = emptyList()
    private var radialChips:List<Chip?> = emptyList()
    private var radialSource:View?=null
    private var radialOverlay:View?=null
    private var radialOverlayHost:ViewGroup?=null
    private var pendingHold:Runnable?=null
    private val radialLocation=IntArray(2)
    private val reminderNodes=ArrayList<Chip>()
    private val supports=ArrayList<Support>()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val boardInteriorClip=Path()
    private val childGoldClip=Path()
    private val attachmentPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePaint=Paint(Paint.ANTI_ALIAS_FLAG)
    @JvmField var hoverParent=-1
    @JvmField var settledParent=-1
    @JvmField var hoverRadius=0f
    @JvmField var settledRadius=0f
    @JvmField var settlementPulse=0f
    private var attachmentPulse:ValueAnimator?=null
    private var particleMotion:ValueAnimator?=null
    private var particleSeat=-1
    private var particleProgress=0f
    private val density=resources.displayMetrics.density
    private val grain=makeGrain()
    private var currentTokenSize=0
    private val table=TableLayout()
    private val gutterPrefs= (c as? MainActivity)?.uiPersonalization
    private var gutter=ReminderGutterLayout.resolve(0,0,1f,"off","auto",false)
    private var gutterW=-1
    private var gutterH=-1
    private var gutterMode=""
    private var gutterSide=""
    private var gutterOpen=false
    private var gutterChipSize=0
    private var gutterSurface:View?=null
    private var gutterOpening=false
    private var gutterClosing=false
    private var gutterGrip:TextView?=null
    private var gutterGripGlyph=""
    private val gutterMotionPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val gutterStart=LinkedHashMap<View,FloatArray>()
    private class SeatMotion(
        val players:Map<String,FloatArray>,
        val reminders:Map<GrimoireData.Reminder,FloatArray>,
        val width:Int,val height:Int
    )
    private var pendingSeatMotion:SeatMotion?=null
    private var seatMotionAnimator:ValueAnimator?=null
    private val seatMotionOffsets=LinkedHashMap<View,FloatArray>()

    /** Capture actual screen positions, not list indexes: the authoritative
     * roster can be reordered while attached reminders keep their owners. */
    private fun captureSeatMotion():SeatMotion?{
        if(data.reduceMotion||!InteractionPreferences.animateSeatSwaps(context)||
            !isLaidOut||nodes.size!=data.players.size||width<=0||height<=0)return null
        fun center(v:View)=floatArrayOf(v.left+v.translationX+v.width*.5f,v.top+v.translationY+v.height*.5f)
        val players=data.players.mapIndexed{i,p->p.uid to center(nodes[i])}.toMap()
        val chips=java.util.IdentityHashMap<GrimoireData.Reminder,FloatArray>()
        reminderNodes.filter{it.owner>=0&&it.visibility==VISIBLE}.forEach{chips[it.reminder]=center(it)}
        return SeatMotion(players,chips,width,height)
    }
    private fun reloadWithSeatMotion(motion:SeatMotion?){
        reload()
        // Layout consumes the snapshot before the first new frame is drawn.
        pendingSeatMotion=motion
    }
    private fun finishSeatMotion(){
        pendingSeatMotion=null
        val old=seatMotionAnimator;seatMotionAnimator=null;old?.cancel()
        seatMotionOffsets.keys.forEach{it.translationX=0f;it.translationY=0f}
        seatMotionOffsets.clear()
    }
    private fun startSeatMotion(){
        val previous=pendingSeatMotion?:return
        pendingSeatMotion=null
        if(previous.width!=width||previous.height!=height||data.reduceMotion||!InteractionPreferences.animateSeatSwaps(context))return
        fun place(v:View,old:FloatArray?){
            if(old==null||v.visibility!=VISIBLE)return
            val dx=old[0]-v.left-v.width*.5f;val dy=old[1]-v.top-v.height*.5f
            if(kotlin.math.hypot(dx,dy)<1f)return
            v.translationX=dx;v.translationY=dy
            seatMotionOffsets[v]=floatArrayOf(dx,dy)
        }
        nodes.forEachIndexed{i,v->place(v,previous.players[data.players[i].uid])}
        reminderNodes.filter{it.owner>=0}.forEach{place(it,previous.reminders[it.reminder])}
        if(seatMotionOffsets.isEmpty())return
        val animation=ValueAnimator.ofFloat(1f,0f).apply{
            duration=230L;interpolator=DecelerateInterpolator(1.35f)
            addUpdateListener{driver->if(seatMotionAnimator===driver){
                val phase=driver.animatedValue as Float
                seatMotionOffsets.forEach{(v,offset)->v.translationX=offset[0]*phase;v.translationY=offset[1]*phase}
            }}
            addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){
                if(seatMotionAnimator===animation)finishSeatMotion()
            }})
        }
        seatMotionAnimator=animation;animation.start()
    }

    init {
        setWillNotDraw(false);clipChildren=false;clipToPadding=false
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription="Storyteller grimoire board, clockwise seat order"
        reload()
    }

    fun dp(n:Float)=Math.round(n*density)

    private fun makeGrain():Bitmap {
        val bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888)
        val random=Random(1208)
        val pixels=IntArray(96*96){Color.argb(random.nextInt(35),90,43,132)}
        bitmap.setPixels(pixels,0,96,0,0,96,96)
        return bitmap
    }

    /** One shared unwrapped offset advances every seat together along the board path.
     * Repeated input retargets the current phase, never starts independent token tweens. */
    @JvmOverloads fun animateArrangementRotation(oldFirst:Int,newFirst:Int,signedDelta:Int=0){
        finishSeatMotion()
        val count=nodes.size
        val inferred=if(count>0){val forward=Math.floorMod(newFirst-oldFirst,count);if(forward*2>count)forward-count else forward}else 0
        val delta=if(signedDelta!=0)signedDelta else inferred
        if(count<2||data.reduceMotion||delta==0||!isLaidOut){finishArrangementRotation();requestLayout();invalidate();return}
        clearRadial()
        if(!arrangementAnimating){arrangementPhase=oldFirst.toFloat();arrangementTarget=arrangementPhase}
        val previous=arrangementAnimator;arrangementAnimator=null;previous?.cancel();arrangementTarget+=delta
        arrangementAnimating=true
        arrangementScrubbing=false
        arrangementPolar=data.arrangeMode!="columns"&&isPolarArrangement()
        arrangementFade=data.arrangeMode!="columns"&&!arrangementPolar
        if(arrangementFade){
            // A fallback grid may geometrically cross. Compact shared fade
            // avoids stacking there; two columns have safe top/bottom joins.
            nodes.forEach{it.translationX=0f;it.translationY=0f;it.alpha=.28f}
            reminderNodes.filter{it.owner>=0}.forEach{it.translationX=0f;it.translationY=0f;it.alpha=.28f}
            requestLayout()
        }else{applyArrangementPhase();requestLayout()}
        val start=arrangementPhase;val target=arrangementTarget
        val animation=ValueAnimator.ofFloat(0f,1f).apply{
            duration=if(arrangementFade)160L else (165+min(280f,kotlin.math.abs(target-start)*52f)).toLong()
            interpolator=DecelerateInterpolator(1.35f)
            addUpdateListener{driver->if(arrangementAnimator===driver){
                val t=driver.animatedValue as Float;arrangementPhase=start+(target-start)*t
                if(arrangementFade){val alpha=.28f+.72f*t;nodes.forEach{it.alpha=alpha};reminderNodes.filter{it.owner>=0}.forEach{it.alpha=alpha}}
                else applyArrangementPhase()
                invalidate()
            }}
            addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){if(arrangementAnimator===animation){finishArrangementRotation();requestLayout()}}})
        }
        arrangementAnimator=animation;animation.start()
    }
    /** Direct manipulation is not a sequence of separate token tweens. */
    fun scrubArrangementPhase(phase:Float){
        if(nodes.size<2||!isLaidOut||!phase.isFinite())return
        if(!arrangementScrubbing){
            finishSeatMotion()
            val old=arrangementAnimator;arrangementAnimator=null;old?.cancel()
            clearRadial();arrangementScrubbing=true;arrangementAnimating=true;arrangementFade=false
            arrangementPolar=data.arrangeMode!="columns"&&isPolarArrangement()
            nodes.forEach{it.alpha=1f}
            reminderNodes.filter{it.owner>=0}.forEach{it.alpha=1f}
            // The editor clears manual pin coordinates on first movement.
            requestLayout()
        }
        arrangementPhase=phase;arrangementTarget=phase
        applyArrangementPhase();invalidate()
    }
    fun finishArrangementScrub(step:Int){
        if(!arrangementScrubbing)return
        arrangementScrubbing=false;arrangementTarget=step.toFloat()
        if(data.reduceMotion||kotlin.math.abs(arrangementTarget-arrangementPhase)<.01f){finishArrangementRotation();requestLayout();invalidate();return}
        val start=arrangementPhase;val target=arrangementTarget
        val animation=ValueAnimator.ofFloat(0f,1f).apply{
            duration=135L;interpolator=DecelerateInterpolator()
            addUpdateListener{driver->if(arrangementAnimator===driver){
                arrangementPhase=start+(target-start)*(driver.animatedValue as Float)
                applyArrangementPhase();invalidate()
            }}
            addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){
                if(arrangementAnimator===animation){finishArrangementRotation();requestLayout()}
            }})
        }
        arrangementAnimator=animation;animation.start()
    }
    fun animateArrangementChange(change:()->Unit){val old=data.arrangeFirst;change();animateArrangementRotation(old,data.arrangeFirst)}
    private fun finishArrangementRotation(){
        val active=arrangementAnimating;arrangementAnimating=false;val animation=arrangementAnimator;arrangementAnimator=null;animation?.cancel()
        if(active){nodes.forEach{it.translationX=0f;it.translationY=0f;it.alpha=1f};reminderNodes.filter{it.owner>=0}.forEach{it.translationX=0f;it.translationY=0f;it.alpha=1f}}
        arrangementPhase=data.arrangeFirst.toFloat();arrangementTarget=arrangementPhase;arrangementFade=false;arrangementPolar=false;arrangementScrubbing=false
    }
    private fun canonicalNode(slot:Int):View=nodes[Math.floorMod(slot-arrangementLayoutFirst,nodes.size)]
    private fun isPolarArrangement():Boolean{
        if(nodes.size<3)return true
        val cx=gutter.play.centerX();val cy=gutter.play.centerY();var total=0.0
        fun angle(slot:Int):Double{val v=canonicalNode(slot);return kotlin.math.atan2((v.top+v.height*.5f-cy).toDouble(),(v.left+v.width*.5f-cx).toDouble())}
        for(i in nodes.indices){var delta=angle((i+1)%nodes.size)-angle(i);while(delta<0)delta+=2*Math.PI;total+=delta}
        return total<2.6*Math.PI&&total>1.4*Math.PI
    }
    private fun applyArrangementPhase(){
        if(!arrangementAnimating||arrangementFade||nodes.size<2)return
        val cx=gutter.play.centerX();val cy=gutter.play.centerY();val n=nodes.size
        for(i in nodes.indices){
            val slot=i+arrangementPhase;val base=kotlin.math.floor(slot).toInt();val t=slot-base
            val a=canonicalNode(Math.floorMod(base,n));val b=canonicalNode(Math.floorMod(base+1,n));val v=nodes[i]
            val ax=a.left+a.width*.5f-cx;val ay=a.top+a.height*.5f-cy;val bx=b.left+b.width*.5f-cx;val by=b.top+b.height*.5f-cy
            val fit=if(arrangementPolar){
                val aa=kotlin.math.atan2(ay.toDouble(),ax.toDouble());var delta=kotlin.math.atan2(by.toDouble(),bx.toDouble())-aa;while(delta<0)delta+=2*Math.PI
                val radius=kotlin.math.hypot(ax,ay)+(kotlin.math.hypot(bx,by)-kotlin.math.hypot(ax,ay))*t
                val theta=aa+delta*t;playCenter(cx+radius*kotlin.math.cos(theta).toFloat(),cy+radius*kotlin.math.sin(theta).toFloat(),v.width,v.height)
            }else{
                playCenter(cx+ax+(bx-ax)*t,cy+ay+(by-ay)*t,v.width,v.height)
            }
            v.translationX=fit[0]-(v.left+v.width*.5f);v.translationY=fit[1]-(v.top+v.height*.5f)
        }
        for(ch in reminderNodes)if(ch.owner in nodes.indices){val owner=nodes[ch.owner];ch.translationX=owner.translationX;ch.translationY=owner.translationY}
    }

    fun animateRotationForPlayer(index:Int,priorRotation:Int) {
        if(index !in nodes.indices||index !in data.players.indices)return
        val token=nodes[index].getChildAt(0)
        val finalRotation=data.players[index].rotation
        token.animate().cancel()
        if(data.reduceMotion){token.rotation=finalRotation.toFloat();return}
        token.rotation=priorRotation.toFloat()
        var target=finalRotation.toFloat()
        while(target<=priorRotation+.5f)target+=360f
        token.animate().rotation(target).setDuration(210).setInterpolator(DecelerateInterpolator())
            .withEndAction{if(index in nodes.indices&&nodes[index].getChildAt(0)===token)token.rotation=finalRotation.toFloat()}.start()
    }

    fun burstForPlayer(index:Int) {
        if(data.reduceMotion||index !in nodes.indices)return
        particleMotion?.cancel();particleSeat=index;particleProgress=0f
        val animator=ValueAnimator.ofFloat(0f,1f).apply {
            duration=350;interpolator=DecelerateInterpolator()
            addUpdateListener { particleProgress=it.animatedValue as Float;invalidate() }
            addListener(object:AnimatorListenerAdapter(){
                override fun onAnimationEnd(animation:Animator){if(particleMotion===animation){particleSeat=-1;invalidate()}}
            })
        }
        particleMotion=animator;animator.start()
    }

    override fun dispatchDraw(canvas:Canvas) {
        val saved=canvas.save()
        val safe=outlineRect(0f,0f,width.toFloat(),height.toFloat(),density)
        val inset=max(1f,outlineStroke(density)*.5f)
        safe.inset(inset,inset)
        outlinePath(childGoldClip,safe,max(0f,outlineRadius(data,density)-inset))
        canvas.clipPath(childGoldClip)
        try { super.dispatchDraw(canvas);drawReminderParticles(canvas);if(radialOverlay==null)drawRadial(canvas) }
        finally { canvas.restoreToCount(saved) }
    }
    private fun drawRadial(canvas:Canvas){
        if(data.covered||!isShown)return
        radialPlan?.let{PlayerRadialMenu.draw(canvas,it,radialSelected,radialProgress,density,context,data,radialIcons,radialChips)}
    }
    private fun installRadialOverlay(){
        val group=parent as? ViewGroup?:return
        val overlayView=object:View(context){
            private val clip=Path()
            override fun onDraw(c:Canvas){
                val save=c.save()
                val safe=outlineRect(0f,0f,width.toFloat(),height.toFloat(),density)
                val inset=max(1f,outlineStroke(density)*.5f);safe.inset(inset,inset)
                outlinePath(clip,safe,max(0f,outlineRadius(data,density)-inset))
                c.clipPath(clip);drawRadial(c);c.restoreToCount(save)
            }
        }.apply{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        radialOverlayHost=group;radialOverlay=overlayView
        // Overlay drawing is above pull-handle siblings, never a touch target.
        // Do not raise the board itself above its privacy cover or panels.
        group.overlay.add(overlayView);positionRadialOverlay()
    }
    private fun positionRadialOverlay(){
        val view=radialOverlay?:return;val group=radialOverlayHost?:return
        val here=IntArray(2);val there=IntArray(2)
        getLocationOnScreen(here);group.getLocationOnScreen(there)
        val x=here[0]-there[0];val y=here[1]-there[1]
        view.layout(x,y,x+width,y+height);view.invalidate()
    }
    private fun invalidateRadial(){positionRadialOverlay();invalidate()}
    private fun removeRadialOverlay(){
        radialOverlay?.let{radialOverlayHost?.overlay?.remove(it)}
        radialOverlay=null;radialOverlayHost=null
    }

    private fun drawReminderParticles(canvas:Canvas) {
        if(particleSeat !in nodes.indices||data.reduceMotion)return
        val center=parentCenter(particleSeat)
        val t=particleProgress;val base=max(dp(14f).toFloat(),currentTokenSize*.47f)
        particlePaint.style=Paint.Style.FILL;particlePaint.color=MainActivity.GOLD
        particlePaint.alpha=Math.round(190*(1-t))
        for(i in 0 until 10){
            val theta=(i*36+particleSeat*13)*Math.PI/180
            val radius=base+dp((10+(i*7)%9).toFloat())*t
            val px=center[0]+Math.cos(theta).toFloat()*radius
            val py=center[1]+Math.sin(theta).toFloat()*radius
            val dot=dp(if(i%3==0)2.5f else 1.5f)*(1-.35f*t)
            if(i%3==0){
                val star=Path()
                star.moveTo(px,py-dot*1.7f);star.lineTo(px+dot*.7f,py-dot*.15f)
                star.lineTo(px+dot*1.7f,py);star.lineTo(px+dot*.7f,py+dot*.15f)
                star.lineTo(px,py+dot*1.7f);star.lineTo(px-dot*.7f,py+dot*.15f)
                star.lineTo(px-dot*1.7f,py);star.lineTo(px-dot*.7f,py-dot*.15f);star.close()
                canvas.drawPath(star,particlePaint)
            } else canvas.drawCircle(px,py,dot,particlePaint)
        }
        particlePaint.alpha=255
    }

    fun animateShroudForPlayer(index:Int,showing:Boolean) {
        if(index in nodes.indices)(nodes[index].getChildAt(0) as? TokenView)?.animateShroud(showing)
    }

    /** Rebuild the physical seats from authoritative game state. */
    fun reload() {
        finishSeatMotion();finishArrangementRotation();clearRadial();clearAttachmentHover();attachmentPulse?.cancel();particleMotion?.cancel()
        particleSeat=-1;settledParent=-1;settlementPulse=0f
        removeAllViews();nodes.clear();reminderNodes.clear();supports.clear()
        gutterGrip=null;gutterSurface=null;gutterGripGlyph="";gutterOpening=false;gutterClosing=false
        val firstRanks=NightChecklist.badgeRanks(data,true);val otherRanks=NightChecklist.badgeRanks(data,false)
        for((seat,p) in data.players.withIndex()) {
            val node=object:LinearLayout(context){
                override fun dispatchTouchEvent(e:MotionEvent):Boolean {
                    if(e.actionMasked==MotionEvent.ACTION_DOWN&&!seatHit(this,e.x,e.y))return false
                    return super.dispatchTouchEvent(e)
                }
            }
            node.gravity=Gravity.CENTER_HORIZONTAL;node.orientation=LinearLayout.VERTICAL;node.clipChildren=false
            val token=TokenView(context,data,data.displayRole(p),p.alignment,p.dead,p.ghost,if(data.showSeats)seat+1 else -(seat+1))
            token.setNightRanks(firstRanks,otherRanks);token.rotation=p.rotation.toFloat()
            node.addView(token,LinearLayout.LayoutParams(dp(70f),dp(70f)))
            node.addView(makeSeatLabel(p,seat),LinearLayout.LayoutParams(-2,dp(19f)))
            val title=data.role(p.roleId)?.name?:"Unassigned"
            val believed=if(p.perceived!=p.roleId)", believes "+data.displayRole(p)!!.name else ""
            node.contentDescription="Seat ${seat+1}, ${p.name}, $title$believed"+(if(p.dead)", dead" else "")+
                (if(p.dead&&p.ghost)", ghost vote available" else "")
            node.isFocusable=true;node.setOnClickListener{host.select(seat)}
            nodes.add(node);addView(node);bindPlayerDrag(node,seat)
            p.reminders.forEachIndexed{index,rem->addReminder(rem,seat,index)}
        }
        data.orphan.forEachIndexed{index,rem->addReminder(rem,-1,index)}
        for(id in data.fabled){
            val role=data.role(id)?:continue
            val support=Support(context,id,TokenView(context,data,role,"good",false,false,0))
            support.contentDescription="Support token ${role.name}"
            support.isFocusable=true;support.setOnClickListener{host.selectSupport(id)}
            supports.add(support);addView(support);bindSupport(support)
        }
        for(extra in data.unseatedTokens){
            val role=data.role(extra.roleId)?:continue
            val face=TokenView(context,data,role,extra.alignment,false,false,0).apply{
                setUnseatedFace();setNightRanks(firstRanks,otherRanks)
            }
            val token=Support(context,extra.uid,face,extra)
            token.tag="unseated-token-"+extra.uid;token.contentDescription="Unseated token ${role.name}"
            token.isFocusable=true;token.setOnClickListener{host.selectUnseated(extra.uid)}
            supports.add(token);addView(token);bindSupport(token)
        }
        for(i in nodes.indices.sortedBy{data.players[it].z})nodes[i].bringToFront()
        supports.filter{it.unseated!=null}.forEach{it.bringToFront()}
        reminderNodes.forEach{it.bringToFront()}
        mountGutterControls()
        requestLayout();invalidate();host.statusChanged()
    }

    fun goToLatestGutterPage(){requestLayout()}
    private fun mountGutterControls(){
        if(gutterPrefs?.reminderGutterMode()=="off"||gutterPrefs==null)return
        fun control():TextView=TextView(context).apply{
            gravity=Gravity.CENTER;includeFontPadding=false
            setPadding(dp(4f),dp(4f),dp(4f),dp(4f))
            background=android.graphics.drawable.InsetDrawable(GradientDrawable().apply{cornerRadius=dp(9f).toFloat();setColor(MainActivity.PANEL);setStroke(max(1,dp(.7f)),MainActivity.LINE)},dp(7f))
            isClickable=true;isFocusable=true
        }
        gutterSurface=object:View(context){
            override fun onDraw(c:Canvas){val save=c.save();c.translate(-gutter.strip.left,-gutter.strip.top);drawGutter(c);c.restoreToCount(save)}
        }.apply{tag="reminder-gutter-surface";isClickable=true;elevation=dp(2f).toFloat()}.also{addView(it)}
        gutterGrip=control().apply{
            tag="reminder-gutter-grip"
            setOnClickListener{
                val prefs=gutterPrefs?:return@setOnClickListener
                if(gutterClosing)return@setOnClickListener
                finishSeatMotion()
                val wasOpen=prefs.reminderGutterOpen()
                if(gutter.overlay && !data.reduceMotion){
                    if(wasOpen){
                        gutterClosing=true;val slide=gutterOffset()
                        val finish=Runnable {if(gutterClosing){gutterClosing=false;prefs.setReminderGutterOpen(false);requestLayout();invalidate()}}
                        for(v in gutterAnimatedViews())v.animate().translationX(slide[0]).translationY(slide[1]).setDuration(180).withLayer().start()
                        val overlay=gutterSurface
                        if(overlay!=null)overlay.animate().withEndAction(finish).start() else finish.run()
                    }else{gutterOpening=true;prefs.setReminderGutterOpen(true);requestLayout();invalidate()}
                    host.haptic();return@setOnClickListener
                }
                if(!data.reduceMotion){
                    gutterStart.clear()
                    for(v in nodes+supports+reminderNodes)if(v.visibility==VISIBLE){v.animate().cancel();gutterStart[v]=floatArrayOf(v.left+v.translationX,v.top+v.translationY)}
                }
                prefs.setReminderGutterOpen(!wasOpen);host.haptic();requestLayout();invalidate()
            }
        }.also{addView(it)}

    }
    private fun setGutterGlyph(button:TextView,icon:String){
        if(button===gutterGrip){if(gutterGripGlyph==icon)return;gutterGripGlyph=icon}
        IconGlyph.apply(button,icon,MainActivity.GOLD,19,false)
    }
    private fun refreshGutterControls(stored:Int){
        val grip=gutterGrip?:return
        grip.visibility=if(gutter.enabled)VISIBLE else GONE
        gutterSurface?.visibility=if(gutter.enabled&&gutter.overlay&&gutter.open)VISIBLE else GONE
        if(!gutter.enabled)return
        val outward=when(gutter.side){"top"->"up";"left"->"left";"right"->"right";else->"down"}
        val inward=when(gutter.side){"top"->"down";"left"->"right";"right"->"left";else->"up"}
        setGutterGlyph(grip,"chevron-"+if(gutter.open)outward else inward)
        val name=(if(gutter.open)"Hide" else "Show")+" reminder gutter, $stored stored"
        if(grip.contentDescription!=name)grip.contentDescription=name
        grip.measure(MeasureSpec.makeMeasureSpec(max(1,gutter.grip.width().toInt()),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(max(1,gutter.grip.height().toInt()),MeasureSpec.EXACTLY))

    }
    private fun layoutGutterControls(){
        if(!gutter.enabled)return
        gutterSurface?.takeIf{it.visibility==VISIBLE}?.let{v->v.layout(gutter.strip.left.toInt(),gutter.strip.top.toInt(),gutter.strip.right.toInt(),gutter.strip.bottom.toInt());v.elevation=dp(2f).toFloat()}
        gutterGrip?.let{v->v.layout(gutter.grip.left.toInt(),gutter.grip.top.toInt(),gutter.grip.left.toInt()+v.measuredWidth,gutter.grip.top.toInt()+v.measuredHeight);v.elevation=dp(5f).toFloat();if(!gutterClosing&&!gutterOpening){v.translationX=0f;v.translationY=0f}}
        if(gutterOpening){
            gutterOpening=false;val slide=gutterOffset()
            for(v in gutterAnimatedViews()){v.translationX=slide[0];v.translationY=slide[1];v.animate().translationX(0f).translationY(0f).setDuration(180).withLayer().start()}
        }else if(!gutterClosing)gutterSurface?.let{it.translationX=0f;it.translationY=0f}
    }
    private fun gutterOffset():FloatArray {
        val d=if(gutter.horizontal)gutter.strip.height() else gutter.strip.width()
        return when(gutter.side){"left"->floatArrayOf(-d,0f);"right"->floatArrayOf(d,0f);"top"->floatArrayOf(0f,-d);else->floatArrayOf(0f,d)}
    }
    private fun gutterAnimatedViews()=listOfNotNull(gutterSurface,gutterGrip)+reminderNodes.filter{it.owner<0&&it.reminder.inGutter&&it.visibility==VISIBLE}
    private fun drawGutter(canvas:Canvas){
        if(!gutter.enabled)return
        val p=gutterMotionPaint
        p.shader=null;p.style=Paint.Style.FILL;p.color=if(gutter.overlay) MainActivity.PANEL or 0xff000000.toInt() else (MainActivity.PANEL and 0xffffff) or 0xa8000000.toInt()
        val r=dp(9f).toFloat()
        canvas.drawRoundRect(gutter.strip,r,r,p)
        p.style=Paint.Style.STROKE;p.strokeWidth=max(1,dp(.7f)).toFloat();p.color=(MainActivity.GOLD and 0xffffff) or 0x70000000
        canvas.drawRoundRect(gutter.strip,r,r,p)
        val stored=data.orphan.count{it.inGutter}
        if(!gutter.open||stored==0){
            p.style=Paint.Style.FILL;p.textAlign=Paint.Align.CENTER;p.color=MainActivity.MUTED
            p.typeface=AppTypography.body(context,data.bodyFont);p.textSize=dp(12f).toFloat()
            val label=if(gutter.open)"Drop reminders here" else "Reminders · $stored"
            val box=RectF(gutter.inner)
            if(!gutter.horizontal){
                canvas.save();canvas.rotate(-90f,box.centerX(),box.centerY())
            }
            val room=if(gutter.horizontal)box.width() else box.height()
            if(p.measureText(label)>room&&room>0)p.textSize=max(dp(8f).toFloat(),p.textSize*room/p.measureText(label))
            if(room>dp(20f))canvas.drawText(label,box.centerX(),box.centerY()-(p.ascent()+p.descent())/2,p)
            if(!gutter.horizontal)canvas.restore()
        }
        p.style=Paint.Style.FILL
    }

    /** Detach next to the current parent. Keep it clear of the pull attraction
     * radius rather than reusing its former, still-attached position. */
    fun detachReminder(owner:Int,reminder:GrimoireData.Reminder){
        val player=data.players.getOrNull(owner)?:return
        if(reminder !in player.reminders)return
        data.checkpoint();persistCenters()
        val chip=reminderNodes.firstOrNull{it.reminder===reminder}
        if(width>0&&height>0&&owner in nodes.indices&&chip!=null){
            val center=parentCenter(owner);val startX=reminderX(chip);val startY=reminderY(chip)
            val radius=attachmentRadius(chip)+dp(8f)
            val baseAngle=Math.atan2((startY-center[1]).toDouble(),(startX-center[0]).toDouble())
            val increment=max(1,dp(9f));val rings=max(1,(max(width,height)-radius).toInt()/increment)
            var best:FloatArray?=null;var bestScore=Float.POSITIVE_INFINITY
            var fallback:FloatArray?=null;var fallbackScore=-Float.MAX_VALUE
            for(ring in 0..min(14,rings)){
                val dist=radius+ring*increment
                for(i in 0 until 24){
                    val turn=if(i==0)0 else ((i+1)/2)*(if(i%2==0)-1 else 1)
                    val angle=baseAngle+turn*Math.PI/12
                    val candidate=playCenter(center[0]+dist*Math.cos(angle).toFloat(),center[1]+dist*Math.sin(angle).toFloat(),chip.width,chip.height)
                    val px=candidate[0];val py=candidate[1]
                    val parentGap=Math.hypot((px-center[0]).toDouble(),(py-center[1]).toDouble()).toFloat()
                    val overlap=reminderNodes.filter{it!==chip&&it.visibility==VISIBLE}.sumOf{
                        val d=Math.hypot((px-reminderX(it)).toDouble(),(py-reminderY(it)).toDouble())
                        max(0.0,(it.boardVisualSize+chip.boardVisualSize)*.44-d)
                    }.toFloat()
                    val distance=Math.hypot((px-startX).toDouble(),(py-startY).toDouble()).toFloat()
                    val score=distance+overlap*3
                    val fallbackValue=parentGap-overlap-distance*.12f
                    if(fallbackValue>fallbackScore){fallbackScore=fallbackValue;fallback=candidate}
                    if(parentGap>=radius-dp(1f)&&attachmentTarget(chip,px,py)<0&&score<bestScore){bestScore=score;best=candidate}
                }
                if(best!=null&&bestScore<=radius*.9f)break
            }
            val point=best?:fallback?:playCenter(startX,startY,chip.width,chip.height)
            reminder.x=GrimoireData.clamp(point[0]/width);reminder.y=GrimoireData.clamp(point[1]/height)
            player.reminders.remove(reminder);reminder.inGutter=false;data.orphan.add(reminder);data.save();reload()
            if(!data.reduceMotion)post{reminderNodes.firstOrNull{it.reminder===reminder}?.let{v->
                v.translationX=startX-v.left-v.width/2f;v.translationY=startY-v.top-v.height/2f
                v.animate().translationX(0f).translationY(0f).setDuration(220).setInterpolator(DecelerateInterpolator()).start()
            }}
            return
        }
        // A detached board can lack measured geometry during restore; use a
        // deterministic displacement instead of inventing an unrelated spot.
        val x=if(player.x.isFinite())player.x else .5f
        val y=if(player.y.isFinite())player.y else .5f
        reminder.x=GrimoireData.clamp(x+if(x>.5f)-.22f else .22f);reminder.y=y
        reminder.inGutter=false;player.reminders.remove(reminder);data.orphan.add(reminder);data.save();reload()
    }

    private fun makeSeatLabel(p:GrimoireData.Player,seat:Int):TextView {
        val light=data.theme=="light"
        return TextView(context).apply {
            text=if(data.showNames)p.name.ifEmpty{"Player ${seat+1}"} else ""
            setTextColor(if(light)0xff302532.toInt() else 0xfff5f0fa.toInt())
            typeface=AppTypography.bold(context,data.bodyFont)
            background=GradientDrawable().apply{
                cornerRadius=dp(9f).toFloat()
                setColor(if(light)0xeffff9ed.toInt() else 0xee231b30.toInt())
                setStroke(max(1,dp(.8f)),if(light)0xff967442.toInt() else 0xffb39970.toInt())
            }
            visibility=if(data.showNames)VISIBLE else GONE
            setTextSize(TypedValue.COMPLEX_UNIT_PX,11*density*data.uiScale/100f)
            includeFontPadding=false;setSingleLine(true);setHorizontallyScrolling(false)
            setAutoSizeTextTypeUniformWithConfiguration(max(1,dp(8f)),max(dp(8f)+1,Math.round(11*density*data.uiScale/100f)),max(1,dp(.5f)),TypedValue.COMPLEX_UNIT_PX)
            maxLines=1;ellipsize=TextUtils.TruncateAt.END;gravity=Gravity.CENTER
            setPadding(dp(6f),0,dp(6f),0)
        }
    }
    private fun addReminder(rem:GrimoireData.Reminder,owner:Int,index:Int){
        val chip=Chip(context,data,rem,owner,index);reminderNodes.add(chip);addView(chip);bindReminderDrag(chip)
    }
    private class Support(context:Context,val supportId:String,token:View,val unseated:GrimoireData.UnseatedToken?=null):FrameLayout(context){
        init{addView(token,FrameLayout.LayoutParams(-1,-1))}
        override fun dispatchTouchEvent(e:MotionEvent):Boolean{
            if(unseated!=null&&e.actionMasked==MotionEvent.ACTION_DOWN&&kotlin.math.hypot(e.x-width*.5f,e.y-height*.5f)>min(width,height)*.445f)return false
            return super.dispatchTouchEvent(e)
        }
    }

    /**
     * Shared threshold/session state, with one listener instance per token.
     * Subclasses retain their distinct final-drop and cancellation semantics.
     */
    private abstract inner class DragGesture:View.OnTouchListener {
        private var x=0f
        private var y=0f
        private var moving=false
        private var grabX=.5f;private var grabY=.5f
        private val boardLocation=IntArray(2);private var initialBoardX=0;private var initialBoardY=0
        private var initialPointerX=0f;private var initialPointerY=0f
        protected open fun down(v:View) {}
        /** Local touchdown stays beneath the finger; even lift scale pivots there.
         * A resized/translated board is sampled on every event, not just ACTION_DOWN. */
        protected fun dragTo(v:View,dx:Float,dy:Float,full:Boolean=false){
            this@GrimoireBoard.getLocationOnScreen(boardLocation)
            val px=initialPointerX+dx+initialBoardX-boardLocation[0];val py=initialPointerY+dy+initialBoardY-boardLocation[1]
            val cx=px+(.5f-grabX)*v.width;val cy=py+(.5f-grabY)*v.height
            fitDrag(v,cx,cy,full)
        }
        protected abstract fun start(v:View)
        protected abstract fun move(v:View,dx:Float,dy:Float)
        protected abstract fun drop(v:View,dx:Float,dy:Float)
        protected open fun tap(v:View){v.performClick()}
        protected abstract fun cancel(v:View)
        protected open fun intercept(v:View,e:MotionEvent):Boolean=false
        final override fun onTouch(v:View,e:MotionEvent):Boolean {
            if(intercept(v,e))return true
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{x=e.rawX;y=e.rawY;moving=false
                    grabX=(e.x/max(1,v.width)).coerceIn(0f,1f);grabY=(e.y/max(1,v.height)).coerceIn(0f,1f)
                    val actual=floatArrayOf(e.x,e.y);v.matrix.mapPoints(actual);initialPointerX=v.left+actual[0];initialPointerY=v.top+actual[1]
                    this@GrimoireBoard.getLocationOnScreen(boardLocation);initialBoardX=boardLocation[0];initialBoardY=boardLocation[1];down(v)}
                MotionEvent.ACTION_MOVE->{
                    val dx=e.rawX-x;val dy=e.rawY-y
                    if(!moving&&Math.hypot(dx.toDouble(),dy.toDouble())>dp(7f)){finishSeatMotion();moving=true;v.pivotX=grabX*v.width;v.pivotY=grabY*v.height;start(v)}
                    if(moving)move(v,dx,dy)
                }
                MotionEvent.ACTION_UP->{if(moving)drop(v,e.rawX-x,e.rawY-y) else tap(v)}
                MotionEvent.ACTION_CANCEL->{cancel(v);moving=false}
            }
            return true
        }
    }
    private fun normalizedCenter(v:View)=floatArrayOf(
        GrimoireData.clamp((v.left+v.width/2f+v.translationX)/max(1,width)),
        GrimoireData.clamp((v.top+v.height/2f+v.translationY)/max(1,height))
    )
    private fun bindSupport(node:Support){node.setOnTouchListener(SupportDrag(node))}
    private inner class SupportDrag(private val node:Support):RadialDrag() {
        override fun actions()=PlayerRadialMenu.supportActions(context,data,node.unseated?.roleId?:node.supportId)
        override fun commit(action:String){
            if(node.unseated!=null){if(data.unseatedTokens.any{it.uid==node.supportId})host.radialUnseatedAction(node.supportId,action)}
            else if(node.supportId in data.fabled)host.radialSupportAction(node.supportId,action)
        }
        override fun start(v:View){v.bringToFront();host.haptic()}
        override fun move(v:View,dx:Float,dy:Float){dragTo(v,dx,dy)}
        override fun drop(v:View,dx:Float,dy:Float){
            dragTo(v,dx,dy);data.checkpoint()
            val point=normalizedCenter(v)
            if(node.unseated!=null){node.unseated.x=point[0];node.unseated.y=point[1]}else data.supportPositions[node.supportId]=point
            data.save();reload()
        }
        override fun cancel(v:View){resetDrag(v)}
    }

    private fun persistCenters() {
        val w=max(1,width).toFloat();val h=max(1,height).toFloat()
        for(i in nodes.indices){
            val p=data.players[i];val v=nodes[i]
            if(!p.x.isFinite()){p.x=GrimoireData.clamp((v.left+v.width/2f)/w);p.y=GrimoireData.clamp((v.top+v.height/2f)/h)}
        }
        for(ch in reminderNodes)if(!ch.reminder.x.isFinite()&&ch.visibility==VISIBLE&&!(ch.owner<0&&ch.reminder.inGutter&&gutter.enabled)){
            ch.reminder.x=GrimoireData.clamp((ch.left+ch.width/2f)/w)
            ch.reminder.y=GrimoireData.clamp((ch.top+ch.height/2f)/h)
        }
    }
    private fun goldClearance()=outlineInset(density)+outlineStroke(density)+dp(2f)
    private fun fitCenter(c:Float,extent:Int,size:Int):Float{
        val edge=size/2f+goldClearance()
        return if(edge*2>=extent)extent*.5f else max(edge,min(extent-edge,c))
    }
    private fun playCenter(x:Float,y:Float,w:Int,h:Int):FloatArray{
        val box=gutter.play
        return floatArrayOf(box.left+fitCenter(x-box.left,box.width().toInt(),w),box.top+fitCenter(y-box.top,box.height().toInt(),h))
    }
    private fun fitDrag(v:View,cx:Float,cy:Float,full:Boolean=false){
        val x=v.left+v.width/2f;val y=v.top+v.height/2f
        val center=if(full)floatArrayOf(fitCenter(cx,width,v.width),fitCenter(cy,height,v.height))else playCenter(cx,cy,v.width,v.height)
        v.translationX=center[0]-x;v.translationY=center[1]-y
    }
    private fun resetDrag(v:View){
        v.animate().cancel();v.translationX=0f;v.translationY=0f
        v.scaleX=1f;v.scaleY=1f;v.pivotX=v.width*.5f;v.pivotY=v.height*.5f;v.elevation=0f
    }
    private fun cancelHold(){pendingHold?.let{removeCallbacks(it)};pendingHold=null}
    fun dismissRadialMenu(){clearRadial()}
    private fun clearRadial(){cancelHold();radialAnimator?.cancel();radialAnimator=null;radialPlan=null;radialSelected=-1;radialSource=null;radialIcons=emptyList();radialChips=emptyList();removeRadialOverlay();invalidate()}
    private fun openRadial(source:View,centerX:Float,centerY:Float,tokenRadius:Float,actions:List<PlayerRadialMenu.Action>):Boolean {
        if(data.covered||!isShown||source.parent!==this)return false
        (context as? MainActivity)?.let{if(it.currentFolder()!=null||(it.hasActiveSheet()&&!it.adaptiveGrim()))return false}
        getLocationOnScreen(radialLocation)
        val plan=PlayerRadialMenu.plan(width.toFloat(),height.toFloat(),density,centerX,centerY,tokenRadius,actions)?:return false
        radialPlan=plan;radialSelected=-1;radialSource=source;radialIcons=actions.map{if(it.reminder!=null)null else IconGlyph.drawable(context,it.icon,MainActivity.TEXT,18)};radialChips=PlayerRadialMenu.reminderChips(context,data,plan);host.haptic()
        radialProgress=if(data.reduceMotion)1f else 0f
        installRadialOverlay()
        if(!data.reduceMotion)radialAnimator=ValueAnimator.ofFloat(0f,1f).apply{duration=90L+(plan.targets.size-1)*12L;interpolator=android.view.animation.LinearInterpolator();addUpdateListener{radialProgress=it.animatedValue as Float;invalidateRadial()};start()}
        invalidateRadial();return true
    }
    /** Uniform hold/drag arbitration for actual board tokens, never triggering on an unselected lift. */
    private abstract inner class RadialDrag:DragGesture() {
        private var downX=0f;private var downY=0f;private var cancelled=false;private var menuOpened=false;private var radialMoved=false
        protected abstract fun actions():List<PlayerRadialMenu.Action>
        protected open fun center(v:View)=floatArrayOf(v.left+v.translationX+v.width*.5f,v.top+v.translationY+v.height*.5f)
        protected open fun tokenRadius(v:View)=max(v.width,v.height)*.5f
        protected abstract fun commit(action:String)
        override fun intercept(v:View,e:MotionEvent):Boolean{
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{clearRadial();cancelled=false;menuOpened=false;radialMoved=false;downX=e.rawX;downY=e.rawY
                    if(PlayerRadialMenu.enabled(context)){
                        val hold=Runnable{pendingHold=null;if(!cancelled&&v.isAttachedToWindow){val point=center(v);menuOpened=openRadial(v,point[0],point[1],tokenRadius(v),actions());if(menuOpened){v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(true)}}}
                        pendingHold=hold;postDelayed(hold,PlayerRadialMenu.holdDelay(context))
                    };return false}
                MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL->{cancelled=true;clearRadial();cancel(v);return true}
                MotionEvent.ACTION_MOVE->{
                    if(cancelled)return true
                    if(menuOpened){
                        if(kotlin.math.hypot(e.rawX-downX,e.rawY-downY)>dp(7f))radialMoved=true
                        val plan=radialPlan?:return true;getLocationOnScreen(radialLocation)
                        val hit=if(kotlin.math.hypot(e.rawX-downX,e.rawY-downY)>dp(12f))plan.direction(e.rawX-radialLocation[0],e.rawY-radialLocation[1])else -1
                        if(hit!=radialSelected){radialSelected=hit;if(hit>=0)host.haptic();invalidateRadial()};return true
                    }
                    if(kotlin.math.hypot(e.rawX-downX,e.rawY-downY)>dp(7f))cancelHold()
                }
                MotionEvent.ACTION_UP->{cancelHold();if(cancelled)return true
                    if(menuOpened){
                        val plan=radialPlan;getLocationOnScreen(radialLocation)
                        val hit=plan?.direction(e.rawX-radialLocation[0],e.rawY-radialLocation[1])?:-1
                        val action=if(hit>=0&&hit==radialSelected)plan?.targets?.getOrNull(hit)?.action?.key else null
                        val valid=radialSource===v&&v.parent===this@GrimoireBoard&&!data.covered
                        // Fast radial timing can be shorter than an ordinary tap.
                        // A brief stationary release remains a tap; moving towards
                        // a target or holding longer retains the radial semantics.
                        val quickTap=!radialMoved&&e.eventTime-e.downTime<180L&&kotlin.math.hypot(e.rawX-downX,e.rawY-downY)<=dp(7f)
                        clearRadial();v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(false)
                        if(valid){if(action!=null)commit(action)else if(quickTap)tap(v)}
                        return true
                    }
                }
            };return false
        }
    }
    private fun bindPlayerDrag(node:View,index:Int){node.setOnTouchListener(PlayerDrag(index))}
    private inner class PlayerDrag(private val index:Int):RadialDrag() {
        override fun actions()=data.players.getOrNull(index)?.let{PlayerRadialMenu.actions(context,data,it)}?:emptyList()
        override fun center(v:View)=parentCenter(index)
        override fun tokenRadius(v:View):Float {val face=(v as ViewGroup).getChildAt(0);return max(face.width,face.height)*.56f}
        override fun commit(action:String){if(index in data.players.indices)host.radialAction(index,action)}
        override fun down(v:View){v.isPressed=true}
        override fun start(v:View){cancelHold();
            v.bringToFront();v.elevation=dp(14f).toFloat()
            if(!data.reduceMotion)v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(100).start()
            host.haptic()
        }
        override fun move(v:View,dx:Float,dy:Float){
            dragTo(v,dx,dy)
            for(ch in reminderNodes)if(ch.owner==index){ch.bringToFront();ch.translationX=v.translationX;ch.translationY=v.translationY}
        }
        override fun drop(v:View,dx:Float,dy:Float){
            move(v,dx,dy);data.checkpoint();persistCenters()
            val oldOrder=data.players.map{it.uid}
            val motion=captureSeatMotion()
            val p=data.players[index];val fromX=p.x;val fromY=p.y
            val center=normalizedCenter(v);val face=parentCenter(index)
            // Dropping squarely on another face is a deliberate physical seat swap.
            var target=-1;var distance=Float.POSITIVE_INFINITY
            for(i in nodes.indices)if(i!=index){
                val other=parentCenter(i);val gap=kotlin.math.hypot(face[0]-other[0],face[1]-other[1])
                if(gap<distance&&gap<=max(dp(20f).toFloat(),currentTokenSize*.43f)){target=i;distance=gap}
            }
            if(target>=0){
                val other=data.players[target];val toX=other.x;val toY=other.y
                moveSeatPosition(p,toX,toY);moveSeatPosition(other,fromX,fromY)
                java.util.Collections.swap(data.players,index,target)
            }else{
                moveSeatPosition(p,center[0],center[1])
                // Free relocation can cross multiple visual seats without
                // landing directly on one. Infer the new order relative to
                // the same automatic seat-one anchor, retaining free positions.
                reorderVisualSeats()
            }
            val changed=oldOrder!=data.players.map{it.uid}
            data.raise(p);data.save();resetDrag(v);reloadWithSeatMotion(if(changed)motion else null);host.haptic();v.isPressed=false
            if(changed)(context as? MainActivity)?.toast("Seat Order Updated")
        }
        override fun tap(v:View){v.performClick();v.isPressed=false}
        override fun cancel(v:View){
            resetDrag(v)
            for(ch in reminderNodes){ch.translationX=0f;ch.translationY=0f}
            v.isPressed=false
        }
    }

    private fun moveSeatPosition(p:GrimoireData.Player,x:Float,y:Float){
        val dx=x-p.x;val dy=y-p.y
        p.x=x;p.y=y
        for(r in p.reminders)if(r.x.isFinite()&&r.y.isFinite()){
            r.x=GrimoireData.clamp(r.x+dx);r.y=GrimoireData.clamp(r.y+dy)
        }
    }
    private fun reorderVisualSeats(){
        val n=data.players.size
        if(n<2||width<=0||height<=0)return
        val playW=max(1,gutter.play.width().toInt());val playH=max(1,gutter.play.height().toInt())
        val canonical=TableLayout()
        canonical.measureBoardCustomized(playW,playH,goldClearance(),density,n,data.arrangeMode,data.tokenSize,data.showNames,false,0,
            data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing)
        // Use actual canonical path, including the snake column layout and
        // the grid fallback. Rank points by their nearest path segment; ties
        // keep prior list order so tiny adjustments cannot reshuffle seats.
        val start=Math.floorMod(data.arrangeFirst,n)-.5f
        fun rank(p:GrimoireData.Player):Float{
            val x=p.x*width-gutter.play.left;val y=p.y*height-gutter.play.top
            var best=Float.POSITIVE_INFINITY;var position=0f
            for(i in 0 until n){
                val j=(i+1)%n;val ax=canonical.x(i);val ay=canonical.y(i)
                val dx=canonical.x(j)-ax;val dy=canonical.y(j)-ay
                val len=dx*dx+dy*dy
                if(len<.01f)continue
                val t=(((x-ax)*dx+(y-ay)*dy)/len).coerceIn(0f,1f)
                val gap=(x-ax-dx*t)*(x-ax-dx*t)+(y-ay-dy*t)*(y-ay-dy*t)
                if(gap<best){best=gap;position=i+t}
            }
            return ((position-start)%n+n)%n
        }
        val ordered=data.players.withIndex().sortedWith(compareBy<IndexedValue<GrimoireData.Player>>{rank(it.value)}.thenBy{it.index}).map{it.value}
        if(ordered!=data.players){data.players.clear();data.players.addAll(ordered)}
    }

    private fun seatHit(seat:LinearLayout,x:Float,y:Float):Boolean{
        val face=seat.getChildAt(0);val cx=face.left+face.width/2f;val cy=face.top+face.height/2f
        val radius=max(dp(24f).toFloat(),face.width*.54f)
        if(Math.hypot((x-cx).toDouble(),(y-cy).toDouble())<=radius)return true
        val tag=seat.getChildAt(1)
        return tag.visibility==VISIBLE&&x>=tag.left&&x<=tag.right&&y>=tag.top&&y<=tag.bottom
    }
    fun attachmentRadius(reminder:Chip):Float{
        val tokenRadius=.445f*max(1,currentTokenSize);val reminderRadius=.44f*max(1,reminder.boardVisualSize)
        return max(dp(24f).toFloat(),tokenRadius*1.45f+reminderRadius)
    }
    private fun parentCenter(seat:Int):FloatArray {
        val node=nodes[seat];val token=node.getChildAt(0)
        return floatArrayOf(node.left+node.translationX+token.left+token.width/2f,node.top+node.translationY+token.top+token.height/2f)
    }
    /** Public geometry only, detached, never contains private role state. */
    fun publicSeatCenters():Array<FloatArray>{
        val w=width;val h=height
        if(w<=0||h<=0||!isLaidOut||nodes.size!=data.players.size)return emptyArray()
        val result=Array(nodes.size){FloatArray(2)}
        for(i in nodes.indices){
            val node=nodes[i]
            if(!node.isLaidOut||node.width<=0||node.height<=0||node.getChildAt(0).width<=0)return emptyArray()
            val center=parentCenter(i)
            result[i][0]=GrimoireData.clamp(center[0]/w);result[i][1]=GrimoireData.clamp(center[1]/h)
        }
        return result
    }
    /** Reflow clockwise after roster mutation, preserving attached reminder offsets and loose tokens. */
    internal fun reflowRoster(change:()->Unit){
        val motion=captureSeatMotion()
        val oldOrder=data.players.map{it.uid}
        val measured=isLaidOut&&width>0&&height>0&&nodes.size==data.players.size
        val previous=if(measured)data.players.mapIndexed{i,p->p.uid to parentCenter(i)}.toMap()else emptyMap()
        val offsets=if(measured)reminderNodes.filter{it.owner in data.players.indices&&it.reminder.x.isFinite()&&it.reminder.y.isFinite()}.associate{ch->
            val center=previous[data.players[ch.owner].uid]!!
            ch.reminder to floatArrayOf(ch.left+ch.translationX+ch.width*.5f-center[0],ch.top+ch.translationY+ch.height*.5f-center[1])
        }else emptyMap()
        data.checkpoint();change()
        for(p in data.players){p.x=Float.NaN;p.y=Float.NaN}
        if(measured){
            val newTable=TableLayout();val playW=max(1,gutter.play.width().toInt());val playH=max(1,gutter.play.height().toInt())
            newTable.measureBoardCustomized(playW,playH,goldClearance(),density,data.players.size,data.arrangeMode,data.tokenSize,data.showNames,gutterPrefs?.automaticTokenScale()==true,
                data.arrangeFirst,data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing)
            val ratio=newTable.face().toFloat()/max(1,currentTokenSize)
            val visual=max(1,Math.round(newTable.face()*(.89f/.88f)*(25.5f/44.5f)))
            val chipSize=min(max(1,min(playW,playH)-dp(8f)),max(dp(48f),visual))
            for((i,p) in data.players.withIndex()){
                val x=newTable.x(i)+gutter.play.left;val y=newTable.y(i)+gutter.play.top-(newTable.seatHeight()-newTable.face())*.5f
                for(rem in p.reminders)offsets[rem]?.let{d->
                    val fit=playCenter(x+d[0]*ratio,y+d[1]*ratio,chipSize,chipSize)
                    rem.x=GrimoireData.clamp(fit[0]/width);rem.y=GrimoireData.clamp(fit[1]/height)
                }
            }
        }else for(p in data.players)for(rem in p.reminders){rem.x=Float.NaN;rem.y=Float.NaN}
        val reordered=oldOrder.size==data.players.size&&oldOrder!=data.players.map{it.uid}
        data.save();reloadWithSeatMotion(if(reordered)motion else null)
    }
    fun attachmentTarget(reminder:Chip,x:Float,y:Float):Int{
        var best=-1;var bestDistance=Float.MAX_VALUE;val radius=attachmentRadius(reminder)
        for(i in nodes.indices){
            val center=parentCenter(i)
            val distance=Math.hypot((x-center[0]).toDouble(),(y-center[1]).toDouble()).toFloat()
            if(distance<=radius&&distance<bestDistance){best=i;bestDistance=distance}
        }
        return best
    }
    private fun reminderX(v:View)=v.left+v.width/2f+v.translationX
    private fun reminderY(v:View)=v.top+v.height/2f+v.translationY
    private fun updateReminderHover(c:Chip,v:View){
        hoverRadius=attachmentRadius(c)
        hoverParent=if(gutter.contains(reminderX(v),reminderY(v))) -1 else attachmentTarget(c,reminderX(v),reminderY(v));invalidate()
    }
    private fun clearAttachmentHover(){hoverParent=-1;hoverRadius=0f;invalidate()}
    private fun attachmentFeedback(rem:GrimoireData.Reminder,dest:Int,radius:Float){
        if(dest<0||data.reduceMotion)return
        attachmentPulse?.cancel();settledParent=dest;settledRadius=radius;settlementPulse=1f
        val animator=ValueAnimator.ofFloat(1f,0f).apply{
            duration=300;addUpdateListener{settlementPulse=it.animatedValue as Float;invalidate()}
            addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){settledParent=-1;settlementPulse=0f;invalidate()}})
        }
        attachmentPulse=animator;animator.start()
        post{
            for(chip in reminderNodes)if(chip.reminder===rem&&chip.owner==dest){
                chip.scaleX=.90f;chip.scaleY=.90f;chip.elevation=dp(8f).toFloat()
                chip.animate().scaleX(1.08f).scaleY(1.08f).setDuration(95).withEndAction{
                    chip.animate().scaleX(1f).scaleY(1f).translationZ(0f).setDuration(150).withEndAction{chip.elevation=if(gutter.overlay)dp(3f).toFloat()else 0f}.start()
                }.start();break
            }
        }
    }
    private fun bindReminderDrag(c:Chip){
        c.setOnClickListener{host.selectReminder(c.owner,c.index)}
        c.setOnTouchListener(ReminderDrag(c))
    }
    private inner class ReminderDrag(private val c:Chip):RadialDrag() {
        override fun actions()=PlayerRadialMenu.reminderActions(context,data,c.owner,c.reminder)
        override fun tokenRadius(v:View)=max(1,c.boardVisualSize)*.5f
        override fun commit(action:String){
            val list=if(c.owner<0)data.orphan else data.players.getOrNull(c.owner)?.reminders?:return
            if(list.getOrNull(c.index)===c.reminder)host.radialReminderAction(c.owner,c.index,action)
        }
        override fun down(v:View){
            v.animate().cancel();v.scaleX=1f;v.scaleY=1f;v.elevation=if(gutter.overlay&&c.owner<0&&c.reminder.inGutter)dp(3f).toFloat()else 0f;clearAttachmentHover()
        }
        override fun start(v:View){v.bringToFront();v.elevation=dp(16f).toFloat();host.haptic()}
        override fun move(v:View,dx:Float,dy:Float){dragTo(v,dx,dy,true);updateReminderHover(c,v)}
        override fun drop(v:View,dx:Float,dy:Float){
            move(v,dx,dy)
            val dest=hoverParent;val radius=hoverRadius;val dropX=reminderX(v);val dropY=reminderY(v)
            val stored=gutter.contains(dropX,dropY)
            clearAttachmentHover();data.checkpoint();persistCenters();val rem=c.reminder
            val center=if(stored)floatArrayOf(dropX,dropY) else playCenter(dropX,dropY,v.width,v.height)
            rem.x=GrimoireData.clamp(center[0]/max(1,width));rem.y=GrimoireData.clamp(center[1]/max(1,height));rem.inGutter=stored
            if(stored){val fraction=gutter.fractions(dropX,dropY,v.width);rem.gutterX=fraction[0];rem.gutterY=fraction[1]}else{rem.gutterX=Float.NaN;rem.gutterY=Float.NaN}
            if(dest!=c.owner){
                val from=if(c.owner<0)data.orphan else data.players[c.owner].reminders
                val to=if(dest<0)data.orphan else data.players[dest].reminders
                from.remove(rem);to.add(rem)
            }
            data.save()
            reload()
            if(stored&&!data.reduceMotion)post{reminderNodes.firstOrNull{it.reminder===rem&&it.visibility==VISIBLE}?.let{chip->
                chip.translationX=dropX-chip.left-chip.width/2f;chip.translationY=dropY-chip.top-chip.height/2f
                chip.elevation=dp(8f).toFloat();chip.animate().translationX(0f).translationY(0f).setDuration(220).setInterpolator(DecelerateInterpolator()).withEndAction{chip.elevation=if(gutter.overlay)dp(3f).toFloat()else 0f}.start()
            }}
            if(dest>=0){attachmentFeedback(rem,dest,radius);if(dest!=c.owner)burstForPlayer(dest)}
            host.haptic()
        }
        override fun tap(v:View){clearAttachmentHover();v.performClick()}
        override fun cancel(v:View){resetDrag(v);clearAttachmentHover()}
    }
    override fun onDetachedFromWindow(){
        finishSeatMotion();finishArrangementRotation();clearRadial();attachmentPulse?.cancel();particleMotion?.cancel();particleSeat=-1;super.onDetachedFromWindow()
    }
    private fun drawAttachmentHalo(canvas:Canvas,seat:Int,radius:Float,strength:Float){
        if(seat !in nodes.indices||radius<=0||strength<=0)return
        val center=parentCenter(seat);val x=center[0];val y=center[1];val tint=MainActivity.GOLD and 0xffffff
        attachmentPaint.style=Paint.Style.FILL
        attachmentPaint.shader=RadialGradient(x,y,radius,intArrayOf((23*strength).toInt().shl(24) or tint,(30*strength).toInt().shl(24) or tint,tint),floatArrayOf(0f,.78f,1f),Shader.TileMode.CLAMP)
        canvas.drawCircle(x,y,radius,attachmentPaint);attachmentPaint.shader=null
        attachmentPaint.style=Paint.Style.STROKE;attachmentPaint.strokeWidth=dp(1.2f).toFloat()
        attachmentPaint.color=(100*strength).toInt().shl(24) or tint
        canvas.drawCircle(x,y,radius*.97f,attachmentPaint);attachmentPaint.style=Paint.Style.FILL
    }
    override fun dispatchTouchEvent(e:MotionEvent):Boolean{
        if(e.actionMasked==MotionEvent.ACTION_DOWN&&arrangementAnimating)return true
        if(e.actionMasked==MotionEvent.ACTION_DOWN){
            val x=e.x;val y=e.y;var closest:Chip?=null;var best=Float.MAX_VALUE
            for(ch in reminderNodes){
                if(ch.visibility!=VISIBLE)continue
                val distance=Math.hypot((x-(ch.left+ch.width/2f)).toDouble(),(y-(ch.top+ch.height/2f)).toDouble()).toFloat()
                val radius=ch.boardVisualSize*.44f
                if(distance<=radius&&distance<best){best=distance;closest=ch}
            }
            closest?.bringToFront()
        }
        return super.dispatchTouchEvent(e)
    }
    fun reminderTouch(candidate:Chip,x:Float,y:Float):Boolean{
        val cx=candidate.left+candidate.width/2f;val cy=candidate.top+candidate.height/2f
        val distance=Math.hypot((x-cx).toDouble(),(y-cy).toDouble()).toFloat()
        if(distance<=candidate.boardVisualSize*.44f)return true
        for(ch in reminderNodes)if(ch!==candidate&&ch.visibility==VISIBLE){
            val other=Math.hypot((x-(ch.left+ch.width/2f)).toDouble(),(y-(ch.top+ch.height/2f)).toDouble()).toFloat()
            if(other<=ch.boardVisualSize*.44f||other<distance&&x>=ch.left&&x<=ch.right&&y>=ch.top&&y<=ch.bottom)return false
        }
        for(v in nodes)if(x>=v.left&&x<=v.right&&y>=v.top&&y<=v.bottom)return false
        for(v in supports)if(x>=v.left&&x<=v.right&&y>=v.top&&y<=v.bottom)return false
        return true
    }
    private var tokenScaleObserver:Runnable?=null
    fun watchTokenScale(observer:Runnable?){tokenScaleObserver=observer}
    fun suggestedTokenScale():Int=table.suggestedPercent()
    fun actualTokenDiameterPx():Int=table.face()
    override fun onMeasure(ws:Int,hs:Int){
        val w=MeasureSpec.getSize(ws);val h=MeasureSpec.getSize(hs)
        setMeasuredDimension(w,h)
        val host=context as? MainActivity
        val auto=host?.uiPersonalization?.automaticTokenScale()?:false
        val mode=gutterPrefs?.reminderGutterMode()?:"off";val side=gutterPrefs?.reminderGutterSide()?:"auto";val open=gutterPrefs?.reminderGutterOpen()==true
        if(w!=gutterW||h!=gutterH||mode!=gutterMode||side!=gutterSide||open!=gutterOpen){
            gutter=ReminderGutterLayout.resolve(w,h,density,mode,side,open);gutterW=w;gutterH=h;gutterMode=mode;gutterSide=side;gutterOpen=open
        }
        val playW=max(1,gutter.play.width().toInt());val playH=max(1,gutter.play.height().toInt())
        val oldSuggested=table.suggestedPercent();val oldEffective=table.effectivePercent()
        table.measureBoardCustomized(playW,playH,goldClearance(),density,nodes.size,data.arrangeMode,data.tokenSize,data.showNames,auto,
            data.arrangeFirst,data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing)
        if(auto&&nodes.isNotEmpty())data.tokenSize=table.effectivePercent()
        if(oldSuggested!=table.suggestedPercent()||oldEffective!=table.effectivePercent()){
            val listener=tokenScaleObserver
            if(listener!=null)post{if(tokenScaleObserver===listener)listener.run()}
        }
        val size=table.face();currentTokenSize=size
        for(i in nodes.indices){
            val player=data.players[i]
            val px=if(player.x.isFinite())GrimoireData.clamp((player.x*w-gutter.play.left)/playW) else Float.NaN
            val py=if(player.y.isFinite())GrimoireData.clamp((player.y*h-gutter.play.top)/playH) else Float.NaN
            table.pin(i,px,py)
            val node=nodes[i];val params=node.getChildAt(0).layoutParams
            params.width=size;params.height=size
            val label=node.getChildAt(1) as TextView
            val labelSize=(11f*density*data.uiScale/100f*(size/(88f*density))).coerceIn(dp(7f).toFloat(),dp(14f).toFloat()).toInt()
            val labelWidth=min(table.seatWidth(),max(dp(36f),Math.round(size*1.15f)))
            if(label.maxWidth!=labelWidth)label.maxWidth=labelWidth
            if(label.tag!=labelSize){
                label.tag=labelSize
                label.setAutoSizeTextTypeUniformWithConfiguration(dp(7f),max(dp(7f)+1,labelSize),max(1,dp(.5f)),TypedValue.COMPLEX_UNIT_PX)
            }
            node.measure(MeasureSpec.makeMeasureSpec(table.seatWidth(),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(table.seatHeight(),MeasureSpec.EXACTLY))
        }
        for(support in supports){
            val z=if(support.unseated!=null)max(1,min(size,min(playW,playH))) else max(dp(44f),min(dp(70f),size))
            support.measure(MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY))
        }
        val stored=reminderNodes.filter{it.owner<0&&it.reminder.inGutter}
        val visual=max(1,Math.round(size*(.89f/.88f)*(25.5f/44.5f)))
        gutterChipSize=if(gutter.enabled&&gutter.open)max(1,min(max(dp(48f),visual),min(gutter.cross(),gutter.length()).toInt()))else 1
        for(ch in reminderNodes){
            // Physical diameter ratio: 25.5 mm / 44.5 mm at every zoom.
            val inStrip=gutter.enabled&&ch.owner<0&&ch.reminder.inGutter
            val inPage=inStrip&&gutter.open
            ch.visibility=if(inStrip&&!inPage)GONE else VISIBLE
            if(inPage&&gutter.overlay&&ch.elevation<dp(16f))ch.elevation=dp(3f).toFloat()
            val z=if(inStrip)gutterChipSize else min(max(1,min(playW,playH)-dp(8f)),max(dp(48f),visual))
            ch.boardVisualSize=min(z,visual);ch.measure(MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(z,MeasureSpec.EXACTLY))
        }
        gutterSurface?.measure(MeasureSpec.makeMeasureSpec(max(1,gutter.strip.width().toInt()),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(max(1,gutter.strip.height().toInt()),MeasureSpec.EXACTLY))
        refreshGutterControls(stored.size)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        for(i in nodes.indices){
            val v=nodes[i];val x=(table.x(i)+gutter.play.left).toInt()-v.measuredWidth/2;val y=(table.y(i)+gutter.play.top).toInt()-v.measuredHeight/2
            v.layout(x,y,x+v.measuredWidth,y+v.measuredHeight)
        }
        for(i in supports.indices){
            val v=supports[i];val z=v.measuredWidth;val extra=v.unseated
            if(extra!=null){
                val point=if(extra.x.isFinite()&&extra.y.isFinite())floatArrayOf(extra.x*width,extra.y*height)
                    else looseCenter(z,supports.take(i)+reminderNodes.filter{it.owner<0&&it.reminder.x.isFinite()&&it.visibility==VISIBLE})
                layoutCentered(v,z,point[0],point[1])
            }else{
                val pos=data.supportPositions[v.supportId]
                val point=if(pos!=null)floatArrayOf(pos[0]*width,pos[1]*height)
                    else looseCenter(z,supports.take(i)+reminderNodes.filter{it.owner<0&&it.reminder.x.isFinite()&&it.visibility==VISIBLE})
                layoutCentered(v,z,point[0],point[1])
            }
        }
        var gutterIndex=0
        val positioned=ArrayList<View>(supports)
        for(ch in reminderNodes){
            val z=ch.measuredWidth;val x:Float;val y:Float
            if(gutter.enabled&&ch.owner<0&&ch.reminder.inGutter){
                val index=gutterIndex++
                if(ch.visibility!=VISIBLE)continue
                val center=gutter.storedCenter(ch.reminder.gutterX,ch.reminder.gutterY,index,z,dp(4f))
                ch.layout((center[0]-z/2f).toInt(),(center[1]-z/2f).toInt(),(center[0]+z/2f).toInt(),(center[1]+z/2f).toInt())
                continue
            }
            if(ch.reminder.x.isFinite()&&ch.reminder.y.isFinite()){
                x=ch.reminder.x*width;y=ch.reminder.y*height
            } else if(ch.owner>=0){
                val v=nodes[ch.owner];val angle=Math.toRadians((-50+ch.index*58).toDouble());val rad=max(z*.80f,v.width*.47f)
                x=v.left+v.width/2f+rad*Math.cos(angle).toFloat();y=v.top+v.height/2f+rad*Math.sin(angle).toFloat()
            } else {
                val point=looseCenter(z,positioned)
                x=point[0];y=point[1]
            }
            layoutCentered(ch,z,x,y);positioned.add(ch)
        }
        layoutGutterControls()
        if(gutterStart.isNotEmpty()){
            for((view,old) in gutterStart){
                if(view.parent===this&&view.visibility==VISIBLE){
                    view.translationX=old[0]-view.left;view.translationY=old[1]-view.top
                    view.animate().translationX(0f).translationY(0f).setDuration(200).setInterpolator(DecelerateInterpolator()).start()
                }
            };gutterStart.clear()
        }
        startSeatMotion()
        arrangementLayoutFirst=if(nodes.isEmpty())0 else Math.floorMod(data.arrangeFirst,nodes.size)
        if(arrangementAnimating&&!arrangementFade){
            if(arrangementScrubbing)arrangementPolar=data.arrangeMode!="columns"&&isPolarArrangement()
            applyArrangementPhase()
        }
    }
    /** Choose the nearest unobstructed point to the board centre. If the board
     * is packed, maximize separation; the Storyteller may still move it freely. */
    private fun looseCenter(size:Int,prior:List<View>):FloatArray{
        val cx=gutter.play.centerX();val cy=gutter.play.centerY();val step=max(dp(12f),size/2)
        val obstructions=nodes+prior.filter{it.width>0&&it.height>0&&it.visibility==VISIBLE}
        var best=playCenter(cx,cy,size,size);var bestScore=Float.NEGATIVE_INFINITY
        val rings=max(1,Math.ceil(kotlin.math.hypot(gutter.play.width(),gutter.play.height()).toDouble()/step*.5).toInt())
        for(ring in 0..rings){
            val samples=if(ring==0)1 else max(8,ring*8)
            for(i in 0 until samples){
                val angle=2*Math.PI*i/samples
                val point=playCenter(cx+ring*step*Math.cos(angle).toFloat(),cy+ring*step*Math.sin(angle).toFloat(),size,size)
                val clearance=obstructions.minOfOrNull{v->
                    kotlin.math.hypot(point[0]-v.left-v.translationX-v.width*.5f,point[1]-v.top-v.translationY-v.height*.5f)-(min(v.width,v.height)+size)*.47f
                }?:size.toFloat()
                val score=min(clearance,dp(8f).toFloat())*8f-kotlin.math.hypot(point[0]-cx,point[1]-cy)*.10f
                if(score>bestScore){bestScore=score;best=point}
                if(clearance>=dp(8f))return point
            }
        }
        return best
    }
    fun newUnseatedPosition():FloatArray?{
        if(width<=0||height<=0||currentTokenSize<=0)return null
        val pos=looseCenter(currentTokenSize,supports+reminderNodes.filter{it.visibility==VISIBLE})
        return floatArrayOf(GrimoireData.clamp(pos[0]/width),GrimoireData.clamp(pos[1]/height))
    }
    private fun layoutCentered(view:View,size:Int,x:Float,y:Float){
        val center=playCenter(x,y,size,size);val left=(center[0]-size/2f).toInt();val top=(center[1]-size/2f).toInt()
        view.layout(left,top,left+size,top+size)
    }
    override fun onDraw(c:Canvas){
        val w=width.toFloat();val h=height.toFloat();if(w<1||h<1)return
        val light=data.theme=="light";val midnight=data.theme=="midnight"
        val gold=outlineRect(0f,0f,w,h,density);val radius=outlineRadius(data,density);val saved=c.save()
        outlinePath(boardInteriorClip,gold,radius);c.clipPath(boardInteriorClip)
        paint.color=if(light)0xffeee8da.toInt() else if(midnight)0xff000000.toInt() else 0xff201727.toInt()
        c.drawRoundRect(gold,radius,radius,paint)
        if(!midnight&&data.surfaceTexture=="grain"&&data.textureIntensity>0){
            val felt=data.image(if(light)"token/background-img.webp" else "token/background-img2.webp")
            paint.shader=BitmapShader(felt?:grain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
            paint.alpha=AppearanceDesign.alpha(if(light)225 else 190,data.textureIntensity)
            c.drawRoundRect(gold,radius,radius,paint);paint.alpha=255;paint.shader=null
            paint.color=if(light)0x1cd8caba else 0x241c0f2a;c.drawRoundRect(gold,radius,radius,paint)
        }
        if(!midnight)(context as? MainActivity)?.textureRound(c,gold,radius,if(light)0xffeee8da.toInt() else 0xff201727.toInt())
        if(!gutter.overlay)drawGutter(c)
        c.restoreToCount(saved);drawOutline(c,paint,gold,radius,density,MainActivity.GOLD)
        val haloClip=c.save();c.clipPath(boardInteriorClip)
        if(settledParent>=0)drawAttachmentHalo(c,settledParent,settledRadius,settlementPulse*.8f)
        if(hoverParent>=0)drawAttachmentHalo(c,hoverParent,hoverRadius,1f)
        c.restoreToCount(haloClip)
        if(nodes.isEmpty()&&data.unseatedTokens.isEmpty()){
            paint.textAlign=Paint.Align.CENTER;paint.color=if(light)0xff574d60.toInt() else 0xffb8aacb.toInt()
            paint.textSize=dp(15f).toFloat();c.drawText("Your grimoire is empty",w/2,h/2,paint)
            paint.textSize=dp(12f).toFloat();c.drawText("Add players or prepare a bag",w/2,h/2+dp(20f),paint)
        }
    }

    companion object {
        @JvmStatic fun outlineInset(density:Float)=Math.round(5*density)
        @JvmStatic fun outlineStroke(density:Float)=max(1,Math.round(density))
        @JvmStatic fun outlineRadius(data:GrimoireData?,density:Float):Float {
            return Math.round(CornerStyles.cardRadius(data?.cornerStyle,12f*density)).toFloat()
        }
        @JvmStatic fun outlineRect(left:Float,top:Float,right:Float,bottom:Float,density:Float):RectF{
            val inset=outlineInset(density);return RectF(left+inset,top+inset,right-inset,bottom-inset)
        }
        @JvmStatic fun outlinePath(target:Path,rect:RectF,radius:Float){target.reset();target.addRoundRect(rect,radius,radius,Path.Direction.CW)}
        @JvmStatic fun drawOutline(canvas:Canvas,paint:Paint,rect:RectF,radius:Float,density:Float,color:Int){
            paint.shader=null;paint.colorFilter=null;paint.style=Paint.Style.STROKE
            paint.strokeWidth=outlineStroke(density).toFloat();paint.color=color
            canvas.drawRoundRect(rect,radius,radius,paint);paint.style=Paint.Style.FILL
        }
        @JvmStatic fun physicalReminderPx(m:DisplayMetrics):Int {
            val x=m.xdpi;val y=m.ydpi;val stable=DisplayMetrics.DENSITY_DEVICE_STABLE.toFloat()
            val reference=if(stable in 80f..1000f)stable else if(m.densityDpi in 80..1000)m.densityDpi.toFloat() else 160f
            val valid=x.isFinite()&&y.isFinite()&&x in 80f..1000f&&y in 80f..1000f&&max(x,y)/min(x,y)<1.35f&&x/reference in .5f..3f
            val ppi=if(valid)max(x,y) else reference
            return Math.ceil((ppi*.5f/.88f).toDouble()).toInt()
        }
    }

    /** Physical character token reused by board, setup, draw and player reveal. */
    class TokenView(
        c:Context,private val data:GrimoireData,private val role:GrimoireData.Role?,
        private val alignment:String,private val dead:Boolean,private val ghost:Boolean,private val seat:Int
    ):View(c){
        private var firstRanks:Map<String,Int>?=null
        private var otherRanks:Map<String,Int>?=null
        private var unseatedFace=false
        internal fun setUnseatedFace(){unseatedFace=true}
        internal fun setNightRanks(first:Map<String,Int>,other:Map<String,Int>){firstRanks=first;otherRanks=other}
        private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val gothic=AppTypography.token(c)
        private var ownShadow=true
        private var shroudProgress=if(dead)1f else 0f
        private var shroudMotion:ValueAnimator?=null
        private var abilityExpansion=0f
        private var abilityMotion:ValueAnimator?=null
        private var abilityLayout:StaticLayout?=null
        private var abilityPaint:TextPaint?=null
        private var abilityLayoutRadius=-1f

        init {
            RoleArtwork.watch(this,data,role)
            setLayerType(LAYER_TYPE_SOFTWARE,null)
            contentDescription=role?.name?:"Unassigned token"
            importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        /** Kept for renderer parity callers; the board always shows the perceived face. */
        fun hasPrivateDualRole()=false
        fun setAbilityExpanded(expanded:Boolean){
            abilityMotion?.cancel();val target=if(expanded)1f else 0f
            contentDescription=if(role==null)"Unassigned token" else role.name+(if(expanded)", "+role.ability else "")
            if(data.reduceMotion||!isAttachedToWindow){abilityExpansion=target;invalidate();return}
            val animator=ValueAnimator.ofFloat(abilityExpansion,target).apply{
                duration=max(90,Math.round(310*Math.abs(target-abilityExpansion))).toLong()
                interpolator=AccelerateDecelerateInterpolator()
                addUpdateListener{abilityExpansion=it.animatedValue as Float;invalidate()}
            }
            abilityMotion=animator;animator.start()
        }
        override fun onDetachedFromWindow(){abilityMotion?.cancel();super.onDetachedFromWindow()}
        private fun drawAbility(c:Canvas,x:Float,y:Float,r:Float){
            val ability=role?.ability?:return
            if(ability.isEmpty()||abilityExpansion<=.57f)return
            if(abilityLayout==null||Math.abs(abilityLayoutRadius-r)>.5f){
                abilityLayoutRadius=r
                val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{
                    typeface=AppTypography.body(context,data.bodyFont);color=0xff211810.toInt()
                }
                abilityPaint=paint
                val width=max(1,(r*1.47f).toInt());val height=r*.69f
                var size=r*.19f
                while(size>=r*.040f){
                    paint.textSize=size
                    val layout=StaticLayout.Builder.obtain(ability,0,ability.length,paint,width)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0f,1.02f)
                        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
                        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL).build()
                    abilityLayout=layout
                    if(layout.height<=height)break
                    size-=max(.25f,r*.004f)
                }
            }
            val layout=abilityLayout?:return;val paint=abilityPaint?:return
            val fade=min(1f,(abilityExpansion-.57f)/.40f);paint.alpha=Math.round(255*fade)
            c.save()
            c.translate(x-layout.width/2f,y+r*.035f-layout.height/2f+(1-abilityExpansion)*r*.06f)
            layout.draw(c);c.restore();paint.alpha=255
        }
        fun setExternalShadow(external:Boolean){ownShadow=!external}
        fun animateShroud(showing:Boolean){
            shroudMotion?.cancel()
            if(data.reduceMotion){shroudProgress=if(showing)1f else 0f;invalidate();return}
            shroudProgress=if(showing)0f else 1f
            val animator=ValueAnimator.ofFloat(shroudProgress,if(showing)1f else 0f).apply{
                duration=240;interpolator=DecelerateInterpolator()
                addUpdateListener{shroudProgress=it.animatedValue as Float;invalidate()}
            }
            shroudMotion=animator;animator.start()
        }
        private fun drawPhysicalShroud(c:Canvas,x:Float,y:Float,r:Float){
            val progress=max(0f,min(1f,shroudProgress));if(progress<=0)return
            val shroud=data.image("token/shroud-metal.webp")?:data.image("token/shroud.webp")?:return
            val drop=-r*.24f*(1-progress)
            val box=RectF(x-r*.47f,y-r*1.06f+drop,x+r*.47f,y+r*.44f+drop)
            p.shader=null;p.style=Paint.Style.FILL;p.alpha=Math.round(150*progress)
            p.colorFilter=PorterDuffColorFilter(0xff000000.toInt(),PorterDuff.Mode.SRC_IN)
            val shadow=RectF(box);shadow.offset(r*.028f,r*.045f);c.drawBitmap(shroud,null,shadow,p)
            p.colorFilter=null;p.alpha=Math.round(255*progress);c.drawBitmap(shroud,null,box,p);p.alpha=255
        }
        override fun onDraw(c:Canvas){
            val d=min(width,height).toFloat();if(d<=0)return
            val x=width/2f;val y=height/2f;val r=d*.445f
            p.shader=null;p.style=Paint.Style.FILL;p.color=0xfffffef0.toInt()
            if(ownShadow)p.setShadowLayer(d*.027f,0f,d*.02f,0x94000000.toInt())
            c.drawCircle(x,y,r,p);p.clearShadowLayer()
            c.save();val clip=Path();clip.addCircle(x,y,r,Path.Direction.CW);c.clipPath(clip)
            if(!PhysicalTokenSkin.paint(data,c,p,"paper",x,y,r)){
                data.image("token/character-token-noise.webp")?.let{noise->
                    p.shader=BitmapShader(noise,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
                    p.alpha=255;c.drawCircle(x,y,r,p);p.shader=null
                }
                p.shader=RadialGradient(x,y,r,intArrayOf(0x00000000,0x00000000,0x18d7ae56,0x46b68b37),floatArrayOf(0f,.60f,.82f,1f),Shader.TileMode.CLAMP)
                c.drawCircle(x,y,r,p);p.shader=null
                data.image("token/clockface-2.webp")?.let{c.drawBitmap(it,null,RectF(x-r*.60f,y-r*.60f,x+r*.60f,y+r*.60f),p)}
            }
            if(role!=null){
                val rem=min(6,role.reminders.size)
                if(role.setup)skinLeaf(c,"setup","token/setup.webp",x,y,r)
                if(role.other.isNotEmpty())skinLeaf(c,"other","token/right-1.webp",x,y,r)
                if(rem>0)skinLeaf(c,"top-$rem","token/top-$rem.webp",x,y,r)
                if(role.first.isNotEmpty())skinLeaf(c,"first","token/left-1.webp",x,y,r)
            }
            val artExpansion=min(1f,abilityExpansion/.70f);val ar=r*(.90f-.55f*artExpansion);val ay=y-r*.57f*artExpansion
            data.roleArtAt(role,alignment,Math.ceil((ar*2).toDouble()).toInt())?.let{art->
                val artBox=RectF(x-ar,ay-ar,x+ar,ay+ar)
                // Traveller tokens have the same two-colour artwork regardless of private alignment.
                // The player panel's alignment control is the source of that private information.
                c.drawBitmap(if(data.grayscaleIcons)ArtworkDesaturation.bitmap(art) else art,null,artBox,p);p.colorFilter=null
            }
            drawAbility(c,x,y,r)
            if(role!=null&&d>35){
                p.color=if(role.team=="loric"&&!data.grayscaleIcons)TravellerInk.loricColor(true) else 0xff12100d.toInt();p.typeface=gothic;p.textSize=max(7f,d*.128f);p.textAlign=Paint.Align.LEFT
                if(role.team=="traveller"&&!data.grayscaleIcons){
                    val blue=0xff245b85.toInt();val red=0xff982f3c.toInt()
                    p.shader=LinearGradient(x-r,y,x+r,y,intArrayOf(blue,blue,red,red),floatArrayOf(0f,.48f,.52f,1f),Shader.TileMode.CLAMP)
                }
                curvedLabel(c,p,role.name,x,y,r,6f,.35f,role.setup);p.shader=null
            }
            c.restore();drawPhysicalShroud(c,x,y,r)
            if(seat!=0||unseatedFace){
                if(dead)drawGhostVoteBadge(c,x,y,r,d)
                if(!dead&&role!=null&&data.showFirst&&role.first.isNotEmpty())badge(c,x-r*.78f,y-r*.74f,rank(role.id,true),0xff2868b3.toInt(),d)
                if(!dead&&role!=null&&data.showOther&&role.other.isNotEmpty())badge(c,x+r*.78f,y-r*.74f,rank(role.id,false),0xffbf3747.toInt(),d)
                if(seat>0){
                    p.color=0xff1b0f29.toInt();c.drawCircle(x-r*.72f,y+r*.73f,max(5f,d*.12f),p)
                    p.color=0xffe5c17b.toInt();p.textSize=max(8f,d*.13f);p.typeface=AppTypography.bold(context,data.bodyFont);p.textAlign=Paint.Align.CENTER
                    c.drawText(seat.toString(),x-r*.72f,y+r*.73f-(p.ascent()+p.descent())/2,p);p.textAlign=Paint.Align.LEFT
                }
            }
        }
        private fun skinLeaf(c:Canvas,name:String,fallback:String,x:Float,y:Float,r:Float){
            if(!PhysicalTokenSkin.overlay(data,c,p,name,x,y,r))leaf(c,fallback,x,y,r)
        }
        private fun leaf(c:Canvas,path:String,x:Float,y:Float,r:Float){
            data.image(path)?.let{c.drawBitmap(it,null,RectF(x-r,y-r,x+r,y+r),p)}
        }
        private fun rank(id:String,first:Boolean):Int=((if(first)firstRanks else otherRanks)?:NightChecklist.badgeRanks(data,first))[id]?:0
        /** Ivory ghost marker overlays the shroud and never adopts monochrome. */
        private fun drawGhostVoteBadge(c:Canvas,x:Float,y:Float,r:Float,size:Float){
            val bx=x+r*.73f;val by=y+r*.64f;val rad=max(4.2f,size*.105f)
            p.shader=null;p.style=Paint.Style.FILL;p.alpha=255;p.colorFilter=null
            p.color=0x9c000000.toInt();c.drawCircle(bx,by+rad*.11f,rad*1.07f,p)
            p.shader=RadialGradient(bx-rad*.25f,by-rad*.34f,rad*1.3f,
                intArrayOf(0xfffffdf2.toInt(),0xfff2e8d1.toInt(),0xffcba971.toInt()),floatArrayOf(0f,.72f,1f),Shader.TileMode.CLAMP)
            c.drawCircle(bx,by,rad,p);p.shader=null
            p.style=Paint.Style.STROKE;p.strokeWidth=max(.6f,rad*.10f);p.color=0xffb18b56.toInt();c.drawCircle(bx,by,rad*.90f,p)
            p.color=0xff332242.toInt();p.strokeWidth=max(1f,rad*.22f);p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
            val check=Path()
            if(ghost){
                check.moveTo(bx-rad*.43f,by-rad*.01f);check.lineTo(bx-rad*.13f,by+rad*.31f);check.lineTo(bx+rad*.47f,by-rad*.35f)
            } else {
                check.moveTo(bx-rad*.38f,by-rad*.38f);check.lineTo(bx+rad*.38f,by+rad*.38f)
                check.moveTo(bx+rad*.38f,by-rad*.38f);check.lineTo(bx-rad*.38f,by+rad*.38f)
            }
            c.drawPath(check,p);p.strokeCap=Paint.Cap.BUTT;p.strokeJoin=Paint.Join.MITER;p.style=Paint.Style.FILL;p.alpha=255
        }
        private fun badge(c:Canvas,x:Float,y:Float,number:Int,color:Int,size:Float){
            if(number<1)return
            val rad=max(6f,size*.125f);p.colorFilter=null;p.color=color;c.drawCircle(x,y,rad,p)
            p.color=Color.WHITE;p.textSize=max(8f,size*.14f);p.typeface=AppTypography.bold(context,data.bodyFont);p.textAlign=Paint.Align.CENTER
            c.drawText(number.toString(),x,y-(p.ascent()+p.descent())/2,p);p.textAlign=Paint.Align.LEFT
        }
    }

    /** Physical reminder token; character art and custom labels use same skin. */
    class Chip(
        c:Context,@JvmField val data:GrimoireData,@JvmField val reminder:GrimoireData.Reminder,
        @JvmField val owner:Int,@JvmField val index:Int,@JvmField val publicRole:GrimoireData.Role?
    ):View(c){
        constructor(c:Context,data:GrimoireData,r:GrimoireData.Reminder,o:Int,i:Int):this(c,data,r,o,i,null)
        @JvmField var boardVisualSize=0
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        @JvmField val gothic=AppTypography.token(c)
        private var customLabel=""
        private var customRadius=-1f
        private var customLayout:StaticLayout?=null
        init {
            RoleArtwork.watch(this,data,publicRole?:data.role(reminder.roleId))
            setLayerType(LAYER_TYPE_SOFTWARE,null)
            contentDescription="Reminder ${ReminderCatalog.generalDisplay(reminder)}; drag freely or attach to player"
            isFocusable=true
        }
        override fun dispatchTouchEvent(e:MotionEvent):Boolean{
            val board=parent as? GrimoireBoard
            if(e.actionMasked==MotionEvent.ACTION_DOWN&&board!=null&&!board.reminderTouch(this,left+e.x,top+e.y))return false
            return super.dispatchTouchEvent(e)
        }
        override fun onDraw(c:Canvas){
            val x=width/2f;val y=height/2f;val r=min(min(x,y),if(boardVisualSize>0)boardVisualSize/2f else Float.MAX_VALUE)*.88f
            if(r<=0)return
            p.style=Paint.Style.FILL;p.color=0xff101128.toInt()
            p.setShadowLayer(r*.07f,0f,r*.07f,0x99000000.toInt())
            c.drawCircle(x,y,r,p);p.clearShadowLayer()
            c.save();val clip=Path();clip.addCircle(x,y,r,Path.Direction.CW);c.clipPath(clip)
            if(!PhysicalTokenSkin.paint(data,c,p,"reminder",x,y,r)){
                p.shader=RadialGradient(x,y,r,intArrayOf(0xff1a1b34.toInt(),0xff101128.toInt(),0xff090a19.toInt()),floatArrayOf(0f,.72f,1f),Shader.TileMode.CLAMP)
                c.drawCircle(x,y,r,p);p.shader=null
                (context as? MainActivity)?.textureRound(c,RectF(x-r,y-r,x+r,y+r),r,0xff101128.toInt())
            }
            val role=publicRole?:data.role(reminder.roleId)
            val general=ReminderCatalog.generalKind(reminder)
            val art=if(general!=null)data.image("characters/generic_${general}.webp")else data.roleArtAt(role,if(role?.evil()==true)"evil" else "good",Math.ceil((r*1.40f).toDouble()).toInt())
            if(art!=null){
                c.drawBitmap(if(data.grayscaleIcons)ArtworkDesaturation.bitmap(art) else art,null,RectF(x-r*.70f,y-r*.70f,x+r*.70f,y+r*.70f),p);p.colorFilter=null
            }
            if(art==null&&role==null){drawCustomLabel(c,x,y,r);c.restore();return}
            p.color=0xffffffff.toInt();p.textAlign=Paint.Align.LEFT;p.typeface=gothic;p.textSize=max(8f,r*.35f)
            curvedLabel(c,p,ReminderCatalog.generalDisplay(reminder),x,y,r,5f,.3f);c.restore()
        }
        private fun drawCustomLabel(c:Canvas,x:Float,y:Float,r:Float){
            val label=ReminderCatalog.generalDisplay(reminder).trim{it<=' '}
            if(label.isEmpty())return
            if(customLayout==null||customRadius!=r||label!=customLabel){
                customLabel=label;customRadius=r
                val width=max(1,Math.floor((r*1.58f).toDouble()).toInt());val height=r*1.21f
                val text=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply{
                    color=0xfffff4df.toInt();typeface=gothic;textSize=max(5f,r*.72f)
                }
                for(pass in 0 until 40){
                    val layout=StaticLayout.Builder.obtain(label,0,label.length,text,width)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(0f,.98f)
                        .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build()
                    customLayout=layout
                    if(layout.height<=height||text.textSize<=3.5f)break
                    text.textSize=max(3.5f,text.textSize*.90f)
                }
            }
            val layout=customLayout?:return
            c.save();c.translate(x-layout.width/2f,y-layout.height/2f);layout.draw(c);c.restore()
        }
    }
}

/** Shared curved label fit retains each token's original minimum/step size. */
private fun curvedLabel(c:Canvas,p:Paint,label:String,x:Float,y:Float,r:Float,minimum:Float,step:Float,setupLeaf:Boolean=false){
    // The gold setup leaf shares the lower-right rim. Keep long titles clear of it,
    // while short titles and reminders retain the original physical token lettering.
    val longSetup=setupLeaf&&p.measureText(label)>r*1.82f
    val radius=r*(if(longSetup).80f else .83f)
    val sweep=if(longSetup)128f else 150f
    val arc=Path();arc.addArc(RectF(x-radius,y-radius,x+radius,y+radius),90f+sweep/2f,-sweep)
    val length=radius*Math.toRadians(sweep.toDouble()).toFloat()
    while(p.measureText(label)>length&&p.textSize>minimum)p.textSize=p.textSize-step
    c.drawTextOnPath(label,arc,max(0f,(length-p.measureText(label))/2),0f,p)
}
