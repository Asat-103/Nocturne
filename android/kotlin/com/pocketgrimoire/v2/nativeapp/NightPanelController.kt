package com.pocketgrimoire.v2.nativeapp

import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import org.json.JSONObject
import java.util.function.IntConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEAL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED

/** Native Night order UI. Pull rail and activity lifecycle remain host-owned;
 * row planning, completion, filter UI, layout and in-place mark changes are here. */
internal class NightPanelController(private val h:MainActivity){
    private var openedDay=-1
    fun open():Unit=with(h){
        if(nightDrawer!=null){val old=nightDrawer;nightDrawer=null;closeFolder(old,true);refreshFolders();return@with}
        if(openedDay!=data.day){nightReferenceFirst=data.day==1;openedDay=data.day}
        nightOnlyCurrent=true;showNotInPlay=NightOrderPreferences.read(this).notInPlay;render(true)
    }
    fun decorateMark(mark:TextView,complete:Boolean,label:String,animate:Boolean)=with(h){
        mark.isSelected=complete;mark.contentDescription=(if(complete)"Undo " else "Complete ")+label
        mark.setTextColor(if(complete)TEAL else TEXT);mark.setCompoundDrawables(null,null,null,null)
        if(complete){mark.text="";IconGlyph.apply(mark,"check",TEAL,22,false)}
        else{
            mark.text="○";mark.setTextSize(TypedValue.COMPLEX_UNIT_PX,19*resources.displayMetrics.density*uiScale());mark.gravity=Gravity.CENTER
        }
        val next=if(complete)bg(MainActivity.blend(SURFACE,TEAL,.13f),TEAL,10f) else bg(RAISED,LINE,11f)
        if(animate)transitionSurface(mark,next) else mark.background=next
    }
    private fun filterRow(refresh:Boolean):LinearLayout=with(h){
        val compactLines=compactHorizontalNight("Night")&&uiScale()>1.2f
        val host=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val buttons=ArrayList<TextView>()
        for(option in 0..1){
            val title=if(option==0)"Dead" else "Not In Play"
            val access=if(option==0)"Show dead players" else "Show not-in-play characters"
            val button=pill("",false,Runnable{})
            button.tag=if(option==0)"night-filter-dead" else "night-filter-not-in-play"
            button.contentDescription=access;button.setPadding(dp(4f),0,dp(4f),0);button.gravity=Gravity.CENTER
            button.setSingleLine(!compactLines);button.maxLines=if(compactLines)2 else 1
            button.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
            button.setTextSize(TypedValue.COMPLEX_UNIT_PX,12*resources.displayMetrics.density*uiScale())
            button.ellipsize=null;button.isFocusable=true;button.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES;buttons.add(button)
            val repaint=Runnable {
                val selected=if(option==0)data.showDeadNight else showNotInPlay
                button.isSelected=selected
                button.text=if(compactLines)(if(option==0)"Dead\n" else "Not In\nPlay ")+(if(selected)"✓" else "○")
                    else title+"  "+(if(selected)"✓" else "○")
                button.setTextColor(if(selected)ON_ACCENT else TEXT)
                transitionSurface(button,bg(if(selected)GOLD else RAISED,if(selected)0 else LINE,12f))
                if(Build.VERSION.SDK_INT>=30)button.stateDescription=if(selected)"On" else "Off"
            }
            repaint.run()
            button.accessibilityDelegate=object:View.AccessibilityDelegate(){
                override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo){
                    super.onInitializeAccessibilityNodeInfo(host,info);info.className="android.widget.ToggleButton"
                    info.isCheckable=true;info.isChecked=button.isSelected
                }
            }
            button.setOnClickListener{
                if(option==0){data.showDeadNight=!data.showDeadNight;data.save()}else showNotInPlay=!showNotInPlay
                repaint.run();haptic();button.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                if(refresh){val expected=nightDrawer;postPanelAction(Runnable{if(nightDrawer===expected)render(false)},if(data.reduceMotion)0 else 200)}
            }
            val size=LinearLayout.LayoutParams(0,maxOf(dp(48f),touchSize()),1f)
            if(option!=0)size.leftMargin=dp(6f);host.addView(button,size)
        }
        host.addOnLayoutChangeListener {_,_,_,_,_,_,_,_,_->
            val available=buttons.minOf{it.width-it.paddingLeft-it.paddingRight}
            if(available<=0)return@addOnLayoutChangeListener
            val nominal=12*resources.displayMetrics.density*uiScale();val paint=Paint(buttons[1].paint).apply{textSize=nominal}
            val needed=if(compactLines)maxOf(paint.measureText("Not in"),paint.measureText("play ✓"),paint.measureText("play ○"))
                else maxOf(paint.measureText("Not in play  ✓"),paint.measureText("Not in play  ○"))
            val size=minOf(nominal,nominal*(available-dp(3f))/maxOf(1f,needed))
            for(button in buttons)if(kotlin.math.abs(button.textSize-size)>.1f)button.setTextSize(TypedValue.COMPLEX_UNIT_PX,size)
        }
        host
    }
    private fun bottomControls(tabs:AnimatedSegments,filters:LinearLayout,sideCompact:Boolean,landscapeSplit:Boolean):LinearLayout=with(h){
        val outer=vertical();outer.tag="night-bottom-controls";outer.gravity=Gravity.CENTER_HORIZONTAL
        outer.setPadding(0,dp(5f),if(landscapeSplit)0 else PanelScrollbars.gutterPx(outer),dp(3f))
        val group=LinearLayout(this);group.orientation=if(sideCompact)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        group.gravity=Gravity.CENTER
        val height=maxOf(dp(48f),touchSize())
        if(sideCompact){
            val first=LinearLayout.LayoutParams(0,height,1f);val second=LinearLayout.LayoutParams(0,height,1f)
            second.leftMargin=dp(6f);group.addView(tabs,first);group.addView(filters,second)
        } else {
            group.addView(tabs,LinearLayout.LayoutParams(-1,height));val second=LinearLayout.LayoutParams(-1,height)
            second.topMargin=dp(5f);group.addView(filters,second)
        }
        outer.addView(group,LinearLayout.LayoutParams(-1,-2));outer
    }
    fun render(animate:Boolean):Unit=with(h){
        val previousY=if(!animate)nightScroll?.scrollY?:0 else 0
        var previousNight=nightDrawer
        if(previousNight!=null&&animate){
            (previousNight.parent as? ViewGroup)?.removeView(previousNight);previousNight=null
        }
        previousNight?.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val drawer=vertical();drawer.setPadding(dp(12f),dp(8f),folderContentRightInset(),dp(8f))
        val viewport=mountFolder("Night",drawer,Runnable{open()});previousNight?.let{PullStackOrder.inherit(viewport,it)};nightDrawer=viewport
        val moving=movingFolder(viewport);val travel=folderTravel("Night",viewport)
        val landscapeSplit=!adaptiveGrim()&&landscape()&&!edgeVertical("Night")&&edgeSlots.containsKey("Night")
        var split:LinearLayout?=null;var compactReverse=false;var headerHost=drawer
        if(landscapeSplit){
            split=row();headerHost=vertical();var toolWidth=dp(156f);var toolGap=dp(8f)
            if(compactHorizontalNight("Night")){
                val slot=edgeSlots["Night"]!!;val railW=pullRailWidth();val pad=dp(6f);val reserve=pullExtent()
                val left=slot.x-pad;val right=railW-slot.x-slot.size-pad;var dl=pad;var dr=pad
                if(left>=touchSize()*2+dp(10f)&&right>=touchSize()*2+dp(10f)){
                    compactReverse=right<left;toolWidth=minOf(left,right)-pad;toolGap=slot.size+2*pad
                } else if(left<right){
                    dl=slot.x+slot.size+pad;toolWidth=maxOf(dp(100f),minOf(dp(156f),(railW-dl-dr)/2))
                } else {
                    dr=railW-slot.x+pad;toolWidth=maxOf(dp(100f),minOf(dp(156f),(railW-dl-dr)/2))
                }
                val side=edgeFor("Night")
                drawer.setPadding(dl,pad+(if(side==FourEdgePacking.BOTTOM)reserve else 0),dr,pad+(if(side==FourEdgePacking.TOP)reserve else 0))
            }
            val tools=LinearLayout.LayoutParams(toolWidth,-1)
            if(compactReverse)tools.leftMargin=toolGap else tools.rightMargin=toolGap
            split.addView(headerHost,tools);drawer.addView(split,LinearLayout.LayoutParams(-1,0,1f))
        }
        val head=row();val title=title(if(landscapeSplit)"Night" else "Night Order",18f)
        if(landscapeSplit){title.contentDescription="Night order";fitLine(title,10f,18f)}
        head.addView(title,LinearLayout.LayoutParams(0,-2,1f));bindFolderHandle(title,"Night",Runnable{open()})
        val settings=vectorButton("settings","Night order settings",Runnable{NightOrderPreferences.open(this,Runnable{if(nightDrawer!=null)render(false)})})
        settings.tag="night-order-settings"
        appendControl(head,settings,48,48,4)
        if(adaptiveGrim()||!visiblePullTab("Night"))
            appendControl(head,vectorButton(if(adaptiveGrim())"x" else edgeArrow("Night",true),"Close Night order",Runnable{open()}),48,48,4)
        val compactNight=resources.configuration.screenHeightDp<500
        val inspectorDp=grimInspectorWidth()/(resources.displayMetrics.density*layoutScale())
        val tightSide=if(adaptiveGrim())inspectorDp<380 else compactHorizontalNight("Night")||
            edgeVertical("Night")&&edgeSlots.containsKey("Night")&&pullRailWidth()<dp(430f)
        val narrowNight=tightSide||(if(adaptiveGrim())inspectorDp else resources.configuration.screenWidthDp/layoutScale())<=390
        val sideCompact=compactNight&&!landscapeSplit&&!adaptiveGrim()
        add(headerHost,head,-1,48,5)
        if(landscapeSplit){title.contentDescription="Night order";viewport.contentDescription="Night order"}
        val tabs=AnimatedSegments(this,if(tightSide||landscapeSplit||sideCompact)arrayOf("First\nNight","Other\nNights") else arrayOf("First Night","Other Nights"),
            null,if(nightReferenceFirst)0 else 1,IntConsumer{i->nightReferenceFirst=i==0;render(false)})
            .setContentDescriptions(arrayOf("First night","Other nights")).setSelectionActionAfterAnimation(true)
        tabs.tag="night-phase-toggle"
        if(tightSide||landscapeSplit||sideCompact)for(i in 0 until tabs.childCount){
            (tabs.getChildAt(i) as? TextView)?.let{it.setSingleLine(false);it.maxLines=2}
        }
        val filters=filterRow(true);filters.tag="night-filter-toggle"
        val controls=bottomControls(tabs,filters,sideCompact,landscapeSplit)
        val list=vertical();val first=nightReferenceFirst;val meta=GrimoireData.meta(data.publicScript)
        val checkNight=if(first)1 else maxOf(2,data.day)
        val checked=data.nightDone.optJSONObject(checkNight.toString())?:JSONObject()
        val boot=meta.optJSONArray("bootlegger")
        if(boot!=null&&boot.length()>0){
            val b=text("Bootlegger rules · Script",12f,GOLD,false);b.setOnClickListener{reference()};add(list,b,-1,36,5)
        }
        val options=NightOrderPreferences.read(this)
        val plan=NightChecklist.plan(data,first,showNotInPlay)
        val steps=plan.steps.filter{options.includes(it.id)}
        val widthDp=if(adaptiveGrim())inspectorDp else resources.configuration.screenWidthDp/layoutScale()
        // Reading columns in fitted mode keep the wake order top-to-bottom, not a tile grid.
        val columns=options.mode==NightOrderPreferences.FIT&&widthDp>=640&&!landscapeSplit&&steps.size>=6
        if(columns){
            val reading=row();val firstColumn=vertical();val secondColumn=vertical()
            reading.addView(firstColumn,LinearLayout.LayoutParams(0,-2,1f))
            val secondParams=LinearLayout.LayoutParams(0,-2,1f);secondParams.leftMargin=dp(8f);reading.addView(secondColumn,secondParams)
            val splitAt=(steps.size+1)/2
            for((i,step) in steps.withIndex())addStep(if(i<splitAt)firstColumn else secondColumn,step,checked,checkNight,false,true,options.mode,i+1)
            add(list,reading,-1,-2,0)
        }else for((i,step) in steps.withIndex())addStep(list,step,checked,checkNight,tightSide,narrowNight,options.mode,i+1)
        if(steps.isEmpty()&&plan.discretion.isEmpty())add(list,text("No wake steps match these filters.",13f,MUTED,false),-1,-2,8)
        for(discretion in plan.discretion)
            add(list,text(discretion.role.name+" · Storyteller discretion\n"+NightChecklist.instruction(discretion.note,discretion.role),12f,MUTED,false),-1,-2,8)
        val newScroll=scroll(list);nightScroll=newScroll
        if(landscapeSplit){
            val container=split!!
            container.addView(newScroll,if(compactReverse)0 else container.childCount,LinearLayout.LayoutParams(0,-1,1f))
            headerHost.addView(View(this),LinearLayout.LayoutParams(-1,0,1f));headerHost.addView(controls,LinearLayout.LayoutParams(-1,-2))
        }else{drawer.addView(newScroll,LinearLayout.LayoutParams(-1,0,1f));drawer.addView(controls,LinearLayout.LayoutParams(-1,-2))}
        val priorNight=previousNight
        newScroll.post{
            if(nightDrawer!==viewport){(priorNight?.parent as? ViewGroup)?.removeView(priorNight);return@post}
            newScroll.scrollTo(0,previousY);(priorNight?.parent as? ViewGroup)?.removeView(priorNight)
            if(priorNight!=null&&!data.reduceMotion){list.alpha=.82f;list.translationY=dp(3f).toFloat();list.animate().alpha(1f).translationY(0f).setDuration(160).start()}
        }
        if(isPanelFolderDragging())setMovingOffset("Night",moving,travel)
        else if(animate&&!data.reduceMotion){
            setMovingOffset("Night",moving,travel)
            moving!!.animate().translationX(0f).translationY(0f).setDuration(220)
                .setUpdateListener{updatePullOcclusion()}.withEndAction{updatePullOcclusion()}.start()
        }
        refreshFolders()
    }

    private fun seatName(p:GrimoireData.Player)="#"+(h.data.players.indexOf(p)+1)+" "+p.name+(if(p.dead)" \u2022 Dead" else "")

    private fun seatControl(p:GrimoireData.Player,label:String):TextView=with(h){
        val ink=if(p.dead)MUTED else GOLD
        val seat=text(seatName(p),11f,ink,false)
        seat.setCompoundDrawables(null,null,IconGlyph.drawable(this,"chevron-right",ink,16),null)
        seat.compoundDrawablePadding=dp(5f);seat.setPadding(dp(7f),0,dp(5f),0)
        seat.gravity=Gravity.CENTER_VERTICAL;seat.maxLines=2;seat.ellipsize=TextUtils.TruncateAt.END
        seat.minHeight=maxOf(dp(44f),touchSize());seat.isFocusable=true;seat.isClickable=true
        seat.contentDescription="$label \u2022 ${seatName(p)}, open player"
        seat.setOnClickListener{val index=data.players.indexOf(p);if(index>=0)openPlayer(index)}
        seat.background=actionSurface(android.graphics.Color.TRANSPARENT,0,8f,ink);pressFeedback(seat)
        if(p.dead)seat.tag="night-dead-seat"
        seat
    }

    /** Readable physical reminder previews. Each occurrence is resolved in the
     * same order as the instruction, including the Po's alternative attacks.
     * Tapping a preview deliberately asks where to place it; never a one-tap
     * checklist or game-state mutation. */
    private fun reminderHints(role:GrimoireData.Role,instruction:String,first:Boolean,dead:Boolean):View?=with(h){
        val labels=NightReminderHints.resolve(instruction,role,first).filterNotNull()
        if(labels.isEmpty())return@with null
        val scroller=HorizontalScrollView(this).apply{tag="night-reminder-hints-${role.id}";isHorizontalScrollBarEnabled=false;isFillViewport=false;clipToPadding=false}
        val strip=row();strip.gravity=Gravity.CENTER_VERTICAL
        for((index,label) in labels.withIndex()){
            val tile=vertical().apply{
                gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(3f),dp(2f),dp(3f),dp(2f))
                background=actionSurface(android.graphics.Color.TRANSPARENT,0,8f,if(dead)MUTED else GOLD)
                tag="night-reminder-${role.id}-$index";isFocusable=true;isClickable=true
                contentDescription="Place ${role.name} reminder $label"
            }
            val preview=GrimoireData.Reminder(label,role.id,0xffd9c89b.toInt())
            val chip=GrimoireBoard.Chip(this,data,preview,-1,-1,role).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;isFocusable=false;isClickable=false
                if(dead)alpha=.62f
            }
            val side=maxOf(dp(48f),touchSize())
            tile.addView(chip,LinearLayout.LayoutParams(side,side))
            add(tile,text(label,10f,if(dead)MUTED else TEXT,false).apply{
                gravity=Gravity.CENTER;maxLines=2;includeFontPadding=false
            },-1,-2,0)
            tile.setOnClickListener{placeReminder(role,label)}
            pressFeedback(tile)
            strip.addView(tile,LinearLayout.LayoutParams(maxOf(dp(64f),side+dp(8f)),-2).apply{rightMargin=dp(4f)})
        }
        scroller.addView(strip,FrameLayout.LayoutParams(-2,-2));scroller
    }

    private fun placeReminder(role:GrimoireData.Role,label:String)=with(h){
        if(label !in role.reminders)return@with
        val seats=data.players.map{it.uid to it.name}
        val choices=arrayOf("Loose reminders")+seats.mapIndexed{i,p->"#${i+1} ${p.second}"}.toTypedArray()
        chooseSheet("Place $label",choices,{selected->
            val owner=if(selected==0)-1 else seats.getOrNull(selected-1)?.first?.let{uid->data.players.indexOfFirst{it.uid==uid}}?:-1
            // Never silently place on a different player if seats changed.
            if(selected!=0&&owner<0){toast("That seat is no longer available");dismissUserSheet();return@chooseSheet}
            data.checkpoint()
            val reminder=GrimoireData.Reminder(label,role.id,0xffd9c89b.toInt())
            reminder.inGutter=owner<0&&uiPersonalization.reminderGutterMode()!="off"&&uiPersonalization.reminderGutterOpen()
            reminderList(owner).add(reminder);ReminderCatalog.remember(data,reminder);data.save()
            board?.let{it.reload();if(reminder.inGutter)it.goToLatestGutterPage();if(owner>=0)it.burstForPlayer(owner)}
            dismissUserSheet();haptic();toast("Reminder added")
        },Runnable{})
    }

    /** Same completion logic in all views; compact views change layout only, never wake semantics. */
    private fun addStep(list:LinearLayout,step:NightChecklist.Step,checked:JSONObject,checkNight:Int,tightSide:Boolean,narrowNight:Boolean,mode:Int,rank:Int)=with(h){
        val id=step.id;val role=step.role;val label=step.label
        val players=step.visible;val allMatching=step.all
        val compact=mode!=NightOrderPreferences.CARDS
        val dead=players.isNotEmpty()&&players.all{it.dead}
        val headingInk=if(dead)MUTED else GOLD
        val bodyInk=if(dead)MUTED else TEXT
        val fill=if(dead)MainActivity.blend(PANEL,SURFACE,.75f) else if(compact)SURFACE else PANEL
        val radius=if(compact)7f else 14f
        val complete=NightChecklist.groupComplete(checked,id,players)
        val card=card();card.background=bg(fill,if(complete)0x6692a774 else LINE,radius)
        card.tag=if(dead)"night-dead-step" else "night-step-$id"
        if(compact)card.setPadding(dp(6f),dp(4f),dp(6f),dp(3f))
        val line=row();line.gravity=Gravity.CENTER_VERTICAL
        val artSize=if(compact)36 else 48
        if(compact){
            val sequence=text(rank.toString(),11f,MUTED,false);sequence.gravity=Gravity.CENTER;sequence.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            line.addView(sequence,lp(19,artSize))
        }
        if(role!=null){
            val art=ImageView(this)
            art.setImageBitmap(data.roleArtAt(role,if(role.evil())"evil" else "good",dp(if(compact)32f else 40f)))
            if(art.drawable==null)RoleArtwork.watch(art,data,role)
            (art.drawable as? BitmapDrawable)?.apply{isFilterBitmap=true;setAntiAlias(true)}
            art.scaleType=ImageView.ScaleType.FIT_CENTER;art.tag="v8-role-art"
            ArtworkDesaturation.apply(art,data.grayscaleIcons,dead)
            if(dead)art.alpha=.65f
            art.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            art.contentDescription=if(step.unseated!=null)"Read ${role.name}, unseated token" else "Read ${role.name} character";art.isFocusable=true;art.isClickable=true
            art.setOnClickListener{if(step.unseated!=null)selectUnseated(step.unseated.uid) else showPanelCharacter(role)}
            val hit=maxOf(touchSize(),dp(artSize.toFloat()))
            val pad=if(compact)maxOf(0,(hit-dp(artSize.toFloat()))/2) else 0
            art.setPadding(pad,pad,pad,pad);line.addView(art,LinearLayout.LayoutParams(hit,hit))
        }else{
            val glyph=when(id){"dusk"->"moon";"dawn"->"sun";"minioninfo"->"users";else->"shield"}
            val icon=text("",18f,GOLD,false);IconGlyph.apply(icon,glyph,GOLD,if(compact)20 else 24,false);line.addView(icon,lp(artSize,artSize))
        }
        val mark=pill("",false,Runnable{});mark.tag="night-complete-$id";mark.setPadding(0,0,0,0)
        decorateMark(mark,complete,label,false)
        val seatMarks=LinkedHashMap<GrimoireData.Player,TextView>()
        val refreshMarks=Runnable{
            val done=NightChecklist.groupComplete(checked,id,players)
            decorateMark(mark,done,label,true)
            for((p,button) in seatMarks)decorateMark(button,NightChecklist.seatComplete(checked,id,p),label+" \u2022 "+p.name,true)
            transitionSurface(card,bg(fill,if(done)0x6692a774 else LINE,radius))
        }
        fun commit(changed:List<GrimoireData.Player>,done:Boolean,control:View){
            haptic();NightChecklist.setSeats(checked,id,allMatching,changed,done)
            GrimoireData.put(data.nightDone,checkNight.toString(),checked);data.save();refreshMarks.run()
            control.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        }
        mark.setOnClickListener{commit(players,!NightChecklist.groupComplete(checked,id,players),mark)}
        val roleTitle=if(step.unseated!=null&&role!=null)role.name else label
        val headingSize=if(compact)13f else 14f
        val heading=title(roleTitle,headingSize);heading.setTextColor(headingInk)
        heading.setSingleLine(false);heading.maxLines=2;heading.gravity=Gravity.CENTER_VERTICAL
        heading.ellipsize=TextUtils.TruncateAt.END
        if((compact||tightSide)&&role!=null&&!roleTitle.contains(' '))fitLine(heading,9.5f,headingSize)
        if(role!=null){
            TravellerInk.name(heading,role,roleTitle);heading.tag="night-role-$id";heading.contentDescription="Read ${role.name} character"
            heading.minHeight=maxOf(touchSize(),dp(48f));heading.isFocusable=true
            heading.setOnClickListener{if(step.unseated!=null)selectUnseated(step.unseated.uid) else showPanelCharacter(role)}
        }
        val single=players.singleOrNull()?.takeIf{allMatching.size==1}
        // On narrow FIT panels the three large touch targets otherwise leave
        // only a few characters of width for a role name. Use the existing
        // second line for the seat/identity and move the info target beside it.
        val fitDetail=mode==NightOrderPreferences.FIT&&role!=null&&(tightSide||narrowNight)
            &&(single!=null||step.unseated!=null||roleTitle.length>=12)
        val detailRow=if(fitDetail)row().apply{gravity=Gravity.CENTER_VERTICAL}else null
        val textBlock=vertical();textBlock.gravity=Gravity.CENTER_VERTICAL
        // Keep the role and its lone seat adjacent on roomy rows; compact rails stack them to avoid clipping.
        if(single!=null&&!fitDetail&&(!narrowNight&&!tightSide||mode==NightOrderPreferences.FIT&&!tightSide)){
            val identification=row();identification.gravity=Gravity.CENTER_VERTICAL
            identification.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
            val seat=seatControl(single,label);val params=LinearLayout.LayoutParams(0,-2,1f);params.leftMargin=dp(8f)
            identification.addView(seat,params);add(textBlock,identification,-1,-2,0)
        }else{
            add(textBlock,heading,-1,-2,0)
            if(step.unseated!=null&&role!=null){
                val identity=text(label.removePrefix(role.name).trim().trimStart('·').trim(),11f,MUTED,false)
                identity.includeFontPadding=false;identity.gravity=Gravity.CENTER_VERTICAL
                if(detailRow!=null)detailRow.addView(identity,LinearLayout.LayoutParams(0,-2,1f))
                else add(textBlock,identity,-1,-2,3)
            }
            if(single!=null){
                val seat=seatControl(single,label)
                if(detailRow!=null)detailRow.addView(seat,LinearLayout.LayoutParams(0,-2,1f))
                else add(textBlock,seat,-1,-2,0)
            }
        }
        val nameParams=LinearLayout.LayoutParams(0,-2,1f);nameParams.leftMargin=dp(if(compact)3f else 5f)
        // Even a slim portrait inspector has room for the art and completion
        // targets beside the two-line role/seat block. A separate header row
        // wastes a complete touch target's height on every waking player.
        line.addView(textBlock,nameParams)
        appendControl(line,mark,48,48,4);add(card,line,-1,-2,if(compact)1 else 3)
        if(!compact)insetDivider(card,4)
        val first=checkNight==1
        val instruction=text(NightReminderHints.format(step.instruction,role,first),if(mode==NightOrderPreferences.FIT)11f else if(compact)11.5f else 12f,bodyInk,false)
        val hints=role?.let{reminderHints(it,step.instruction,first,dead)}
        instruction.tag="night-instruction-$id"
        if(mode==NightOrderPreferences.FIT){
            // The role name always opens its reference. A distinct labeled
            // disclosure expands only the wake instruction in compact mode.
            instruction.visibility=View.GONE;hints?.visibility=View.GONE
            val separate=(tightSide&&landscape())||resources.configuration.screenWidthDp/layoutScale()<335
            val expand=if(separate)pill("Instructions",false,Runnable{}) else vectorButton("info","Show night instruction",Runnable{})
            expand.background=actionSurface(android.graphics.Color.TRANSPARENT,0,8f,headingInk);pressFeedback(expand)
            expand.tag="night-instruction-disclosure-$id"
            expand.setSingleLine(true);expand.textSize=11f;expand.setPadding(dp(5f),0,dp(5f),0)
            fun disclosure(){
                val expanded=instruction.visibility==View.VISIBLE
                expand.contentDescription="$label, ${if(expanded)"hide" else "show"} night instruction"
                expand.text=if(separate){if(expanded)"Hide instructions" else "Instructions"}else ""
                IconGlyph.apply(expand,"info",if(expanded)TEAL else headingInk,if(separate)16 else 20,separate)
                if(Build.VERSION.SDK_INT>=26)expand.tooltipText=if(expanded)"Hide instruction" else "Show instruction"
                if(Build.VERSION.SDK_INT>=30)expand.stateDescription=if(expanded)"Expanded" else "Collapsed"
            }
            disclosure()
            expand.setOnClickListener{
                val visible=if(instruction.visibility==View.VISIBLE)View.GONE else View.VISIBLE
                instruction.visibility=visible;hints?.visibility=visible;disclosure()
            }
            val hit=maxOf(touchSize(),dp(48f))
            if(detailRow!=null){
                if(detailRow.childCount==0)detailRow.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
                detailRow.addView(expand,LinearLayout.LayoutParams(if(separate)dp(120f) else hit,hit).apply{leftMargin=dp(4f)})
                add(card,detailRow,-1,-2,2)
            }else if(separate)card.addView(expand,LinearLayout.LayoutParams(-1,hit).apply{bottomMargin=dp(3f)})
            else line.addView(expand,line.indexOfChild(mark),LinearLayout.LayoutParams(hit,hit).apply{leftMargin=dp(4f)})
        }
        add(card,instruction,-1,-2,if(compact)2 else 4)
        hints?.let{add(card,it,-1,-2,if(compact)1 else 3)}
        if(single==null)for(p in players){
            val seatLabel=seatControl(p,label)
            if(allMatching.size>1){
                val child=row();val seatTouch=maxOf(dp(48f),touchSize())
                child.addView(seatLabel,LinearLayout.LayoutParams(0,seatTouch,1f))
                val individual=pill("",false,Runnable{});individual.setPadding(0,0,0,0)
                decorateMark(individual,NightChecklist.seatComplete(checked,id,p),label+" \u2022 "+p.name,false)
                if(p.dead)individual.alpha=.8f
                seatMarks[p]=individual;individual.setOnClickListener{commit(listOf(p),!NightChecklist.seatComplete(checked,id,p),individual)}
                val markParams=LinearLayout.LayoutParams(seatTouch,seatTouch);markParams.leftMargin=dp(3f)
                child.addView(individual,markParams)
                val rowParams=LinearLayout.LayoutParams(-1,seatTouch);rowParams.bottomMargin=dp(1f);card.addView(child,rowParams)
            }else add(card,seatLabel,-1,-2,1)
        }
        // Only dedicated completion controls alter the checklist.
        add(list,card,-1,-2,if(compact)2 else 6)
    }
}
