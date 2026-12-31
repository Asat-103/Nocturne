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
import com.pocketgrimoire.v2.nativeapp.MainActivity.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.TEAL
import com.pocketgrimoire.v2.nativeapp.MainActivity.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.ON_ACCENT
import com.pocketgrimoire.v2.nativeapp.MainActivity.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.MUTED

/** Native Night order UI. Pull rail and activity lifecycle remain host-owned;
 * row planning, completion, filter UI, layout and in-place mark changes are here. */
class NightPanelController(private val h:MainActivity){
    fun open():Unit=with(h){
        if(adaptiveGrim()&&data.covered)return@with
        if(nightDrawer!=null){val old=nightDrawer;nightDrawer=null;closeFolder(old,true);refreshFolders();return@with}
        if(notesDrawer!=null){closeFolder(notesDrawer,false);notesDrawer=null}
        nightOnlyCurrent=true;nightReferenceFirst=data.day==1;render(true)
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
            val title=if(option==0)"Dead" else "Not in play"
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
                button.text=if(compactLines)(if(option==0)"Dead\n" else "Not in\nplay ")+(if(selected)"✓" else "○")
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
        val viewport=mountFolder("Night",drawer,Runnable{open()});nightDrawer=viewport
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
        val head=row();val title=title(if(landscapeSplit)"Night" else "Night order",18f)
        if(landscapeSplit){title.contentDescription="Night order";fitLine(title,10f,18f)}
        head.addView(title,LinearLayout.LayoutParams(0,-2,1f));bindFolderHandle(title,"Night",Runnable{open()})
        if(adaptiveGrim()||!visiblePullTab("Night"))
            appendControl(head,vectorButton(if(adaptiveGrim())"x" else edgeArrow("Night",true),"Close Night order",Runnable{open()}),48,48,0)
        val compactNight=resources.configuration.screenHeightDp<500
        val tightSide=if(adaptiveGrim())grimPhysicalWidthDp()<360 else compactHorizontalNight("Night")||
            edgeVertical("Night")&&edgeSlots.containsKey("Night")&&pullRailWidth()<dp(430f)
        val narrowNight=tightSide||(if(adaptiveGrim())grimPhysicalWidthDp().toFloat() else resources.configuration.screenWidthDp/layoutScale())<=390
        val sideCompact=compactNight&&!landscapeSplit&&!adaptiveGrim()
        if(!landscapeSplit)add(headerHost,head,-1,if(sideCompact&&visiblePullTab("Night"))40 else 48,5)
        else{title.contentDescription="Night order";viewport.contentDescription="Night order"}
        val tabs=AnimatedSegments(this,if(tightSide||landscapeSplit||sideCompact)arrayOf("First","Other") else arrayOf("First night","Other nights"),
            null,if(nightReferenceFirst)0 else 1,IntConsumer{i->nightReferenceFirst=i==0;render(false)})
            .setContentDescriptions(arrayOf("First night","Other nights")).setSelectionActionAfterAnimation(true)
        tabs.tag="night-phase-toggle"
        val filters=filterRow(true);filters.tag="night-filter-toggle"
        val controls=bottomControls(tabs,filters,sideCompact,landscapeSplit)
        val list=vertical();val first=nightReferenceFirst;val meta=GrimoireData.meta(data.publicScript)
        val checkNight=if(first)1 else maxOf(2,data.day)
        val checked=data.nightDone.optJSONObject(checkNight.toString())?:JSONObject()
        val boot=meta.optJSONArray("bootlegger")
        if(boot!=null&&boot.length()>0){
            val b=text("Bootlegger rules · Script",12f,GOLD,false);b.setOnClickListener{reference()};add(list,b,-1,36,5)
        }
        val plan=NightChecklist.plan(data,first,showNotInPlay)
        for(step in plan.steps)addStep(list,step,checked,checkNight,tightSide,narrowNight)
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

    private fun seatName(p:GrimoireData.Player)="#"+(h.data.players.indexOf(p)+1)+" "+p.name+(if(p.dead)" • Dead" else "")
    private fun addStep(list:LinearLayout,step:NightChecklist.Step,checked:JSONObject,checkNight:Int,tightSide:Boolean,narrowNight:Boolean)=with(h){
        val id=step.id;val role=step.role;val label=step.label;val reminder=step.instruction
        val players=step.visible;val allMatching=step.all
        val card=card();card.background=bg(PANEL,if(NightChecklist.groupComplete(checked,id,players))0x6692a774 else LINE,14f)
        val line=row()
        if(role!=null){
            val art=ImageView(this)
            art.setImageBitmap(data.roleArtAt(role,if(role.evil())"evil" else "good",dp(40f)))
            if(art.drawable==null)RoleArtwork.watch(art,data,role)
            (art.drawable as? BitmapDrawable)?.apply{isFilterBitmap=true;setAntiAlias(true)}
            art.scaleType=ImageView.ScaleType.FIT_CENTER;art.tag="v8-role-art"
            if(data.grayscaleIcons)art.colorFilter=GrimoireBoard.MONO
            art.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            art.contentDescription="Read ${role.name} character";art.isFocusable=true;art.isClickable=true
            art.setOnClickListener{showPanelCharacter(role)};line.addView(art,lp(48,48))
        }else{
            val glyph=when(id){"dusk"->"moon";"dawn"->"sun";"minioninfo"->"users";else->"shield"}
            val icon=text("",18f,GOLD,false);IconGlyph.apply(icon,glyph,GOLD,24,false);line.addView(icon,lp(40,48))
        }
        val tx=vertical();val heading=title(label,14f)
        val mark=pill("",false,Runnable{});mark.setPadding(0,0,0,0)
        decorateMark(mark,NightChecklist.groupComplete(checked,id,players),label,false)
        val seatMarks=LinkedHashMap<GrimoireData.Player,TextView>()
        val refreshMarks=Runnable{
            val complete=NightChecklist.groupComplete(checked,id,players)
            decorateMark(mark,complete,label,true)
            for((p,button) in seatMarks)decorateMark(button,NightChecklist.seatComplete(checked,id,p),label+" · "+p.name,true)
            transitionSurface(card,bg(PANEL,if(complete)0x6692a774 else LINE,14f))
        }
        fun commit(changed:List<GrimoireData.Player>,done:Boolean,control:View){
            haptic();NightChecklist.setSeats(checked,id,allMatching,changed,done)
            GrimoireData.put(data.nightDone,checkNight.toString(),checked);data.save();refreshMarks.run()
            control.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        }
        mark.setOnClickListener{commit(players,!NightChecklist.groupComplete(checked,id,players),mark)}
        val compactSeat=narrowNight&&players.size==1&&allMatching.size==1
        if(tightSide&&(role!=null||compactHorizontalNight("Night"))){
            heading.setSingleLine(false);heading.maxLines=2;fitTwoLines(heading,10f,14f);heading.ellipsize=null;heading.contentDescription=label
            add(card,heading,-1,-2,2)
            if(compactSeat){
                val only=players[0];val name=seatName(only);val sub=text(name,11f,GOLD,false)
                sub.setSingleLine(false);sub.maxLines=2;fitTwoLines(sub,9f,11f);sub.gravity=Gravity.CENTER_VERTICAL
                sub.contentDescription="$label · $name, open player";sub.setOnClickListener{openPlayer(data.players.indexOf(only))}
                val seatP=LinearLayout.LayoutParams(0,dp(48f),1f);seatP.leftMargin=dp(4f);line.addView(sub,seatP)
            }else line.addView(View(this),LinearLayout.LayoutParams(0,dp(48f),1f))
            appendControl(line,mark,48,48,4);add(card,line,-1,48,3);insetDivider(card,4)
            add(card,text(NightChecklist.instruction(reminder,role),12f,TEXT,false),-1,-2,4)
        }else if(narrowNight){
            heading.setTextSize(TypedValue.COMPLEX_UNIT_PX,13*resources.displayMetrics.density)
            heading.maxLines=2;heading.gravity=Gravity.CENTER_VERTICAL
            val nameP=LinearLayout.LayoutParams(0,dp(if(compactSeat)56f else 48f),1f);nameP.leftMargin=dp(5f)
            if(compactSeat){
                val only=players[0];heading.setSingleLine(true);fitLine(heading,10f,13f)
                val seatHeading=vertical();seatHeading.gravity=Gravity.CENTER_VERTICAL;add(seatHeading,heading,-1,-2,0)
                val name=seatName(only);val sub=text(name,11f,GOLD,false)
                sub.setSingleLine(false);sub.maxLines=2;sub.ellipsize=TextUtils.TruncateAt.END;add(seatHeading,sub,-1,-2,0)
                seatHeading.contentDescription="$label · $name, open player";seatHeading.setOnClickListener{openPlayer(data.players.indexOf(only))}
                line.addView(seatHeading,nameP)
            }else line.addView(heading,nameP)
            appendControl(line,mark,48,48,4);add(card,line,-1,if(compactSeat)56 else 48,3)
            insetDivider(card,4);add(card,text(NightChecklist.instruction(reminder,role),12f,TEXT,false),-1,-2,4)
        }else{
            add(tx,heading,-1,-2,4);add(tx,text(NightChecklist.instruction(reminder,role),12f,TEXT,false),-1,-2,4)
        }
        for(p in players){
            if(compactSeat)continue
            val seatLabel=text(seatName(p),11f,GOLD,false)
            seatLabel.minHeight=maxOf(dp(44f),touchSize());seatLabel.gravity=Gravity.CENTER_VERTICAL
            seatLabel.setOnClickListener{openPlayer(data.players.indexOf(p))}
            val container=if(narrowNight)card else tx
            if(allMatching.size>1){
                val child=row();val seatTouch=maxOf(dp(48f),touchSize())
                child.addView(seatLabel,LinearLayout.LayoutParams(0,seatTouch,1f))
                val individual=pill("",false,Runnable{});individual.setPadding(0,0,0,0)
                decorateMark(individual,NightChecklist.seatComplete(checked,id,p),label+" · "+p.name,false)
                seatMarks[p]=individual;individual.setOnClickListener{commit(listOf(p),!NightChecklist.seatComplete(checked,id,p),individual)}
                val markParams=LinearLayout.LayoutParams(seatTouch,seatTouch);markParams.leftMargin=dp(3f)
                child.addView(individual,markParams)
                val rowParams=LinearLayout.LayoutParams(-1,seatTouch);rowParams.bottomMargin=dp(1f)
                container.addView(child,rowParams)
            }else add(container,seatLabel,-1,-2,1)
        }
        if(!narrowNight){
            line.addView(tx,LinearLayout.LayoutParams(0,-2,1f));appendControl(line,mark,48,48,4);add(card,line,-1,-2,0)
        }
        card.setOnClickListener{mark.performClick()};add(list,card,-1,-2,6)
    }
}
