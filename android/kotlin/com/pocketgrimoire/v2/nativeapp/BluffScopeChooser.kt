package com.pocketgrimoire.v2.nativeapp

import android.widget.LinearLayout
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE

/** The Storyteller may deliberately give a Lunatic an in-play bluff.
 * Normal bluff selection continues to default to only out-of-play good roles. */
internal object BluffScopeChooser {
    @JvmStatic fun eligible(d:GrimoireData,id:String,excluded:Collection<String>,all:Boolean):Boolean {
        val r=d.role(id)?:return false
        if(id !in d.scriptIds || r.team !in listOf("townsfolk","outsider") || id in excluded)return false
        return all || d.players.none{it.roleId==id}
    }
    @JvmStatic fun showLegacy(h:MainActivity){
        val d=h.data
        h.openBottom("Demon bluffs",650,Consumer{sheet->
            val body=h.vertical()
            var all=false
            val scope=h.pill("Not in play",false,Runnable{})
            fun paint(){
                scope.text=if(all)"All" else "Not in play"
                scope.contentDescription="Bluff scope: "+scope.text+". Switch to "+if(all)"Not in play" else "All"
                scope.isSelected=all
                scope.background=h.bg(if(all)RAISED else PANEL,if(all)GOLD else LINE,10f)
            }
            scope.setOnClickListener{all=!all;paint();renderLegacyRows(body,d,h,all)}
            h.add(sheet,h.text("Choose up to three good-character bluffs. Use All for the Lunatic's bluffs.",13f,MUTED,false),-1,-2,6)
            h.add(sheet,scope,-1,48,6);paint();renderLegacyRows(body,d,h,all)
            sheet.addView(h.scroll(body),LinearLayout.LayoutParams(-1,0,1f))
            h.add(sheet,h.pill("Done",true,Runnable{h.dismissUserSheet()}),-1,48,0)
        })
    }
    private fun renderLegacyRows(body:LinearLayout,d:GrimoireData,h:MainActivity,all:Boolean){
        body.removeAllViews()
        for(r in d.scriptRoles()){
            if(!eligible(d,r.id,emptyList(),all)&&r.id !in d.bluffs)continue
            if(r.evil()||r.team !in listOf("townsfolk","outsider"))continue
            val item=h.roleLine(r,Runnable{
                if(r.id !in d.bluffs && d.bluffs.size>=3){h.toast("Choose up to three bluffs");return@Runnable}
                d.checkpoint()
                if(r.id in d.bluffs)d.bluffs.remove(r.id)else d.bluffs.add(r.id)
                d.save();renderLegacyRows(body,d,h,all)
            })
            if(r.id in d.bluffs)item.background=h.bg(RAISED,GOLD,12f)
            h.add(body,item,-1,54,5)
        }
    }
}
