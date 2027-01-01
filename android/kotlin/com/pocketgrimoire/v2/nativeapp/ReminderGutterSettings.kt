package com.pocketgrimoire.v2.nativeapp

import android.widget.LinearLayout

/** Reusable disclosure for both Grimoire settings and the More panel. */
internal object ReminderGutterSettings {
    @JvmStatic fun card(h:MainActivity):LinearLayout {
        val panel=h.card()
        h.sectionLine(panel,"Reminder gutter","layers",6)
        h.add(panel,h.text("Store and arrange loose reminders. Fixed reserves board space; Pull Tab overlays the Grimoire. Both are covered with the Grimoire.",12f,MainActivity.MUTED,false),-1,-2,8)
        val modes=listOf("off","fixed","pull")
        val sides=listOf("auto","bottom","right","left","top")
        val mode=AnimatedSegments(h,arrayOf("Off","Fixed","Pull tab"),null,modes.indexOf(h.uiPersonalization.reminderGutterMode()).coerceAtLeast(0)){index->
            h.uiPersonalization.setReminderGutter(modes[index],h.uiPersonalization.reminderGutterSide())
            h.board?.reload()
        }.apply{tag="reminder-gutter-mode"}
        h.add(panel,mode,-1,48,8)
        h.add(panel,h.text("Preferred Edge",13f,MainActivity.GOLD,false),-1,-2,4)
        // A local popover is unnecessary for five options: two compact lines
        // maintain readable labels even on a small folded viewport.
        val edge=TextViewEdgeChooser(h,sides)
        h.add(panel,edge.view,-1,-2,0)
        return panel
    }
    private class TextViewEdgeChooser(private val h:MainActivity,private val sides:List<String>){
        val view=h.vertical()
        private val buttons=LinkedHashMap<String,android.widget.TextView>()
        init{
            val rows=listOf(listOf("auto","bottom","top"),listOf("left","right"))
            for(choices in rows){
                val row=h.row()
                for(side in choices){
                    val button=h.pill(side.replaceFirstChar{it.uppercase()},false){
                        h.uiPersonalization.setReminderGutter(h.uiPersonalization.reminderGutterMode(),side)
                        refresh();h.board?.reload()
                    }
                    buttons[side]=button;h.weighted(row,button,3)
                }
                h.add(view,row,-1,46,3)
            };refresh()
        }
        private fun refresh(){
            for((key,button) in buttons){val selected=h.uiPersonalization.reminderGutterSide()==key
                button.isSelected=selected;button.setTextColor(if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT)
                button.background=h.bg(if(selected)MainActivity.GOLD else MainActivity.RAISED,0,9f)
                button.contentDescription=key.replaceFirstChar{it.uppercase()}+" edge"+if(selected)", selected" else ""
            }
        }
    }
}
