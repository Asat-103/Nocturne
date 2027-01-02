package com.pocketgrimoire.v2.nativeapp

import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.Window
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import java.util.Locale
import java.util.function.Consumer
import java.util.function.IntConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BLUE

/**
 * Actual player management and individualized control layout.
 * Activity's generic sheet stack retains/parks previews via narrow bindings;
 * player UI, actions, mutations, animation and row ownership live here.
 */
internal class PlayerPanelController(private val h:MainActivity){
    fun openPlayers()=with(h){
        openBottom("Players • clockwise",700,Consumer{l->
            val list=vertical()
            for((index,p) in data.players.withIndex()){
                val role=data.displayRole(p);val label="${index+1}. "+p.name.ifEmpty{"Player ${index+1}"}+(if(p.dead)" • Dead" else "")
                val item=if(role!=null)seatRoleRow(role,label,Runnable{open(index)}) else pill(label,false,Runnable{open(index)})
                add(list,item,-1,60,5)
            }
            l.addView(scroll(list),LinearLayout.LayoutParams(-1,0,1f));add(l,pill("Add player / Traveller",true,Runnable{addPlayerMenu()}),-1,48,0)
        })
    }

    fun arrangementCard():LinearLayout=with(h){
        val arrange=card();arrange.setPadding(dp(12f),dp(12f),dp(12f),dp(12f));arrange.background=bg(SURFACE,LINE,20f)
        // The token size slider always stays mounted; only the infrequent
        // placement and display controls are hidden by the More disclosure.
        val detail=vertical().apply{tag="grim-more-arrangement-content"}
        val modes=arrayOf("circle","horseshoe","columns")
        lateinit var syncScale:Runnable
        lateinit var fineTune:ArrangementCustomization
        val placement=AnimatedSegments(this,arrayOf("","",""),arrayOf("circle-dot","moon","columns-2"),maxOf(0,modes.indexOf(data.arrangeMode)),IntConsumer{i->
            data.resetPositions();data.arrangeMode=modes[i];data.save();board?.let{it.requestLayout();it.invalidate()};fineTune.refresh();board?.post{syncScale.run();statusChanged()}
        }).setContentDescriptions(arrayOf("Arrange circle","Arrange horseshoe","Arrange columns"))
        placement.setTrackRadius(innerRadius(20f,12f));add(detail,placement,-1,48,6)
        fineTune=ArrangementCustomization(h,Runnable{board?.post{syncScale.run()}})
        add(detail,fineTune.view(),-1,-2,6)
        val seatOrder=pill("Edit Seat Order",false,Runnable{SeatRosterEditor.openOrder(h)}).apply{tag="grim-seat-order-editor"}
        IconGlyph.apply(seatOrder,"list-ordered",TEXT,19,true)
        add(detail,seatOrder,-1,48,6)
        val scaleGroup=vertical();scaleGroup.tag="grim-token-scale-group"
        val scaleHeader=row();scaleHeader.gravity=Gravity.CENTER_VERTICAL
        val scaleLabel=text("",13f,TEXT,false);scaleLabel.tag="grim-token-scale-label";scaleHeader.addView(scaleLabel,LinearLayout.LayoutParams(0,-2,1f))
        val auto=pill("",false,Runnable{});auto.tag="grim-token-auto";auto.contentDescription="Automatically fit tokens"
        appendControl(scaleHeader,auto,116,42,4);add(scaleGroup,scaleHeader,-1,44,0)
        val scale=expressiveSlider();scale.tag="grim-token-scale";scale.max=14;scale.keyProgressIncrement=1
        scale.contentDescription="Token size, 20 to 160 percent of an 88 dp diameter"
        SliderStyle.showStops(scale)
        var syncing=false
        var draggingScale=false
        var pendingScaleSave=false
        var autoPainted:Boolean?=null
        syncScale=Runnable{
            syncing=true
            val enabled=uiPersonalization.automaticTokenScale()
            val suggested=board?.suggestedTokenScale()?:100
            val label="Token Scale: ${data.tokenSize}%"
            if(scaleLabel.text.toString()!=label)scaleLabel.text=label
            val autoLabel=if(enabled)"Auto · ✓" else "Fit · ${suggested}%"
            if(auto.text.toString()!=autoLabel)auto.text=autoLabel
            if(autoPainted!=enabled){
                autoPainted=enabled;auto.isSelected=enabled;auto.setTextColor(if(enabled)ON_ACCENT else TEXT);auto.background=bg(if(enabled)GOLD else RAISED,if(enabled)0 else LINE,12f)
            }
            val nearest=Math.round((data.tokenSize-20)/10f).coerceIn(0,14)
            if(scale.progress!=nearest)scale.progress=nearest
            syncing=false
        }
        auto.setOnClickListener{
            uiPersonalization.setAutomaticTokenScale(true)
            board?.let{data.tokenSize=it.suggestedTokenScale();it.requestLayout()}
            data.save();syncScale.run();haptic()
        }
        fun finishScale(){
            draggingScale=false
            if(pendingScaleSave){pendingScaleSave=false;data.save()}
        }
        fun changeScale(target:Int,feedback:Boolean){
            val changed=data.tokenSize!=target
            if(uiPersonalization.automaticTokenScale())uiPersonalization.setAutomaticTokenScale(false)
            if(changed){
                data.tokenSize=target
                if(feedback)haptic()
                if(draggingScale)pendingScaleSave=true else data.save()
                board?.requestLayout()
            }
            syncScale.run()
        }
        val peek=ScalePanelPeek(h,scale)
        scale.setOnTouchListener{_,event-> when(event.actionMasked){MotionEvent.ACTION_DOWN->peek.begin();MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->peek.finish()};false}
        scale.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{override fun onViewAttachedToWindow(v:View){};override fun onViewDetachedFromWindow(v:View){peek.finish(immediate=true);finishScale()}})
        scale.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){draggingScale=true;peek.begin();if(uiPersonalization.automaticTokenScale()){uiPersonalization.setAutomaticTokenScale(false);syncScale.run()}}
            override fun onProgressChanged(b:SeekBar,n:Int,u:Boolean){
                if(syncing)return
                changeScale(20+n*10,u)
            }
            override fun onStopTrackingTouch(b:SeekBar){peek.finish();finishScale()}
        })
        syncScale.run()
        // Layout width/arrangement changes derive a new auto-fit; the slider mirrors the actual scale.
        board?.let{observed->
            observed.watchTokenScale(Runnable{if(arrange.isAttachedToWindow)syncScale.run()else observed.watchTokenScale(null)})
        }
        val scaleRow=row();scaleRow.gravity=Gravity.CENTER_VERTICAL
        // The outline markers are actual controls, with full 48dp touch areas.
        // A one-step tap also switches automatic fit to the chosen manual scale.
        fun sizeMarker(diameter:Int,tagName:String,delta:Int):View=FrameLayout(this).apply{
            tag=tagName;isFocusable=true;isClickable=true;contentDescription=if(delta<0)"Decrease Token Scale" else "Increase Token Scale"
            val marker=View(h).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background=GradientDrawable().apply{shape=GradientDrawable.OVAL;setColor(android.graphics.Color.TRANSPARENT);setStroke(dp(1.5f),MUTED);setSize(dp(diameter.toFloat()),dp(diameter.toFloat()))}
            }
            addView(marker,FrameLayout.LayoutParams(dp(diameter.toFloat()),dp(diameter.toFloat()),Gravity.CENTER))
            setOnClickListener{
                val step=(scale.progress+delta).coerceIn(0,scale.max)
                if(step!=scale.progress)changeScale(20+step*10,true)
            }
            pressFeedback(this)
        }
        val markerWidth=maxOf(touchSize(),dp(48f))
        scaleRow.addView(sizeMarker(10,"grim-token-size-smaller",-1),LinearLayout.LayoutParams(markerWidth,markerWidth))
        val sliderParams=LinearLayout.LayoutParams(0,dp(48f),1f);sliderParams.leftMargin=dp(3f);sliderParams.rightMargin=dp(3f);scaleRow.addView(scale,sliderParams)
        scaleRow.addView(sizeMarker(21,"grim-token-size-larger",1),LinearLayout.LayoutParams(markerWidth,markerWidth))
        scaleGroup.addView(scaleRow,LinearLayout.LayoutParams(-1,markerWidth));add(arrange,scaleGroup,-1,-2,6)
        add(detail,displayToggles(arrayOf("Player names","Seat numbers"),intArrayOf(0,1)),-1,48,5)
        add(detail,displayToggles(arrayOf("First night numbers","Other night numbers"),intArrayOf(2,3)),-1,48,0)
        add(arrange,detail,-1,-2,0)
        arrange
    }
    /** Fade the owning panel's surfaces and every branch except the active
     * slider. Fading an ancestor's alpha would dim the slider too. Preserve
     * exact drawable and view alpha values on release, cancel or detach. */
    private class ScalePanelPeek(private val h:MainActivity,private val scale:View){
        private val views=LinkedHashMap<View,Float>()
        private val backgrounds=LinkedHashMap<android.graphics.drawable.Drawable,Int>()
        private var surface:View?=null
        private val windowDims=LinkedHashMap<Window,Float>()
        private var fraction=1f
        private var animation:android.animation.ValueAnimator?=null
        private var peeking=false
        private fun animateTo(target:Float,done:()->Unit){
            val old=animation;animation=null;old?.cancel()
            if(h.data.reduceMotion || !scale.isAttachedToWindow){paint(target);done();return}
            val next=android.animation.ValueAnimator.ofFloat(fraction,target).apply{
                duration=150
                interpolator=android.view.animation.DecelerateInterpolator()
                addUpdateListener{paint(it.animatedValue as Float)}
            }
            animation=next
            next.addListener(object:android.animation.AnimatorListenerAdapter(){
                override fun onAnimationEnd(animator:android.animation.Animator){
                    if(animation===next){animation=null;done()}
                }
            })
            next.start()
        }
        private fun paint(f:Float){
            fraction=f
            views.forEach{(v,alpha)->v.alpha=alpha*f}
            backgrounds.forEach{(d,alpha)->d.alpha=(alpha*f).toInt()}
        }
        fun begin(){
            if(peeking)return
            if(surface==null){
                fun contains(parent:View?):Boolean{
                    if(parent==null)return false
                    var node:View?=scale
                    while(node!=null){if(node===parent)return true;node=node.parent as? View}
                    return false
                }
                val modal=h.sheet?.window?.takeIf{contains(it.decorView)}
                val dock=h.dockSurface?.takeIf{contains(it)}
                val target=modal?.decorView?:dock?:return
                surface=target
                modal?.let{windowDims[it]=it.attributes.dimAmount}
                // The Script header retains its panel and touch-blocking dim
                // layer under Arrange. Fade both; transparent Arrange alone
                // cannot reveal the board behind those layers.
                h.sheetHistory.forEach{page->
                    page.retainedSurface?.let{v->views.putIfAbsent(v,v.alpha)}
                    page.shield?.let{v->views.putIfAbsent(v,v.alpha)}
                    page.retainedDialog?.window?.let{w->windowDims.putIfAbsent(w,w.attributes.dimAmount)}
                }
                var branch:View=scale
                while(branch!==target){
                    val parent=branch.parent as? ViewGroup?:break
                    parent.background?.let{backgrounds.putIfAbsent(it,it.alpha)}
                    parent.foreground?.let{backgrounds.putIfAbsent(it,it.alpha)}
                    for(i in 0 until parent.childCount){
                        val sibling=parent.getChildAt(i)
                        if(sibling!==branch)views.putIfAbsent(sibling,sibling.alpha)
                    }
                    branch=parent
                }
            }
            peeking=true
            windowDims.keys.forEach{it.setDimAmount(0f)}
            animateTo(0f){}
        }
        fun finish(immediate:Boolean=false){
            if(surface==null)return
            peeking=false
            if(immediate){val old=animation;animation=null;old?.cancel();restore();return}
            animateTo(1f){if(!peeking)restore()}
        }
        private fun restore(){
            paint(1f);windowDims.forEach{(w,dim)->w.setDimAmount(dim)};windowDims.clear();views.clear();backgrounds.clear()
            surface=null
        }
    }
    private fun displayOn(key:Int)=when(key){0->h.data.showNames;1->h.data.showSeats;2->h.data.showFirst;else->h.data.showOther}
    private fun displayToggles(labels:Array<String>,keys:IntArray):LinearLayout=with(h){
        val host=row()
        for(i in labels.indices){
            val key=keys[i];val label=labels[i];val b=pill("",false,Runnable{})
            b.tag="grim-display-$key";b.contentDescription=label;b.setPadding(dp(5f),dp(2f),dp(5f),dp(2f));b.gravity=Gravity.CENTER
            b.setSingleLine(false);b.maxLines=2;b.includeFontPadding=false;fitTwoLines(b,10f,12f)
            val paint=Runnable{
                val on=displayOn(key);b.isSelected=on;b.text=UiLabels.titleCase(label)+(if(on)"  ✓" else "  ○")
                b.setTextColor(if(on)ON_ACCENT else TEXT);transitionSurface(b,bg(if(on)GOLD else RAISED,if(on)0 else LINE,12f))
                if(Build.VERSION.SDK_INT>=30)b.stateDescription=if(on)"On" else "Off"
            }
            paint.run()
            b.accessibilityDelegate=object:View.AccessibilityDelegate(){
                override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.className="android.widget.ToggleButton";info.isCheckable=true;info.isChecked=b.isSelected
                }
            }
            b.setOnClickListener{
                val on=!displayOn(key)
                when(key){0->data.showNames=on;1->data.showSeats=on;2->data.showFirst=on;else->data.showOther=on}
                paint.run();haptic();data.save();board?.reload()
            }
            val size=LinearLayout.LayoutParams(0,maxOf(dp(48f),touchSize()),1f);if(i>0)size.leftMargin=dp(6f);host.addView(b,size)
        }
        host
    }
    fun arrangeMenu()=h.openBottom("Arrange & display",620,Consumer{it.addView(h.scroll(arrangementCard()),LinearLayout.LayoutParams(-1,0,1f))})

    fun action(icon:String,label:String,primary:Boolean,action:Runnable):TextView=with(h){
        pill(label,primary,action).also{
            it.setTextSize(TypedValue.COMPLEX_UNIT_PX,13*resources.displayMetrics.density*uiScale());IconGlyph.apply(it,icon,if(primary)ON_ACCENT else TEXT,21,true)
        }
    }
    inner class CenteredGlyphControl(icon:String,label:String,action:Runnable?):LinearLayout(h){
        val glyph=ImageView(h)
        val caption:TextView
        init{
            orientation=VERTICAL;gravity=Gravity.CENTER;setPadding(h.dp(4f),h.dp(3f),h.dp(4f),h.dp(3f))
            minimumHeight=maxOf(h.dp(48f),h.touchSize());background=h.bg(RAISED,LINE,10f)
            glyph.scaleType=ImageView.ScaleType.FIT_CENTER;glyph.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val symbol=h.lp(19,19);symbol.bottomMargin=h.dp(3f);addView(glyph,symbol)
            caption=h.text(label,11.5f,TEXT,false);caption.typeface=AppTypography.bold(h,h.data.bodyFont);caption.gravity=Gravity.CENTER
            caption.includeFontPadding=false;caption.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            h.fitLine(caption,9f,11.5f);addView(caption,h.lp(-1,17));setGlyph(icon,label,TEXT)
            contentDescription=label;isFocusable=true;isClickable=true
            setOnClickListener{h.haptic();action?.run()};h.pressFeedback(this)
        }
        fun setGlyph(icon:String,label:String,color:Int){
            val display=UiLabels.titleCase(label);if(!display.contentEquals(caption.text))caption.text=display
            caption.setTextColor(color);glyph.setImageDrawable(IconGlyph.drawable(h,icon,color,19))
        }
        override fun getAccessibilityClassName():CharSequence=Button::class.java.name
    }
    fun centeredGlyph(icon:String,label:String,action:Runnable?):CenteredGlyphControl=CenteredGlyphControl(icon,label,action)
    fun statusButton(parent:LinearLayout,b:View)=with(h){
        val q=LinearLayout.LayoutParams(0,maxOf(dp(48f),touchSize()),1f);q.setMargins(dp(2f),0,dp(2f),0);parent.addView(b,q)
    }
    fun compactButton(glyph:String,label:String,action:Runnable):TextView=with(h){
        vectorButton(glyph,label,action).also{it.minHeight=0;it.background=bg(RAISED,LINE,8f);it.setPadding(dp(2f),0,dp(2f),0)}
    }
    fun managerAction(glyph:String,visible:String,description:String,action:Runnable):LinearLayout=with(h){
        val button=vertical();button.gravity=Gravity.CENTER;button.setPadding(dp(3f),dp(3f),dp(3f),dp(3f));button.background=bg(RAISED,LINE,9f)
        val image=text("",14f,TEXT,false);IconGlyph.apply(image,glyph,TEXT,19,false);image.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        add(button,image,-1,22,2);val caption=text(UiLabels.titleCase(visible),11f,TEXT,false);caption.typeface=AppTypography.bold(this,data.bodyFont)
        caption.gravity=Gravity.CENTER;caption.setSingleLine(false);caption.includeFontPadding=false;fitTwoLines(caption,9f,11.5f)
        caption.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;add(button,caption,-1,26,0)
        button.contentDescription=description;button.isFocusable=true;button.isClickable=true;button.setOnClickListener{action.run()};pressFeedback(button)
        button
    }
    fun managerWeight(host:LinearLayout,button:View)=with(h){
        val p=LinearLayout.LayoutParams(0,maxOf(dp(60f),touchSize()),1f);if(host.childCount>0)p.leftMargin=dp(5f);host.addView(button,p)
    }
    fun groupName(id:String)=when(id){
        "hero"->"Character header";"name"->"Player name";"status"->"Status controls";"show"->"Show character";"reminders"->"Reminder tokens"
        "role_actions"->"Character actions";"placement"->"Token placement";"notes"->"Player notes";"remove"->"Remove player";else->id
    }
    fun sizeName(n:Int)=when(n){1->"Compact";3->"Large";else->"Default"}
    fun height(key:String,compact:Int,normal:Int,large:Int):Int=with(h){
        val size=uiPersonalization.playerScale(key)
        maxOf(dp(48f),touchSize(),dp((if(size==1)compact else if(size==3)large else normal).toFloat()))
    }
    fun resizeRow(view:View?,id:String){
        if(view==null)return
        val height=when(id){
            "status"->height(id,48,52,64);"show"->height(id,48,52,68);"reminders"->height(id,58,64,80)
            "role_actions","placement"->height(id,56,60,76);else->return
        }
        val p=view.layoutParams;p.height=height;view.layoutParams=p
        if(view is LinearLayout)for(i in 0 until view.childCount){
            val child=view.getChildAt(i);val lp=child.layoutParams
            if(lp!=null&&lp.height>0){lp.height=height;child.layoutParams=lp}
        }
    }
    fun layout(list:LinearLayout,groups:Map<String,List<View>>):Runnable=with(h){
        val controls=LinkedHashMap<String,View>()
        controls["name"]=groups["name"]!![0];controls["show"]=groups["show"]!![0]
        controls["reminders"]=groups["reminders"]!![0];controls["notes"]=groups["notes"]!!.last()
        for(ids in listOf(listOf("status","shroud","ghost","alignment"),listOf("role_actions","change","swap","shown"),listOf("placement","rotate","front","back"))){
            val row=groups[ids[0]]!!.last() as LinearLayout
            for(i in 1 until ids.size)controls[ids[i]]=row.getChildAt(i-1)
        }
        Runnable{
            list.removeAllViews();val hero=groups["hero"]!![0];(hero.parent as? ViewGroup)?.removeView(hero);add(list,hero,-1,-2,6)
            var grid=HomeScriptGrid(this,3,64,Consumer{})
            for(id in uiPersonalization.controlOrder()){
                if(UiPersonalization.divider(id)){
                    val span=uiPersonalization.controlSize(id)
                    val isVertical=UiPersonalization.verticalDivider(id)
                    // Legacy vertical spacers demanded a whole grid cell for a one-pixel rule.
                    // Retire the oversized feature without moving/resizing other controls.
                    if(isVertical)continue
                    if(span==4||span==6){
                        if(grid.order.isNotEmpty())add(list,grid,-1,-2,0)
                        val divider=View(this);divider.tag="player-spacing-line:$id";divider.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        divider.setBackgroundColor(LINE);val params=LinearLayout.LayoutParams(-1,dp(1f));val spacing=if(span==6)15f else 9f;params.topMargin=dp(spacing);params.bottomMargin=dp(spacing)
                        list.addView(divider,params);grid=HomeScriptGrid(this,3,64,Consumer{})
                    }else{
                        val line=FrameLayout(this);line.tag="player-spacing-line:$id";line.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        val rule=View(this);rule.setBackgroundColor(LINE);val p=FrameLayout.LayoutParams(-1,dp(1f),Gravity.CENTER);p.leftMargin=dp(5f);p.rightMargin=dp(5f)
                        line.addView(rule,p);val widthSpan=HomeGridPacking.spanWidth(span);grid.addTile(id,line,null,false,widthSpan)
                    }
                    continue
                }
                val v=controls[id]?:continue;(v.parent as? ViewGroup)?.removeView(v)
                v.layoutParams=ViewGroup.LayoutParams(-1,-1);grid.addTile(id,v,null,false,uiPersonalization.controlSize(id))
            }
            if(grid.order.isNotEmpty())add(list,grid,-1,-2,8)
            for(id in listOf("remove","edit_panel"))for(v in groups[id].orEmpty()){
                (v.parent as? ViewGroup)?.removeView(v);list.addView(v,v.layoutParams)
            }
            if(!data.reduceMotion){list.alpha=.86f;list.animate().alpha(1f).setDuration(180).start()}
        }
    }
    fun editLayout(changed:Runnable?){PersonalizationEditor.show(h,changed)}
    fun open(index:Int):Unit=with(h){
        if(index !in data.players.indices)return@with
        val p=data.players[index];if(data.role(p.roleId)==null)return@with
        setPanelManagerSeat(index)
        openBottom("Seat ${index+1}",650,Consumer{l->
            val list=vertical();list.setPadding(0,0,0,dp(12f))
            val groups=LinkedHashMap<String,List<View>>()
            val head=row();head.gravity=Gravity.CENTER_VERTICAL;val previewHolder=FrameLayout(this)
            val shortPlayer=adaptiveGrim()&&grimInspectorHeight()<dp(360f)||resources.configuration.screenHeightDp<500
            val previewSize=if(shortPlayer)64 else if(sheetWidthEstimateDp()<300)80 else 94
            head.addView(previewHolder,lp(previewSize,previewSize));val detail=vertical()
            val roleHeading=object:TextView(this){
                override fun onMeasure(ws:Int,hs:Int){
                    val available=MeasureSpec.getSize(ws)-compoundPaddingLeft-compoundPaddingRight
                    if(available>0){
                        val nominal=18*resources.displayMetrics.density*h.uiScale()
                        val measure=Paint(paint).apply{textSize=nominal}
                        val wanted=minOf(nominal,nominal*maxOf(1f,available*.88f)/maxOf(1f,measure.measureText(text.toString())))
                        if(kotlin.math.abs(textSize-wanted)>.1f)setTextSize(TypedValue.COMPLEX_UNIT_PX,wanted)
                    }
                    super.onMeasure(ws,hs)
                }
            }
            roleHeading.setTextColor(GOLD);roleHeading.typeface=titleFont;roleHeading.includeFontPadding=false
            roleHeading.gravity=Gravity.CENTER_VERTICAL or Gravity.START;roleHeading.setSingleLine(true);roleHeading.ellipsize=null
            roleHeading.setHorizontallyScrolling(false);roleHeading.setCompoundDrawables(null,null,IconGlyph.drawable(this,"material:info",GOLD,17),null)
            roleHeading.compoundDrawablePadding=dp(5f);roleHeading.contentDescription="Character reference";roleHeading.isFocusable=true
            val openRole=Runnable{data.role(p.roleId)?.let{showPanelCharacter(it)}}
            roleHeading.setOnClickListener{openRole.run()};pressFeedback(roleHeading)
            previewHolder.contentDescription="Character reference";previewHolder.isFocusable=true;previewHolder.setOnClickListener{openRole.run()}
            add(detail,roleHeading,-2,48,0)
            val believes=text("",12f,GOLD,false);add(detail,believes,-1,-2,2)
            val ability=text("",13f,TEXT,false);ability.maxLines=if(shortPlayer)2 else 4;ability.ellipsize=TextUtils.TruncateAt.END
            add(detail,ability,-1,-2,2)
            val detailP=LinearLayout.LayoutParams(0,-2,1f);detailP.leftMargin=dp(7f);head.addView(detail,detailP)
            add(list,head,-1,-2,4);groups["hero"]=listOf(head)
            val refreshHero=Runnable{
                val actual=data.role(p.roleId)?:return@Runnable
                previewHolder.removeAllViews();val preview=GrimoireBoard.TokenView(this,data,data.displayRole(p),p.alignment,p.dead,p.ghost,index+1)
                preview.rotation=p.rotation.toFloat();previewHolder.addView(preview,FrameLayout.LayoutParams(-1,-1))
                setPanelTokenPreview(preview,index);TravellerInk.name(roleHeading,actual,actual.name);roleHeading.contentDescription="Read ${actual.name} character"
                val shown=data.role(p.perceived)
                if(shown!=null&&p.perceived!=p.roleId){believes.visibility=View.VISIBLE;believes.text="Believes: ${shown.name}"}
                else believes.visibility=View.GONE
                ability.text=actual.ability
            }
            refreshHero.run()
            val name=edit("Player name",p.name);name.contentDescription="Player name"
            watch(name,Consumer{value->p.name=value;data.save();board?.reload()})
            val nameField=KeyboardDoneField.wrap(this,name,"Finish editing player name",false)
            add(list,nameField,-1,48,5);groups["name"]=listOf(nameField)
            val status=row()
            val dead=CenteredGlyphControl("shroud","Shroud",null);val ghost=CenteredGlyphControl("ghost","Ghost Vote",null)
            val alignment=CenteredGlyphControl("shield","Is good",null)
            statusButton(status,dead);statusButton(status,ghost);statusButton(status,alignment)
            add(list,status,-1,48,5);groups["status"]=listOf(status)
            val refreshStatus=Runnable{
                dead.setGlyph(if(p.dead)"bookmark-check" else "shroud",if(p.dead)"Shrouded" else "Shroud",if(p.dead)GOLD else TEXT)
                dead.contentDescription=if(p.dead)"Unshroud player" else "Shroud player";dead.isSelected=p.dead
                dead.background=bg(RAISED,if(p.dead)GOLD else LINE,9f)
                ghost.setGlyph(if(p.dead&&!p.ghost)"x" else "ghost",if(!p.dead||p.ghost)"Ghost Vote" else "Vote Used",TEXT)
                ghost.contentDescription=if(!p.dead)"Ghost vote unavailable while alive" else if(p.ghost)"Use ghost vote" else "Restore ghost vote"
                ghost.isEnabled=p.dead;ghost.alpha=if(p.dead)1f else .45f;ghost.isSelected=p.ghost;ghost.background=bg(RAISED,if(p.ghost)GOLD else LINE,9f)
                val evil=p.alignment=="evil";alignment.setGlyph(if(evil)"shield-alert" else "shield",if(evil)"Is evil" else "Is good",TEXT)
                alignment.contentDescription="Alignment: ${p.alignment}";alignment.background=bg(RAISED,if(evil)RED else BLUE,9f)
            }
            refreshStatus.run()
            val updateStatus=Runnable{data.save();board?.reload();refreshHero.run();refreshStatus.run();haptic()}
            dead.setOnClickListener{
                toggleShroud(index,p,updateStatus)
                panelTokenPreview(index)?.animateShroud(p.dead)
            }
            ghost.setOnClickListener{toggleGhostVote(index,p,updateStatus)}
            alignment.setOnClickListener{data.checkpoint();p.alignment=if(p.alignment=="evil")"good" else "evil";updateStatus.run()}
            val show=action("visibility","Show character",true,Runnable{present(p)});add(list,show,-1,52,5);groups["show"]=listOf(show)
            val reminderBar=row();reminderBar.gravity=Gravity.CENTER_VERTICAL
            val hs=HorizontalScrollView(this);hs.isHorizontalScrollBarEnabled=false;hs.clipToPadding=false
            val reminders=row();reminders.setPadding(dp(2f),0,dp(4f),0);hs.addView(reminders,FrameLayout.LayoutParams(-2,-1))
            lateinit var refreshReminders:Runnable
            refreshReminders=Runnable{
                val old=hs.scrollX;reminders.removeAllViews()
                if(p.reminders.isEmpty()){val empty=text("No reminders",12f,MUTED,false);empty.gravity=Gravity.CENTER;reminders.addView(empty,LinearLayout.LayoutParams(-1,-1))}
                for((k,reminder) in p.reminders.withIndex()){
                    val chip=GrimoireBoard.Chip(this,data,reminder,index,k);chip.contentDescription="${reminder.text} · tap to manage reminder"
                    chip.setOnClickListener{selectReminder(index,k,refreshReminders)}
                    val scale=uiPersonalization.playerScale("reminders");val size=if(scale==1)48 else if(scale==3)66 else 54
                    val cp=lp(size,size);cp.rightMargin=dp(5f);reminders.addView(chip,cp)
                }
                hs.post{hs.scrollTo(old,0)}
            }
            val addReminder=managerAction("plus","Reminder","Add reminder",Runnable{reminderPicker(index,refreshReminders)})
            ReminderTrayStyle.apply(this,hs)
            val placeReminderButton=Runnable{
                val oldScroll=hs.scrollX;reminderBar.removeAllViews()
                val addP=LinearLayout.LayoutParams(dp(70f),maxOf(dp(62f),touchSize()))
                val hsP=LinearLayout.LayoutParams(0,dp(62f),1f)
                if(uiPersonalization.reminderAddRight()){
                    hsP.rightMargin=dp(6f);reminderBar.addView(hs,hsP);reminderBar.addView(addReminder,addP)
                }else{
                    hsP.leftMargin=dp(6f);reminderBar.addView(addReminder,addP);reminderBar.addView(hs,hsP)
                }
                hs.post{hs.scrollTo(oldScroll,0)}
            }
            placeReminderButton.run();refreshReminders.run();add(list,reminderBar,-1,64,5);groups["reminders"]=listOf(reminderBar)
            val refreshAll=Runnable{
                if(index !in data.players.indices||data.players[index]!==p)return@Runnable
                refreshHero.run();refreshStatus.run();refreshReminders.run()
            }
            sectionLine(list,"Character actions","user-round",5);val roleLine=list.getChildAt(list.childCount-1);val roleActions=row()
            managerWeight(roleActions,managerAction("refresh-cw","Change role","Change role",Runnable{
                picker("Change character",townUi?.linkedRoleOptions(p)?:data.scriptRoles(),Consumer{role->
                    changeRole(p,role,refreshAll);dismissUserSheet()
                },allowOffScript=townUi?.linked()!=true)
            }))
            managerWeight(roleActions,managerAction("arrow-left-right","Swap roles","Swap roles",Runnable{swap(index,refreshAll)}))
            managerWeight(roleActions,managerAction("user-round","Shown role","Shown role",Runnable{
                picker("Player-facing token",data.scriptRoles(),Consumer{role->
                    data.checkpoint();p.perceived=role.id;ensureDisguise(p);data.save();board?.reload();refreshAll.run();dismissUserSheet()
                })
            }))
            add(list,roleActions,-1,60,8);groups["role_actions"]=listOf(roleLine,roleActions)
            sectionLine(list,"Token placement","layers",5);val placeLine=list.getChildAt(list.childCount-1);val placement=row()
            managerWeight(placement,managerAction("rotate-cw","Rotate 90°","Rotate 90°",Runnable{
                data.checkpoint();val priorRotation=p.rotation;p.rotation=(p.rotation+90)%360;data.save()
                board?.let{it.reload();it.animateRotationForPlayer(index,priorRotation)}
                val preview=panelTokenPreview(index)
                if(preview!=null){
                    preview.animate().cancel();var to=p.rotation.toFloat()
                    while(to<=preview.rotation+.5f)to+=360f
                    if(data.reduceMotion)preview.rotation=p.rotation.toFloat()
                    else preview.animate().rotation(to).setDuration(185).withEndAction{if(isPanelTokenPreview(preview))preview.rotation=p.rotation.toFloat()}.start()
                }
                haptic()
            }))
            managerWeight(placement,managerAction("material:arrow_upward","Bring to front","Bring to front",Runnable{
                data.checkpoint();data.raise(p);data.save();board?.reload();haptic()
            }))
            managerWeight(placement,managerAction("material:arrow_downward","Send to back","Send to back",Runnable{
                data.checkpoint();val layers=data.players.filter{it!==p}.sortedBy{it.z};p.z=0
                for((z,other) in layers.withIndex())other.z=z+1
                data.save();board?.reload();haptic()
            }))
            add(list,placement,-1,60,5);groups["placement"]=listOf(placeLine,placement)
            sectionLine(list,"Player notes","notebook-pen",5);val notesLine=list.getChildAt(list.childCount-1)
            val notes=edit("Private Player Notes",p.notes);notes.setSingleLine(false);notes.minHeight=dp(58f);notes.gravity=Gravity.TOP or Gravity.START
            watch(notes,Consumer{value->p.notes=value;data.save()});val notesField=KeyboardDoneField.wrap(this,notes,"Finish editing player notes",true)
            add(list,notesField,-1,72,4);groups["notes"]=listOf(notesLine,notesField)
            val divider=View(this);divider.setBackgroundColor(LINE);add(list,divider,-1,1,12)
            val removePlayer=pill("Remove player",false,Runnable{
                val town=townUi
                if(town!=null&&town.linked()){town.removeLinkedTraveller(p);return@Runnable}
                confirm("Remove ${p.name}?",Runnable{if(data.players.getOrNull(index)===p)SeatRosterEditor.remove(h,index)})
            })
            removePlayer.setTextColor(RED);removePlayer.background=bg(MainActivity.blend(SURFACE,RED,.13f),RED,10f)
            IconGlyph.apply(removePlayer,"trash-2",RED,19,true);add(list,removePlayer,-1,48,9);groups["remove"]=listOf(divider,removePlayer)
            val customize=pill("Edit panel",false,Runnable{editLayout(null)});customize.setSingleLine(true);customize.setPadding(dp(3f),0,dp(3f),0)
            fitLine(customize,10f,13f);IconGlyph.apply(customize,"sliders-horizontal",TEXT,16,true)
            val editBar=row();editBar.gravity=Gravity.CENTER;editBar.addView(customize,lp(132,48));add(list,editBar,-1,60,0);groups["edit_panel"]=listOf(editBar)
            val applyLayout=layout(list,groups);applyLayout.run();customize.setOnClickListener{editLayout(Runnable{placeReminderButton.run();applyLayout.run();refreshReminders.run()})}
            l.addView(scroll(list),LinearLayout.LayoutParams(-1,0,1f));list.isFocusableInTouchMode=true;list.requestFocus()
        })
    }

    fun swap(index:Int,changed:Runnable?):Unit=with(h){
        val indices=ArrayList<Int>();val choices=ArrayList<String>()
        for(i in data.players.indices)if(i!=index&&(townUi?.maySwapLinked(data.players[index],data.players[i])!=false)){
            indices.add(i);choices.add(data.players[i].name+" • "+data.role(data.players[i].roleId)!!.name)
        }
        if(indices.isEmpty())return@with
        chooseSheet("Swap Character Tokens",choices.toTypedArray(),Consumer<Int>{which->
            data.checkpoint();val a=data.players[index];val b=data.players[indices[which]]
            a.history.add(a.roleId);b.history.add(b.roleId)
            val actual=a.roleId;val shown=a.perceived;a.roleId=b.roleId;a.perceived=b.perceived;b.roleId=actual;b.perceived=shown
            ensureDisguise(a);ensureDisguise(b);data.save();board!!.reload()
            if(changed!=null){changed.run();dismissUserSheet()}else closeSheet()
        },Runnable{open(index)})
    }
    @JvmOverloads fun picker(caption:String,roles:List<GrimoireData.Role>,pick:Consumer<GrimoireData.Role>,allowOffScript:Boolean=true)=with(h){
        openBottom(caption,740,Consumer { l->
            val controls=row();val filter=edit("Find character","")
            controls.addView(filter,LinearLayout.LayoutParams(0,dp(48f),1f));val list=vertical();var all=false
            // A local game can always change a role to a Traveller. A linked Town
            // must preserve its remote regular/Traveller seat contract.
            val current=(if(allowOffScript)roles+data.roles.values.filter{it.team=="traveller"} else roles).distinctBy{it.id}
            val render=Runnable{
                list.removeAllViews();val q=filter.text.toString().lowercase(Locale.US)
                val selected=(if(all&&allowOffScript)data.roles.values else current).filter{GrimoireData.playerRole(it)&&it.name.lowercase(Locale.US).contains(q)}
                for(i in 0..4){
                    val team=selected.filter{it.team==GrimoireData.TEAMS[i]};if(team.isEmpty())continue
                    section(list,teamLabel(i));panelPickerRows(list,team,Consumer<GrimoireData.Role>{role->
                        if(role.id !in data.scriptIds&&role.team!="traveller")confirm("Use ${role.name}, which isn't on this script?",Runnable{pick.accept(role)})
                        else pick.accept(role)
                    })
                }
            }
            appendControl(controls,panelPickerViewButton(render),144,48,6);add(l,controls,-1,48,6)
            val scopeButton=pill("Script & Travellers",false,Runnable{});scopeButton.setOnClickListener{all=!all;scopeButton.text=if(all)"All Characters" else "Script & Travellers";render.run()}
            if(allowOffScript)add(l,scopeButton,-1,48,6);watch(filter,Consumer{render.run()});render.run();l.addView(scroll(list),LinearLayout.LayoutParams(-1,0,1f))
        })
    }
    fun ensureDisguise(p:GrimoireData.Player):Unit=with(h){
        val actual=data.role(p.roleId);val label=if(actual==null)"" else "Is the ${actual.name}"
        p.reminders.removeAll{it.autoDisguise&&(p.roleId==p.perceived||it.roleId!=p.roleId||it.text!=label)}
        if(actual==null||p.roleId==p.perceived)return@with
        if(p.reminders.none{it.text==label&&it.roleId==actual.id})
            p.reminders.add(GrimoireData.Reminder(label,actual.id,0xffd9c89b.toInt()).apply{autoDisguise=true})
    }
    fun toggleShroud(index:Int,p:GrimoireData.Player,refresh:Runnable?=null)=with(h){
        if(data.players.getOrNull(index)!==p)return@with
        data.checkpoint();p.dead=!p.dead;p.ghost=p.dead
        if(refresh!=null)refresh.run()else{data.save();board?.reload();haptic()}
        board?.animateShroudForPlayer(index,p.dead)
    }
    fun toggleGhostVote(index:Int,p:GrimoireData.Player,refresh:Runnable?=null)=with(h){
        if(data.players.getOrNull(index)!==p||!p.dead)return@with
        data.checkpoint();p.ghost=!p.ghost
        if(refresh!=null)refresh.run()else{data.save();board?.reload();haptic()}
    }
    fun changeRole(p:GrimoireData.Player,role:GrimoireData.Role,refresh:Runnable?=null)=with(h){
        if(data.players.none{it===p})return@with
        data.checkpoint();p.history.add(p.roleId);p.roleId=role.id;p.perceived=role.id;ensureDisguise(p)
        data.save();board?.reload();refresh?.run()
    }
    fun present(p:GrimoireData.Player){if(h.data.displayRole(p)!=null)h.presentPanelPlayer(p)}
}
