package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.widget.LinearLayout
import java.util.function.Consumer

/** Persistent presentation options, shared by the Grimoire and app settings. */
internal object NightOrderPreferences {
    const val CARDS=0
    const val NIGHT_SHEET=1
    const val FIT=2
    private const val FILE="nocturne-night-order"
    data class Options(val mode:Int,val dusk:Boolean,val dawn:Boolean,val demon:Boolean,val minion:Boolean,val notInPlay:Boolean){
        fun includes(id:String)=when(id){"dusk"->dusk;"dawn"->dawn;"demoninfo"->demon;"minioninfo"->minion;else->true}
    }
    private fun prefs(c:Context)=c.getSharedPreferences(FILE,Context.MODE_PRIVATE)
    @JvmStatic fun read(c:Context):Options=with(prefs(c)){
        Options(getInt("mode",CARDS).coerceIn(CARDS,FIT),getBoolean("dusk",true),getBoolean("dawn",true),
            getBoolean("demon",true),getBoolean("minion",true),getBoolean("notInPlay",false))
    }
    @JvmStatic fun reset(c:Context){prefs(c).edit().clear().apply()}
    @JvmStatic fun mount(h:MainActivity,host:LinearLayout,changed:Runnable){
        val o=read(h)
        h.add(host,h.text("Night Order View",13f,MainActivity.GOLD,false),-1,-2,5)
        val view=AnimatedSegments(h,arrayOf("Cards","Night sheet","Fit to screen"),null,o.mode){i->
            prefs(h).edit().putInt("mode",i).apply();changed.run()
        }.setContentDescriptions(arrayOf("Night order cards","Compact night sheet","Fit night order to screen"))
        view.tag="night-order-view"
        h.add(host,view,-1,48,6)
        h.add(host,h.text("Fit to screen folds wake instructions. Tap the info icon to expand, the character or player name for their panel, and the completion circle to mark a step. Tap a reminder to choose where to place it.",11f,MainActivity.MUTED,false),-1,-2,5)
        fun option(key:String,label:String,value:Boolean){
            h.actionDivider(host)
            SettingsHub.tactileToggle(h,host,label,value,Consumer { on->prefs(h).edit().putBoolean(key,on).apply();changed.run() })
        }
        option("dusk","Show Dusk",o.dusk)
        option("dawn","Show Dawn",o.dawn)
        option("minion","Show Minion Info",o.minion)
        option("demon","Show Demon Info",o.demon)
        option("notInPlay","Include not-in-play by default",o.notInPlay)
        h.actionDivider(host)
        SettingsHub.tactileToggle(h,host,"Include dead players by default",h.data.showDeadNight,Consumer{on->h.data.showDeadNight=on;h.data.save();changed.run()})
    }
    @JvmStatic fun open(h:MainActivity,changed:Runnable){
        h.openBottom("Night order settings",650){ l->
            val body=h.vertical();mount(h,body,changed)
            l.addView(h.scroll(body),LinearLayout.LayoutParams(-1,0,1f))
            h.add(l,h.pill("Done",true,Runnable{h.dismissUserSheet()}),-1,48,0)
        }
        h.sheetBack=changed
    }
}
