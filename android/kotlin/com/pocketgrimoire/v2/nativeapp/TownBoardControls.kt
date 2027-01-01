package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Public Town controls live outside the private Grimoire canvas. */
internal class TownBoardControls(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())
    private fun promptLabel(prompt:String?)=when(prompt) {
        "CLOSE_EYES"->"Close your eyes";"OPEN_EYES"->"Open your eyes";"NOMINATIONS"->"Nominations";"VOTING"->"Voting";else->"No prompt"
    }
    fun mount() {
        val chrome=h.chrome?:return
        if(h.townUi?.linkedPlaying()!=true) return
        val controls=h.row();h.townControls=controls;controls.gravity=Gravity.CENTER_VERTICAL;controls.tag="town-game-controls"
        controls.setPadding(dp(10),dp(4),dp(10),dp(5));controls.background=h.gradient(PANEL,BG,0f,LINE)
        val height=maxOf(dp(48),h.touchSize())
        val state=h.text("",13,GOLD,false);h.townPhaseState=state;state.gravity=Gravity.CENTER;state.setSingleLine(true);state.setPadding(dp(3),0,dp(3),0);h.fitLine(state,10f,13f)
        state.background=h.bg(SURFACE,LINE,12);val status=LinearLayout.LayoutParams(0,height,.85f);status.rightMargin=dp(6);controls.addView(state,status)
        val action=h.pill("Start day",true) { requestPhase(if(h.data.phase=="night") "day" else "night") }
        h.townPhaseAction=action;action.setPadding(dp(4),0,dp(4),0);action.setSingleLine(true);h.fitLine(action,11f,15f);action.tag="town-advance-phase"
        val next=LinearLayout.LayoutParams(0,height,1.25f);next.rightMargin=dp(6);controls.addView(action,next)
        val prompt=h.vectorButton("material:chat","Public prompts",Runnable { openPrompts() });h.townPromptAction=prompt;prompt.tag="town-public-prompts"
        controls.addView(prompt,LinearLayout.LayoutParams(height,height));chrome.addView(controls,LinearLayout.LayoutParams(if(h.adaptiveGrim()) h.grimBoardPlannedWidth else -1,height+dp(9)));refresh()
    }
    fun refresh() {
        val towns=h.townUi ?: return
        val controls=h.townControls ?: return
        val state=h.townPhaseState?:return;val prompt=h.townPromptAction?:return;val action=h.townPhaseAction?:return
        if(h.screen!="board") return
        val playing=towns.linkedPlaying();controls.visibility=if(playing) View.VISIBLE else View.GONE;if(!playing) return
        val night=h.data.phase!="day";val pending=towns.linkedPhasePending();val ready=towns.linkedControlReady()
        val label=(if(night) "Night " else "Day ")+maxOf(1,h.data.day)
        state.text=label;state.contentDescription="Town phase: "+label
        val next=when { pending->"Sending…";!ready->"Town connection";night->"Start day";else->"Start night" }
        action.text=next;action.contentDescription=when { pending->"Changing Town phase";!ready->"Open Town connection";night->"Start day "+maxOf(1,h.data.day);else->"Start night "+(maxOf(1,h.data.day)+1) }
        IconGlyph.apply(action,if(pending || !ready) "rotate-cw" else if(night) "sun" else "moon-star",ON_ACCENT,18,true);action.isEnabled=!pending;action.alpha=if(pending) .55f else 1f
        prompt.isEnabled=ready && !pending;prompt.alpha=if(ready && !pending) 1f else .48f
        prompt.contentDescription="Public prompts · "+promptLabel(towns.publicPrompt())
        (h.notesDrawer?.findViewWithTag<View>("notes-phase-label") as? TextView)?.text=label
    }
    fun requestPhase(target:String) {
        val towns=h.townUi ?: return
        if(!towns.linkedPlaying() || towns.linkedPhasePending()) return
        if(!towns.linkedControlReady()) { towns.openLinkedTown();return }
        towns.setLinkedPhase(target, Runnable {
            if(h.screen!="board") return@Runnable
            refresh();h.statusChanged()
            if(h.nightDrawer!=null) { if(h.data.phase=="day") h.openNight() else { h.nightReferenceFirst=h.data.day==1;h.renderNightDrawer(false) } }
        });refresh()
    }
    fun openPrompts() {
        val towns=h.townUi ?: return
        if(!towns.linkedPlaying() || !towns.linkedControlReady() || towns.linkedPhasePending()) return
        h.openingPublicPrompt=true
        try {
            h.openBottom("Public prompts",390) { panel ->
                val body=h.vertical();panel.addView(h.scroll(body),LinearLayout.LayoutParams(-1,0,1f))
                val meetup=h.pill("Town players",false,towns::openLinkedTown);IconGlyph.apply(meetup,"users",TEXT,18,true);h.add(body,meetup,-1,48,8)
                val current=h.text("Current: "+promptLabel(towns.publicPrompt()),12,MUTED,false);h.add(body,current,-1,-2,8)
                val keys=arrayOf("CLOSE_EYES","OPEN_EYES","NOMINATIONS","VOTING","NONE");val captions=arrayOf("Close eyes","Open eyes","Nominations","Voting","Clear prompt");val glyphs=arrayOf("eye-off","eye","users","hand","x")
                val choices=ArrayList<TextView>()
                val repaint=Runnable {
                    val now=towns.publicPrompt();current.text="Current: "+promptLabel(now)
                    for((i,button) in choices.withIndex()) {
                        val selected=keys[i]==now;button.text=captions[i];button.contentDescription=promptLabel(keys[i])+(if(selected) ", active" else "")
                        button.setTextColor(if(selected) ON_ACCENT else TEXT);button.background=h.bg(if(selected) GOLD else RAISED,if(selected) 0 else LINE,12)
                        IconGlyph.apply(button,glyphs[i],if(selected) ON_ACCENT else TEXT,17,true);button.isSelected=selected;button.isEnabled=towns.linkedControlReady() && !towns.linkedPhasePending()
                    }
                }
                for(i in keys.indices step 2) {
                    val line=h.row()
                    for(j in i until minOf(i+2,keys.size)) {
                        val key=keys[j];val button=h.pill(captions[j],false) { if(towns.linkedControlReady() && !towns.linkedPhasePending()) towns.setPublicPrompt(key,Runnable { refresh();repaint.run() }) }
                        button.setPadding(dp(4),0,dp(4),0);button.setSingleLine(true);h.fitLine(button,9f,12f)
                        val size=LinearLayout.LayoutParams(0,maxOf(dp(48),h.touchSize()),1f);if(j>i) size.leftMargin=dp(6);line.addView(button,size);choices.add(button)
                    }
                    if(i==4) line.addView(View(h),LinearLayout.LayoutParams(0,1,1f))
                    val rowSize=LinearLayout.LayoutParams(-1,maxOf(dp(48),h.touchSize()));rowSize.bottomMargin=dp(6);body.addView(line,rowSize)
                }
                h.actionDivider(body);val sound=h.NativeToggle(h,"Night ambience",towns.nightSoundEnabled()) { enabled -> towns.setNightSound(enabled);refresh() }
                h.add(body,sound,-1,48,0);h.add(body,h.text("Experimental. Players must enable sound on their own phone.",11,MUTED,false),-1,-2,4);repaint.run()
            }
        } finally { h.openingPublicPrompt=false }
    }
}
