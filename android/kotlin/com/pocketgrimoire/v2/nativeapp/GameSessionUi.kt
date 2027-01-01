package com.pocketgrimoire.v2.nativeapp

import android.widget.LinearLayout
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED

/** All game-ending and archive transitions pass through the same persistence gates. */
internal class GameSessionUi(private val h:MainActivity) {
    fun games(base:LinearLayout) {
        val d=h.data
        if(!d.hasActiveSession() && d.archives.length()==0) {
            val empty=h.card();h.add(empty,h.title("No saved games yet",19f),-1,-2,4);h.add(empty,h.text("Save a snapshot during a game to return to it here.",14f,MUTED,false),-1,-2,8)
            h.add(empty,h.pill("New game",true) { h.showSetup(0) },-1,52,14);h.add(base,empty,-1,-2,12);return
        }
        if(d.hasActiveSession()) h.add(base,h.pill("Save current snapshot",true) save@{
            if(!d.hasActiveSession()) { h.toast("No active game yet");return@save }
            if(!d.archiveCurrent(false)) { h.toast("Saved games are full. Delete a saved game first.");return@save }
            d.save();h.showHome()
        },-1,48,10)
        for(i in 0 until d.archives.length()) {
            val a=d.archives.optJSONObject(i) ?: continue
            val card=h.card();h.add(card,h.titleRaw(a.optString("scriptName","Grimoire"),16f),-1,-2,6)
            val duration=GrimoireData.savedDurationMillis(a);val extra=if(duration>=0) " · "+GrimoireData.durationLabel(duration)+" · "+(if(GrimoireData.savedGameEnded(a)) "Ended" else "Snapshot") else ""
            h.add(card,h.text("Night / Day "+a.optInt("day")+" • "+(a.optJSONArray("players")?.length() ?: 0)+" players"+extra,13f,MUTED,false),-1,-2,8)
            val rr=h.row()
            h.weighted(rr,h.pill("Restore",true) { confirm("Restore this saved game?",Runnable {
                if(h.townUi?.linked()==true) { h.toast("End the Town game before restoring another Grimoire");return@Runnable }
                if(!archive()) return@Runnable
                d.loadGame(a);d.clearBoardHistory();d.save();if(d.drawActive && !d.manualDraw) h.showDrawHandover() else { h.showBoard();if(d.drawActive && d.manualDraw) h.manualSheet() }
            }) },3)
            h.weighted(rr,h.pill("Delete",false) { confirm("Delete this saved game?",Runnable { d.archives.remove(i);d.save();h.showHome() }) },3)
            h.add(card,rr,-1,-2,0);h.add(base,card,-1,-2,8)
        }
    }
    fun confirm(message:String,on:Runnable) {
        h.openBottom("Confirm",410) { l ->
            val note=h.vertical();h.add(note,h.text(message,16f,TEXT,false),-1,-2,10);val safe=h.scroll(note);safe.isFillViewport=false;l.addView(safe,LinearLayout.LayoutParams(-1,0,1f))
            val buttons=h.row();h.weighted(buttons,h.pill("Cancel",false,h::dismissUserSheet),3)
            h.weighted(buttons,h.pill("Continue",true) { if(h.sheetHistory.isNotEmpty()) h.restoreParentSheet() else h.closeSheet();on.run() },3);h.add(l,buttons,-1,52,6)
        }
    }
    fun endMenu() {
        h.townUi?.let{if(it.linked()){it.endLinkedGame();return}}
        if(!h.data.hasActiveSession()) { h.currentHomeTab=0;h.showHome();return }
        h.openBottom("End game",440) { l ->
            val choices=h.vertical();h.add(choices,h.text("Return to Home without starting a new game.",14f,MUTED,false),-1,-2,10)
            val save=h.pill("Save & end",true) { finishGame(true) };val canSave=h.data.canSaveAndEnd();save.isEnabled=canSave;save.alpha=if(canSave) 1f else .5f;h.add(choices,save,-1,48,7)
            if(!canSave) h.add(choices,h.text(if(h.data.archives.length()>=12) "Saved games are full. Free a slot before saving this game." else "A game must have seated players before it can be saved.",12f,MUTED,false),-1,-2,7)
            h.add(choices,h.pill("End without saving",false) { confirm("End this game without saving? The current game will be cleared. Existing saved games will stay unchanged.",Runnable { finishGame(false) }) },-1,48,7)
            val scroll=h.scroll(choices);scroll.isFillViewport=false;l.addView(scroll,LinearLayout.LayoutParams(-1,0,1f));h.add(l,h.pill("Cancel",false,h::dismissUserSheet),-1,48,6)
        }
    }
    fun finishGame(saveSnapshot:Boolean) {
        if(!h.data.endActiveGame(saveSnapshot)) { h.toast(if(saveSnapshot) "Not enough storage to save this game" else "No active game");return }
        h.closeSheet();h.returnFromShow=null;h.currentHomeTab=0;h.showHome()
    }
    fun archive():Boolean {
        if(h.data.archiveCurrent()) return true
        h.toast("Saved games are full. Delete a saved game first.");return false
    }
    fun startSetup() {
        if(h.data.recoveryBlocked()) { h.toast("Saving is paused. Restore a backup in Settings.");return }
        h.townUi?.let{if(it.linked()){it.openLinkedTown();return}}
        if(h.data.hasActiveSession()) confirm("Start a new game? Your current game will be saved in Settings > Saved Games & Archives.",Runnable {
            if(!archive()) return@Runnable
            h.data.resetGame();h.data.save();h.showBoard();h.showSetup(0)
        }) else { h.showBoard();h.showSetup(0) }
    }
}
