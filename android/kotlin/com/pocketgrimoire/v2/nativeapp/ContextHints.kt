package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.WeakHashMap

/** Quiet, contextual shortcuts. The pointer is attached to a real, visible control;
 * no fake game state, no input interception outside the small card. */
internal object ContextHints {
    private const val ENABLED="context_hints_enabled"
    private const val SNOOZED="context_hints_snoozed_until"
    private const val SEEN="context_seen_"
    private const val LAST_SHOWN="context_hints_last_shown"
    private const val DWELL_MS=1400L
    private const val COOLDOWN_MS=180_000L
    /** Pure timing rule keeps pacing deterministic, testable and safe if the wall clock changes. */
    @JvmStatic fun ready(now:Long,lastShown:Long,stableFor:Long):Boolean = stableFor>=DWELL_MS && (lastShown<=0L || now-lastShown>=COOLDOWN_MS || now<lastShown)
    private val sessions=WeakHashMap<MainActivity,Session>()
    private data class Hint(val id:String,val title:String,val copy:String,val scene:(MainActivity)->Boolean,val target:(View)->Boolean)
    private fun label(v:View):String=(v.contentDescription?.toString()?.takeIf{it.isNotBlank()} ?: (v as? TextView)?.text?.toString()?.takeIf{it.isNotBlank()} ?: (v as? TextView)?.hint?.toString()).orEmpty().replace("\uFFFC","").replace("\u2009","").trim()
    private fun exact(vararg names:String):(View)->Boolean = {v->names.any{it.equals(label(v),true)}}
    private fun prefix(vararg names:String):(View)->Boolean = {v->names.any{label(v).startsWith(it,true)}}
    private fun tag(vararg names:String):(View)->Boolean = {v->v.tag is String && names.contains(v.tag)}
    private fun home(h:MainActivity)=h.screen=="home"&&h.activePage==null
    private fun board(h:MainActivity)=h.screen=="board"&&h.activePage==null
    private fun sheet(h:MainActivity,vararg titles:String)=titles.any{h.activePage?.caption?.equals(it,true)==true}
    private val ownHints=listOf(
        Hint("home_tiles","Your script shelf","Press and hold a tile to rearrange it. Edit tiles lets you resize the shelf.",{home(it)&&it.currentHomeTab==0},{v->v.tag=="hint-home-edit"||exact("Edit tiles")(v)}),
        Hint("scripts_search","Find a script or author","Search by script title or use @ followed by the author's name.",{home(it)&&it.currentHomeTab==1},prefix("Search for Scripts","Search scripts")),
        Hint("glossary_draft","Build a script","Make Script opens your draft. Add characters from their native reference panels.",{home(it)&&it.currentHomeTab==6},exact("Make Script","Open draft")),
        Hint("grim_add","Quick Add gestures","Hold Add, slide to a choice and release. Double-tap Add to open reminders directly.",::board,tag("dock-add")),
        Hint("grim_radial","Player shortcuts","Hold a stationary player token, slide to a shortcut and release. Moving the token first drags it instead.",::board,{v->v is GrimoireBoard.TokenView&&(v.parent as? View)?.contentDescription?.toString()?.startsWith("Seat ")==true}),
        Hint("grim_gutter","Reminder gutter","Park spare reminders here; drag them onto the board or a player whenever you need them.",::board,tag("reminder-gutter-grip","reminder-gutter-surface")),
        Hint("grim_pull","Move pull tabs","Hold a pull tab and drag it to another edge. Tap to open or close its panel.",::board,{v->label(v).startsWith("Open ")&&(label(v).endsWith(" panel")||label(v).endsWith(" drawer"))}),
        Hint("grim_cover","Cover the grimoire","Use this handle to hide the board from players. You can open other pull tabs while it is covered.",::board,prefix("Cover grimoire","Cover the grimoire","Open cover","Show grimoire")),
        Hint("reminder_custom","Make a reminder","Use Custom to write your own reminder. Drag a placed reminder toward a player to attach it.",{sheet(it,"Reminder tray","Reminder tokens")},tag("custom-reminder-add")),
        Hint("grim_finetune","Adjust the arrangement","Move the gold rotation grip or slider to choose Seat 1. Drag the diagonal grip to stretch the layout.",{sheet(it,"More","Grimoire tools")},tag("grim-arrangement-preview")),
        Hint("character_almanac","Read the almanac","Almanac brings the character’s rules, examples and Storyteller advice into one reference, with offline pages when available.",{sheet(it,"Character")},exact("Almanac")),
        Hint("town_seats","Seat order","Arrange the players' seats before the draw or when managing the game.",{home(it)&&it.currentHomeTab==5},prefix("Reorder seats","Order seats","Seat order")),
    )
    fun enabled(h:MainActivity)=FirstRunHelp.prefs(h).getBoolean(ENABLED,true)
    fun setEnabled(h:MainActivity,on:Boolean){FirstRunHelp.prefs(h).edit().putBoolean(ENABLED,on).remove(SNOOZED).apply();sessions[h]?.restart()}
    fun reset(h:MainActivity){val p=FirstRunHelp.prefs(h);val e=p.edit().putBoolean(ENABLED,true).remove(SNOOZED).remove(LAST_SHOWN);p.all.keys.filter{it.startsWith(SEEN)}.forEach(e::remove);e.apply();sessions[h]?.restart()}
    fun install(h:MainActivity){if(sessions.containsKey(h))return;val decor=h.window.decorView as? FrameLayout ?:return;Session(h,decor).also{sessions[h]=it;it.start()}}
    fun refresh(h:MainActivity){sessions[h]?.schedule()}
    fun foreground(h:MainActivity,visible:Boolean){sessions[h]?.foreground(visible)}
    private fun snooze(h:MainActivity){FirstRunHelp.prefs(h).edit().putLong(SNOOZED,System.currentTimeMillis()+86_400_000L).apply()}

