package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.provider.Settings
import android.view.ViewConfiguration
import android.widget.LinearLayout
import java.util.function.Consumer

/** Independent interaction defaults. No change to the user's Android settings. */
internal object InteractionPreferences {
    private const val PREFS="nocturne_interactions"
    private const val DOUBLE_TAP="add_double_tap_ms"
    private const val ADD_HOLD="add_hold_ms"
    private const val RADIAL_HOLD="radial_hold_ms"
    private const val DEFAULT_HOLD=-1
    private const val SYSTEM_HOLD=0
    private const val ARRANGE="more_arrange_expanded"
    private const val SEAT_SWAPS="animate_seat_swaps"
    private fun prefs(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    @JvmStatic fun reset(c:Context){prefs(c).edit().clear().apply()}
    // Do not change Android's global touch-and-hold timeout. Each gesture
    // resolves its own saved preference when the finger first touches down.
    @JvmStatic fun holdOverride(c:Context,radial:Boolean):Int=
        prefs(c).getInt(if(radial)RADIAL_HOLD else ADD_HOLD,DEFAULT_HOLD)
            .takeIf{it==DEFAULT_HOLD||it==SYSTEM_HOLD||it in 100..1500}?:DEFAULT_HOLD
    @JvmStatic fun setHoldOverride(c:Context,radial:Boolean,millis:Int){
        require(millis==DEFAULT_HOLD||millis==SYSTEM_HOLD||millis in 100..1500)
        prefs(c).edit().putInt(if(radial)RADIAL_HOLD else ADD_HOLD,millis).apply()
    }
    @JvmStatic fun resolveHoldTimeout(radial:Boolean,override:Int,deviceTimeout:Int):Long=when {
        override==SYSTEM_HOLD -> deviceTimeout.coerceAtLeast(100).toLong()
        override in 100..1500 -> override.toLong()
        // Keep intentionally extended accessibility timing for the board by default.
        radial && deviceTimeout>500 -> deviceTimeout.toLong()
        radial -> 100L
        else -> 250L
    }
    @JvmStatic fun holdTimeout(c:Context,radial:Boolean):Long=
        resolveHoldTimeout(radial,holdOverride(c,radial),ViewConfiguration.getLongPressTimeout())
    @JvmStatic fun animateSeatSwaps(c:Context)=prefs(c).getBoolean(SEAT_SWAPS,true)
    @JvmStatic fun setAnimateSeatSwaps(c:Context,value:Boolean){prefs(c).edit().putBoolean(SEAT_SWAPS,value).apply()}
    @JvmStatic fun arrangeExpanded(c:Context)=prefs(c).getBoolean(ARRANGE,false)
    @JvmStatic fun setArrangeExpanded(c:Context,value:Boolean){prefs(c).edit().putBoolean(ARRANGE,value).apply()}
    @JvmStatic fun doubleTapOverride(c:Context)=prefs(c).getInt(DOUBLE_TAP,0).takeIf{it==0||it in 150..1500}?:0
    @JvmStatic fun setDoubleTapOverride(c:Context,millis:Int){
        require(millis==0||millis in 150..1500)
        prefs(c).edit().putInt(DOUBLE_TAP,millis).apply()
    }
    /** Use Android's double-tap timeout; honor any OEM accessibility override
     * exposed as a readable setting, without writing to system preferences. */
    @JvmStatic fun doubleTapTimeout(c:Context):Int {
        val custom=doubleTapOverride(c)
        if(custom!=0)return custom
        val standard=ViewConfiguration.getDoubleTapTimeout()
        val value=try {
            Settings.Secure.getInt(c.contentResolver,"double_tap_timeout",
                Settings.System.getInt(c.contentResolver,"double_tap_timeout",standard))
        } catch(_:RuntimeException){standard}
        return value.takeIf{it in 150..1500}?:standard
    }
    @JvmStatic fun mount(h:MainActivity,base:LinearLayout){
        val card=h.card()
        h.sectionLine(card,"Interaction defaults","sliders-horizontal",5)
        SettingsHub.tactileToggle(h,card,"Expand Arrange & Display by Default",arrangeExpanded(h),Consumer{setArrangeExpanded(h,it)})
        SettingsHub.tactileToggle(h,card,"Animate Seat Changes",animateSeatSwaps(h),Consumer{setAnimateSeatSwaps(h,it)})
        fun holdControl(radial:Boolean){
            val caption=if(radial)"Radial Menu Hold Delay" else "Add Menu Hold Delay"
            val values=intArrayOf(DEFAULT_HOLD,SYSTEM_HOLD,100,150,180,200,250,350,500,750,1000,1500)
            val labels=values.map{ms->when(ms){
                DEFAULT_HOLD -> "Default ("+resolveHoldTimeout(radial,ms,ViewConfiguration.getLongPressTimeout())+" ms)"
                SYSTEM_HOLD -> "System ("+ViewConfiguration.getLongPressTimeout()+" ms)"
                else -> "$ms ms"
            }}.toTypedArray()
            val control=SettingsHub.readablePill(h,"",false,Runnable{})
            fun paint(){
                val selected=holdOverride(h,radial)
                val label=when(selected){
                    DEFAULT_HOLD -> "Default ("+holdTimeout(h,radial)+" ms)"
                    SYSTEM_HOLD -> "System ("+holdTimeout(h,radial)+" ms)"
                    else -> "$selected ms"
                }
                control.text="$caption: $label";control.contentDescription=control.text
                IconGlyph.apply(control,"chevron-down",MainActivity.TEXT,17,true)
            }
            paint()
            control.setOnClickListener{
                h.chooseSheet(caption,labels,Consumer{i->setHoldOverride(h,radial,values[i]);h.dismissUserSheet();paint()},Runnable{})
            }
            h.add(card,control,-1,-2,5)
        }
        holdControl(true);holdControl(false)
        h.add(card,h.text("Set how long to hold before each menu opens. System follows your device's touch-and-hold timing.",12f,MainActivity.MUTED,false),-1,-2,0)
        val opts=intArrayOf(0,300,450,600,900,1200)
        val labels=arrayOf("System","300 ms","450 ms","600 ms","900 ms","1200 ms")
        val button=SettingsHub.readablePill(h,"",false,Runnable{})
        fun paint(){
            val ms=doubleTapOverride(h)
            button.text="Add double-tap timing: "+if(ms==0)"System (${doubleTapTimeout(h)} ms)" else "$ms ms"
            button.contentDescription=button.text
            IconGlyph.apply(button,"chevron-down",MainActivity.TEXT,17,true)
        }
        paint()
        button.setOnClickListener{
            h.chooseSheet("Add double-tap timing",labels,Consumer{i->setDoubleTapOverride(h,opts[i]);h.dismissUserSheet();paint()},Runnable{})
        }
        h.add(card,button,-1,-2,5)
        h.add(card,h.text("Double-tap Add to open reminders. System follows your device’s double-tap timing.",12f,MainActivity.MUTED,false),-1,-2,0)
        h.add(base,card,-1,-2,8)
    }
}
