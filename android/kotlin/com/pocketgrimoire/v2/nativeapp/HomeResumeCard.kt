package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.text.TextUtils
import android.util.TypedValue
import kotlin.math.abs
import kotlin.math.hypot

/** Shared resume card, including the reversible swipe affordance. */
internal object HomeResumeCard {
    @JvmStatic fun create(h:MainActivity):View = with(h){
        val card=FrameLayout(h).apply{clipChildren=true;background=h.bg(MainActivity.RED,0,16f);clipToOutline=true}
        val delete=pill("Delete",false){
            val town=townUi;if(town?.linked()==true)town.endLinkedGame()
            else confirm("End this game without saving? The current game will be cleared. Existing saved games will stay unchanged."){finishEndGame(false)}
        }
        delete.setTextColor(-1);delete.setBackgroundColor(Color.TRANSPARENT);delete.setPadding(h.dp(6f),0,h.dp(10f),0)
        IconGlyph.apply(delete,"trash-2",-1,18,true);delete.contentDescription="Delete current game"
        card.addView(delete,FrameLayout.LayoutParams(h.dp(104f),-1,Gravity.RIGHT));delete.visibility=View.INVISIBLE
        val resume=row().apply{setPadding(h.dp(10f),h.dp(8f),h.dp(10f),h.dp(8f));gravity=Gravity.CENTER_VERTICAL;background=h.bg(MainActivity.RAISED,MainActivity.GOLD,16f)}
        val window=AdaptiveWindow.of(h);val adaptive=adaptiveHomeDesk(window)
        val short=adaptive&&window.heightDp<480;val compact=adaptive&&adaptiveHomeLeftPx(window)/window.density/layoutScale()<330
        if(short)resume.setPadding(h.dp(5f),Math.round(5*window.density),h.dp(5f),Math.round(5*window.density))
        if(!compact)resume.addView(ScriptIdentity.logo(h,data.scriptName),lp(68,60))
        val detail=vertical();val heading=h.title(if(short)"Resume game" else "Current game",18f)
        val narrow=adaptive||window.widthDp/uiScale()<365
        if(narrow){fitMeasuredHeading(heading,if(short)12f else 18f);heading.setHorizontallyScrolling(false)}else fitLine(heading,12f,18f)
        if(short)detail.addView(heading,LinearLayout.LayoutParams(-1,Math.round(25*window.density)))else add(detail,heading,-1,28,3)
        val seatMeta=data.players.size.toString()+" seat"+(if(data.players.size==1)"" else "s")
        val duration=GrimoireData.durationLabel(data.activeDurationMillis())
        var line=if(sheetWidthEstimateDp()<340)seatMeta else "$seatMeta · ${data.scriptName}"
        if(duration.isNotEmpty())line+=" · $duration"
        val meta=h.text(line,12f,MainActivity.TEXT,false)
        meta.contentDescription=data.scriptName+" · "+seatMeta+(if(duration.isEmpty())"" else " · $duration")
        if(narrow){meta.text=if(short)data.scriptName else if(adaptive)data.scriptName+" · "+seatMeta else line;meta.maxLines=2;meta.ellipsize=TextUtils.TruncateAt.END;meta.setTextSize(TypedValue.COMPLEX_UNIT_PX,11.5f*resources.displayMetrics.density*uiScale())}
        else fitLine(meta,9f,12f)
        if(short){fitTwoLines(meta,9f,11f);meta.setHorizontallyScrolling(false);detail.addView(meta,LinearLayout.LayoutParams(-1,Math.round(33*window.density)))}else add(detail,meta,-1,if(narrow)34 else 24,0)
        resume.addView(detail,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=if(compact)0 else h.dp(8f)})
        resume.addView(ImageView(h).apply{setImageDrawable(IconGlyph.drawable(h,"chevron-right",MainActivity.GOLD,22))},lp(26,26))
        resume.contentDescription="Current game";resume.setOnClickListener{resumeExistingGame()}
        card.addView(resume,FrameLayout.LayoutParams(-1,-1));delete.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        resume.setOnTouchListener(object:View.OnTouchListener{
            var x=0f;var y=0f;var offset=0f;var swipe=false
            override fun onTouch(v:View,e:MotionEvent):Boolean{
                val action=e.actionMasked
                if(action==MotionEvent.ACTION_DOWN){resume.animate().cancel();x=e.rawX;y=e.rawY;offset=resume.translationX;swipe=false;return true}
                val dx=e.rawX-x;val dy=e.rawY-y
                if(action==MotionEvent.ACTION_MOVE){
                    if(!swipe&&abs(dx)>h.dp(10f)&&abs(dx)>abs(dy)*1.3f){swipe=true;delete.visibility=View.VISIBLE;v.parent.requestDisallowInterceptTouchEvent(true)}
                    if(swipe)resume.translationX=maxOf(-h.dp(104f).toFloat(),minOf(0f,offset+dx));return true
                }
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                    v.parent.requestDisallowInterceptTouchEvent(false)
                    if(swipe){
                        val target=if(action==MotionEvent.ACTION_CANCEL)offset else if(resume.translationX<-h.dp(52f))(-h.dp(104f)).toFloat() else 0f
                        delete.importantForAccessibility=if(target<0)View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        if(data.reduceMotion){resume.translationX=target;if(target==0f)delete.visibility=View.INVISIBLE}
                        else resume.animate().translationX(target).setDuration(160).withEndAction{if(resume.translationX==0f)delete.visibility=View.INVISIBLE}.start()
                    }else if(action==MotionEvent.ACTION_UP&&hypot(dx.toDouble(),dy.toDouble())<h.dp(10f)){
                        if(offset<0){resume.translationX=0f;delete.visibility=View.INVISIBLE;delete.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}else v.performClick()
                    }
                }
                return true
            }
        })
        resume.accessibilityDelegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo){super.onInitializeAccessibilityNodeInfo(host,info);info.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1085601,"Reveal delete action"))}
            override fun performAccessibilityAction(host:View,action:Int,args:Bundle?):Boolean{
                if(action==0x1085601){resume.translationX=-h.dp(104f).toFloat();delete.visibility=View.VISIBLE;delete.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES;return true}
                return super.performAccessibilityAction(host,action,args)
            }
        }
        card
    }
}