    /** Coordinates are in the host window. Only non-overlapping card candidates
     * are permitted; a narrow or occluded window simply defers the hint. */
    internal data class Placement(val bounds:Rect,val side:Int)
    @JvmStatic fun position(anchor:Rect,area:Rect,w:Int,h:Int,gap:Int):Placement? {
        if(w<=0||h<=0||w>area.width()||h>area.height())return null
        val x=(anchor.centerX()-w/2).coerceIn(area.left,area.right-w)
        val y=(anchor.centerY()-h/2).coerceIn(area.top,area.bottom-h)
        val choices=listOf(Placement(Rect(x,anchor.bottom+gap,x+w,anchor.bottom+gap+h),0),Placement(Rect(x,anchor.top-gap-h,x+w,anchor.top-gap),1),Placement(Rect(anchor.right+gap,y,anchor.right+gap+w,y+h),2),Placement(Rect(anchor.left-gap-w,y,anchor.left-gap,y+h),3))
        return choices.firstOrNull{area.contains(it.bounds)&&!Rect.intersects(it.bounds,anchor)}
    }
    private class Session(val h:MainActivity,val activityDecor:FrameLayout){
        private val handler=Handler(Looper.getMainLooper())
        private var posted=false;private var resumed=false;private var visit="";private var used=false
        private var visitAt=0L;private var pendingAnchor:View?=null;private var anchorAt=0L
        private var host:FrameLayout=activityDecor;private var watch:ViewTreeObserver?=null
        private var card:HintCard?=null;private var anchor:View?=null;private var activeHint:Hint?=null
        private val listener=ViewTreeObserver.OnGlobalLayoutListener{schedule()}
        private val scrollListener=ViewTreeObserver.OnScrollChangedListener{schedule()}
        private val focusListener=ViewTreeObserver.OnWindowFocusChangeListener{schedule()}
        private val run=Runnable{posted=false;scan()}
        fun start(){activityDecor.viewTreeObserver.addOnGlobalLayoutListener(listener);activityDecor.viewTreeObserver.addOnScrollChangedListener(scrollListener);activityDecor.viewTreeObserver.addOnWindowFocusChangeListener(focusListener);activityDecor.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{override fun onViewAttachedToWindow(v:View){};override fun onViewDetachedFromWindow(v:View){stop();sessions.remove(h)}});schedule()}
        fun stop(){handler.removeCallbacks(run);posted=false;hide();watch?.takeIf{it.isAlive}?.apply{removeOnGlobalLayoutListener(listener);removeOnScrollChangedListener(scrollListener);removeOnWindowFocusChangeListener(focusListener)};activityDecor.viewTreeObserver.takeIf{it.isAlive}?.apply{removeOnGlobalLayoutListener(listener);removeOnScrollChangedListener(scrollListener);removeOnWindowFocusChangeListener(focusListener)}}
        fun restart(){hide();used=false;visit="";pendingAnchor=null;visitAt=SystemClock.uptimeMillis();schedule()}
        fun foreground(visible:Boolean){resumed=visible;pendingAnchor=null;visit="";visitAt=SystemClock.uptimeMillis();if(visible)schedule()else{handler.removeCallbacks(run);posted=false;hide()}}
        fun schedule(delay:Long=360L){if(posted||h.isDestroyed||h.isFinishing)return;posted=true;handler.postDelayed(run,delay)}
        private fun hide(){card?.let{(it.parent as? ViewGroup)?.removeView(it)};card=null;anchor=null;activeHint=null}
        private fun selectHost():FrameLayout = (h.sheet?.window?.decorView as? FrameLayout) ?: activityDecor
        private fun scan(){
            if(!resumed||h.isDestroyed||h.isFinishing||!activityDecor.isAttachedToWindow||activityDecor.windowVisibility!=View.VISIBLE)return
            val p=FirstRunHelp.prefs(h);val next=selectHost()
            if(next!==host){hide();watch?.takeIf{it.isAlive}?.apply{removeOnGlobalLayoutListener(listener);removeOnScrollChangedListener(scrollListener);removeOnWindowFocusChangeListener(focusListener)};host=next;watch=if(next===activityDecor)null else next.viewTreeObserver.also{it.addOnGlobalLayoutListener(listener);it.addOnScrollChangedListener(scrollListener);it.addOnWindowFocusChangeListener(focusListener)}}
            val page=h.activePage?.caption.orEmpty();val signature="${h.screen}/${h.currentHomeTab}/$page/${if(page=="Setup")h.setupStep else -1}"
            val uptime=SystemClock.uptimeMillis()
            if(signature!=visit){hide();visit=signature;used=false;visitAt=uptime;pendingAnchor=null}
            if(h.root?.findViewWithTag<View>("nocturne-launch-wordmark")?.isShown==true||(android.os.Build.VERSION.SDK_INT>=30&&host.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==true)||!enabled(h)||p.getLong(SNOOZED,0L)>System.currentTimeMillis()||!p.getBoolean("intro_seen",false)||page=="Make Nocturne yours"||h.screen=="draw"||h.screen=="reveal"||h.screen=="private"||h.privateLayers.isNotEmpty()){hide();pendingAnchor=null;visitAt=uptime;return}
            val scope=if(page.isNotEmpty())h.sheetSurface?.takeIf{it.isAttachedToWindow} ?: return else h.root ?: return
            if(card!=null){val a=anchor?.takeIf(::visible) ?: activeHint?.let{find(scope,it.target)};if(a==null){hide();return};anchor=a;place(card!!,a);return}
            if(used)return
            val lastShown=p.getLong(LAST_SHOWN,0L);val now=System.currentTimeMillis()
            // A later encounter can surface a hint; do not queue a burst or scan during cooldown.
            if(lastShown>0L && now>=lastShown && now-lastShown<COOLDOWN_MS)return
            val remaining=DWELL_MS-(uptime-visitAt)
            if(remaining>0L){schedule(remaining);return}
            for(hint in ownHints){if(p.getBoolean(SEEN+hint.id,false)||!hint.scene(h))continue;val target=find(scope,hint.target) ?: continue
                if(pendingAnchor!==target){pendingAnchor=target;anchorAt=uptime;schedule(DWELL_MS);return}
                if(!ready(now,lastShown,uptime-anchorAt)){schedule((DWELL_MS-(uptime-anchorAt)).coerceAtLeast(100L));return}
                val shown=HintCard(h,hint,{hide()},{snooze(h);hide()});if(place(shown,target)){
                    anchor=target;card=shown;activeHint=hint;used=true;host.addView(shown,shown.layoutParams);shown.elevation=h.dp(32f).toFloat()
                    p.edit().putBoolean(SEEN+hint.id,true).putLong(LAST_SHOWN,now).apply()
                    if(!h.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled()){shown.alpha=0f;shown.animate().alpha(1f).setDuration(150L).start()}
                    shown.announceForAccessibility(hint.title+". "+hint.copy);return
                }
            }
        }
        private fun visible(v:View):Boolean {if(v===card||!v.isShown||v.alpha<.92f||v.width<=0||v.height<=0||!v.isAttachedToWindow)return false
            var cursor:View?=v;while(cursor!=null){if(cursor.alpha<.92f||cursor.importantForAccessibility==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)return false;cursor=cursor.parent as? View}
            val r=Rect();return v.getGlobalVisibleRect(r)&&r.width()>=minOf(v.width,h.dp(24f))&&r.height()>=minOf(v.height,h.dp(24f))}
        private fun find(v:View,test:(View)->Boolean):View? {if(!visible(v))return null;if(test(v))return v;if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i),test)?.let{return it};return null}
        private fun place(c:HintCard,v:View):Boolean {
            val pos=IntArray(2);host.getLocationOnScreen(pos);val origin=IntArray(2);v.getLocationOnScreen(origin)
            val anchorRect=Rect(origin[0]-pos[0],origin[1]-pos[1],origin[0]-pos[0]+v.width,origin[1]-pos[1]+v.height)
            val area=Rect();host.getWindowVisibleDisplayFrame(area);area.offset(-pos[0],-pos[1]);if(!area.intersect(Rect(0,0,host.width,host.height)))return false
            if(host===activityDecor){val hinge=h.adaptiveWindowHinge ?: h.adaptiveSeparatingHinge; if(hinge!=null){val rootLocation=IntArray(2);h.root?.getLocationOnScreen(rootLocation);val gap=Rect(hinge).apply{offset(rootLocation[0]-pos[0],rootLocation[1]-pos[1])};if(gap.height()>gap.width()){if(anchorRect.centerX()<gap.left)area.right=minOf(area.right,gap.left) else area.left=maxOf(area.left,gap.right)}else{if(anchorRect.centerY()<gap.top)area.bottom=minOf(area.bottom,gap.top)else area.top=maxOf(area.top,gap.bottom)}}}
            val padding=h.dp(8f);area.inset(padding,padding);if(area.width()<h.dp(210f)||area.height()<h.dp(130f))return false
            val w=minOf(area.width(),h.dp(330f));c.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(area.height(),View.MeasureSpec.AT_MOST));val p=position(anchorRect,area,w,c.measuredHeight,h.dp(2f)) ?: run{if(c===card)hide();return false}
            val lp=(c.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(w,c.measuredHeight)
            val changed=lp.width!=w||lp.height!=c.measuredHeight||lp.leftMargin!=p.bounds.left||lp.topMargin!=p.bounds.top
            lp.width=w;lp.height=c.measuredHeight;lp.gravity=Gravity.TOP or Gravity.LEFT;lp.leftMargin=p.bounds.left;lp.topMargin=p.bounds.top
            if(c.layoutParams==null||changed)c.layoutParams=lp
            c.point(p.side,anchorRect.centerX()-p.bounds.left,anchorRect.centerY()-p.bounds.top);return true
        }
    }
    private class HintCard(val h:MainActivity,hint:Hint,dismiss:()->Unit,pause:()->Unit):FrameLayout(h){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG);private var side=0;private var px=0;private var py=0;private val edge=h.dp(9f)
        init{tag="context-hint-${hint.id}";setWillNotDraw(false);clipChildren=false;clipToPadding=false;setPadding(edge,edge,edge,edge)
            val content=h.vertical();content.setPadding(h.dp(13f),h.dp(12f),h.dp(13f),h.dp(10f));content.background=h.bg(MainActivity.PANEL,MainActivity.GOLD,15f);content.isClickable=true
            h.add(content,h.title(hint.title,18f),-1,-2,6);h.add(content,h.text(hint.copy,14f,MainActivity.TEXT,false),-1,-2,9)
            val row=h.row();row.gravity=Gravity.CENTER_VERTICAL
            row.addView(h.pill("Pause hints",false,Runnable(pause)).apply{h.fitLine(this,10f,13f)},LinearLayout.LayoutParams(0,h.touchSize(),1f))
            row.addView(h.pill("Got it",true,Runnable(dismiss)).apply{h.fitLine(this,10f,13f)},LinearLayout.LayoutParams(0,h.touchSize(),1f).apply{leftMargin=h.dp(6f)})
            h.add(content,row,-1,-2,0);addView(content,LayoutParams(-1,-2))
        }
        fun point(s:Int,x:Int,y:Int){if(side==s&&px==x&&py==y)return;side=s;px=x;py=y;invalidate()}
        override fun onDraw(canvas:Canvas){super.onDraw(canvas);if(width<=edge*4||height<=edge*4)return;val x=px.coerceIn(edge*2,width-edge*2).toFloat();val y=py.coerceIn(edge*2,height-edge*2).toFloat();val e=edge.toFloat();val path=Path()
            when(side){0->{path.moveTo(x,0f);path.lineTo(x-e,e+1);path.lineTo(x+e,e+1)};1->{path.moveTo(x,height.toFloat());path.lineTo(x-e,height-e-1);path.lineTo(x+e,height-e-1)};2->{path.moveTo(0f,y);path.lineTo(e+1,y-e);path.lineTo(e+1,y+e)};else->{path.moveTo(width.toFloat(),y);path.lineTo(width-e-1,y-e);path.lineTo(width-e-1,y+e)}};path.close();paint.color=MainActivity.GOLD;paint.style=Paint.Style.FILL;canvas.drawPath(path,paint)
        }
    }
}
