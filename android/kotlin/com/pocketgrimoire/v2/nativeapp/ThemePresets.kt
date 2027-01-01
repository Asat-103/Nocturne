package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.util.WeakHashMap

/** Named palettes share one source of truth between first run and Appearance. */
internal object ThemePresets {
    data class Preset(val name:String,val accent:String,val background:String)
    val VALUES=listOf(
        Preset("Nocturne","gold","classic"),
        Preset("Sapphire","blue","navy"),
        Preset("Rosewood","coral","oxblood"),
        Preset("Druid","green","forest"),
        Preset("Amethyst","violet","charcoal"),
        Preset("Amber","gold","sepia"),
        Preset("Verdigris","teal","charcoal"),
        Preset("Monochrome","monochrome","grey")
    )
    fun index(mode:String,accent:String,background:String)=VALUES.indexOfFirst{it.accent==accent&&it.background==background}
    val MODES=arrayOf("light","dark","midnight")
    val MODE_LABELS=arrayOf("Light","Dark","AMOLED")
    fun modeControl(h:MainActivity,mode:String,change:(String)->Unit)=AnimatedSegments(h,MODE_LABELS,null,maxOf(0,MODES.indexOf(mode))){i->change(MODES[i])}.apply{tag="appearance-mode-selector";setContentDescriptions(MODE_LABELS.map{"Mode $it"}.toTypedArray());setSelectionActionAfterAnimation(true)}
    private val customOpen=WeakHashMap<MainActivity,Boolean>()
    fun customExpanded(h:MainActivity)=customOpen[h]?: (index(h.data.theme,h.data.accent,h.data.backgroundPalette)<0)
    fun setCustomExpanded(h:MainActivity,open:Boolean){customOpen[h]=open}

    /** Eight presets align as two or four stable columns, independent of mode. */
    fun mount(h:MainActivity,parent:LinearLayout,usableWidthDp:Int,selected:()->Int,onChoose:(Preset)->Unit){mount(h,parent,usableWidthDp,{h.data.theme},selected,false,onChoose)}
    fun mount(h:MainActivity,parent:LinearLayout,usableWidthDp:Int,mode:()->String,selected:()->Int,compact:Boolean=false,onChoose:(Preset)->Unit){
        val tiles=ArrayList<LinearLayout>()
        val dpWidth=usableWidthDp/maxOf(1f,h.uiScale())
        val cols=if(dpWidth>=440)4 else 2
        fun paint(){
            val current=selected()
            tiles.forEachIndexed{i,tile->
                val chosen=i==current
                tile.isSelected=chosen
                tile.contentDescription=VALUES[i].name+" theme"+if(chosen)", selected" else ""
                tile.background=h.bg(if(chosen)MainActivity.RAISED else MainActivity.SURFACE,if(chosen)MainActivity.GOLD else MainActivity.LINE,14f)
            }
        }
        VALUES.chunked(cols).forEachIndexed{rowIndex,group->
            val row=h.row()
            group.forEachIndexed{i,preset->
                val tile=h.vertical().apply{
                    tag="theme-preset:"+preset.name
                    gravity=Gravity.CENTER_HORIZONTAL
                    setPadding(h.dp(6f),h.dp(6f),h.dp(6f),h.dp(5f))
                    isFocusable=true;isClickable=true
                }
                val sample=Sample(h,preset,mode)
                h.add(tile,sample,-1,if(compact)30 else 38,4)
                val label=h.text(preset.name,13f,MainActivity.TEXT,true).apply{
                    gravity=Gravity.CENTER;isSingleLine=true;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                h.fitLine(label,9f,13f)
                h.add(tile,label,-1,if(compact)21 else 24,0)
                tile.setOnClickListener{onChoose(preset);paint();h.haptic()}
                h.pressFeedback(tile)
                tiles.add(tile)
                row.addView(tile,LinearLayout.LayoutParams(0,-2,1f).apply{if(i>0)leftMargin=h.dp(7f)})
            }
            h.add(parent,row,-1,-2,if(rowIndex==0)4 else if(compact)5 else 7)
        }
        paint()
    }

    fun refreshSamples(parent:android.view.ViewGroup){for(i in 0 until parent.childCount){val v=parent.getChildAt(i);if(v is Sample)v.invalidate()else if(v is android.view.ViewGroup)refreshSamples(v)}}
    private class Sample(val h:MainActivity,val preset:Preset,val mode:()->String):View(h){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        override fun onDraw(c:Canvas){
            val w=width.toFloat();val ht=height.toFloat();val gap=h.dp(3f).toFloat()
            if(w<=gap*5||ht<=gap*5)return
            val roles=AppearanceDesign.backgroundRoles(mode(),preset.background)
            val accent=AppearanceDesign.accentFor(h,preset.accent,mode(),preset.background)
            val r=h.dp(8f).toFloat()
            p.color=roles[0];c.drawRoundRect(0f,0f,w,ht,r,r,p)
            p.color=roles[2];c.drawRoundRect(gap,gap,w-gap,ht-gap,r-gap,r-gap,p)
            p.color=accent;c.drawRoundRect(gap*2,gap*2,w*.32f,ht-gap*2,r*.55f,r*.55f,p)
            p.color=roles[4];p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=maxOf(1f,h.dp(2f).toFloat())
            c.drawLine(w*.43f,ht*.39f,w*.83f,ht*.39f,p)
            p.color=accent;c.drawLine(w*.43f,ht*.62f,w*.68f,ht*.62f,p)
        }
    }
}
