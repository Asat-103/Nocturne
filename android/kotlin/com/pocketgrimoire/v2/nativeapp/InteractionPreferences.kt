package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.provider.Settings
import android.view.ViewConfiguration
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.SeekBar
import java.util.function.Consumer

/** Independent interaction defaults. No change to the user's Android settings. */
internal object InteractionPreferences {
    private const val PREFS="nocturne_interactions"
    private const val DOUBLE_TAP="add_double_tap_ms"
    private const val ADD_HOLD="add_hold_ms"
    private const val RADIAL_HOLD="radial_hold_ms"
    private const val DEFAULT_HOLD=-1
    private const val SYSTEM_HOLD=0
    private const val MIN_DELAY=50
    private const val MAX_DELAY=1000
    private const val ARRANGE="more_arrange_expanded"
    private const val SEAT_SWAPS="animate_seat_swaps"
    private fun prefs(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    @JvmStatic fun reset(c:Context){prefs(c).edit().clear().apply()}
    // Do not change Android's global touch-and-hold timeout. Each gesture
    // resolves its own saved preference when the finger first touches down.
    @JvmStatic fun holdOverride(c:Context,radial:Boolean):Int=
        prefs(c).getInt(if(radial)RADIAL_HOLD else ADD_HOLD,DEFAULT_HOLD)
            .let{if(it==DEFAULT_HOLD||it==SYSTEM_HOLD)it else if(it>0)it.coerceIn(MIN_DELAY,MAX_DELAY) else DEFAULT_HOLD}
    @JvmStatic fun setHoldOverride(c:Context,radial:Boolean,millis:Int){
        require(millis==DEFAULT_HOLD||millis==SYSTEM_HOLD||millis in MIN_DELAY..MAX_DELAY)
        prefs(c).edit().putInt(if(radial)RADIAL_HOLD else ADD_HOLD,millis).apply()
    }
    @JvmStatic fun resolveHoldTimeout(radial:Boolean,override:Int,deviceTimeout:Int):Long=when {
        override==SYSTEM_HOLD -> deviceTimeout.coerceAtLeast(MIN_DELAY).toLong()
        override>0 -> override.coerceIn(MIN_DELAY,MAX_DELAY).toLong()
        // The app defaults are explicit. Device timing is an opt-in, not a hidden override.
        radial -> 100L
        else -> 250L
    }
    @JvmStatic fun holdTimeout(c:Context,radial:Boolean):Long=
        resolveHoldTimeout(radial,holdOverride(c,radial),ViewConfiguration.getLongPressTimeout())
    @JvmStatic fun animateSeatSwaps(c:Context)=prefs(c).getBoolean(SEAT_SWAPS,true)
    @JvmStatic fun setAnimateSeatSwaps(c:Context,value:Boolean){prefs(c).edit().putBoolean(SEAT_SWAPS,value).apply()}
    @JvmStatic fun arrangeExpanded(c:Context)=prefs(c).getBoolean(ARRANGE,false)
    @JvmStatic fun setArrangeExpanded(c:Context,value:Boolean){prefs(c).edit().putBoolean(ARRANGE,value).apply()}
    @JvmStatic fun doubleTapOverride(c:Context)=prefs(c).getInt(DOUBLE_TAP,0).let{if(it>0)it.coerceIn(MIN_DELAY,MAX_DELAY) else 0}
    @JvmStatic fun setDoubleTapOverride(c:Context,millis:Int){
        require(millis==0||millis in MIN_DELAY..MAX_DELAY)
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
    private fun delayControl(h:MainActivity,parent:LinearLayout,caption:String,key:String,
                             overrideValue:()->Int,effective:()->Int,save:(Int)->Unit,defaultMs:Int?){
        val group=h.vertical().apply{tag="interaction-delay-$key"}
        h.add(group,h.text(caption,14f,MainActivity.TEXT,false),-1,-2,3)
        val top=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
        val field=h.edit("ms",effective().toString()).apply{
            tag="interaction-delay-$key-value"
            contentDescription="$caption in milliseconds"
            inputType=InputType.TYPE_CLASS_NUMBER
            imeOptions=EditorInfo.IME_ACTION_DONE
            gravity=Gravity.CENTER
            setSelectAllOnFocus(true)
        }
        top.addView(field,h.lp(90,48))
        h.appendControl(top,h.text("ms",12f,MainActivity.MUTED,false),-2,-2,5)
        val mode=h.text("",11f,MainActivity.MUTED,false).apply{gravity=Gravity.END}
        top.addView(mode,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(8f)})
        h.add(group,top,-1,-2,0)
        val bar=h.expressiveSlider().apply{
            tag="interaction-delay-$key-slider"
            max=MAX_DELAY-MIN_DELAY
            keyProgressIncrement=10
        }
        h.add(group,bar,-1,SettingsHub.touchDp(h),0)
        val bounds=h.row()
        bounds.addView(h.text("$MIN_DELAY ms",11f,MainActivity.MUTED,false),h.lp(-2,-2))
        bounds.addView(h.text("$MAX_DELAY ms",11f,MainActivity.MUTED,false).apply{gravity=Gravity.END},LinearLayout.LayoutParams(0,-2,1f))
        h.add(group,bounds,-1,-2,5)
        val controls=h.row()
        val system=SettingsHub.readablePill(h,"Use System",false,Runnable{})
        val reset=defaultMs?.let{SettingsHub.readablePill(h,"Default ($it ms)",false,Runnable{})}
        reset?.let{controls.addView(it,LinearLayout.LayoutParams(0,-2,1f))}
        controls.addView(system,LinearLayout.LayoutParams(0,-2,1f))
        h.add(group,controls,-1,-2,4)
        var updating=false
        var edited=false
        fun paint(rewrite:Boolean=true){
            val ms=effective()
            updating=true
            if(rewrite && field.text.toString()!=ms.toString())field.setText(ms.toString())
            bar.progress=ms.coerceIn(MIN_DELAY,MAX_DELAY)-MIN_DELAY
            bar.contentDescription="$caption: $ms ms"
            val source=overrideValue()
            mode.text=when(source){SYSTEM_HOLD->"System";DEFAULT_HOLD->"Default";else->"Custom"}
            updating=false
        }
        fun finishEdit(){
            if(updating)return
            val parsed=field.text.toString().toIntOrNull()
            if(edited&&parsed!=null){val clamped=parsed.coerceIn(MIN_DELAY,MAX_DELAY);if(clamped!=effective())save(clamped)}
            edited=false
            paint()
        }
        h.watch(field,Consumer{entered->
            if(!updating){
                edited=true
                val value=entered.toIntOrNull()
                if(value!=null&&value in MIN_DELAY..MAX_DELAY){save(value);paint(false)}
            }
        })
        field.setOnFocusChangeListener{_,focused->if(!focused)finishEdit()}
        field.setOnEditorActionListener{_,action,_->
            if(action==EditorInfo.IME_ACTION_DONE){
                finishEdit();field.clearFocus()
                (h.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(field.windowToken,0)
                true
            }else false
        }
        bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(seekBar:SeekBar,progress:Int,fromUser:Boolean){
                if(!updating&&fromUser){save(MIN_DELAY+progress);paint()}
            }
            override fun onStartTrackingTouch(seekBar:SeekBar){field.clearFocus()}
            override fun onStopTrackingTouch(seekBar:SeekBar){}
        })
        system.setOnClickListener{field.clearFocus();save(SYSTEM_HOLD);paint()}
        reset?.setOnClickListener{field.clearFocus();save(DEFAULT_HOLD);paint()}
        paint()
        h.add(parent,group,-1,-2,8)
    }

    @JvmStatic fun mount(h:MainActivity,base:LinearLayout){
        val card=h.card()
        h.sectionLine(card,"Interaction defaults","sliders-horizontal",5)
        SettingsHub.tactileToggle(h,card,"Expand Arrange & Display by Default",arrangeExpanded(h),Consumer{setArrangeExpanded(h,it)})
        SettingsHub.tactileToggle(h,card,"Animate Seat Changes",animateSeatSwaps(h),Consumer{setAnimateSeatSwaps(h,it)})
        delayControl(h,card,"Radial Menu Hold Delay","radial", {holdOverride(h,true)}, {holdTimeout(h,true).toInt()}, {setHoldOverride(h,true,it)},100)
        delayControl(h,card,"Add Menu Hold Delay","add-hold", {holdOverride(h,false)}, {holdTimeout(h,false).toInt()}, {setHoldOverride(h,false,it)},250)
        delayControl(h,card,"Add Double-Tap Delay","add-double", {doubleTapOverride(h)}, {doubleTapTimeout(h)}, {setDoubleTapOverride(h,it)},null)
        h.add(card,h.text("Drag a slider or enter a value in milliseconds. System follows your device’s timing.",12f,MainActivity.MUTED,false),-1,-2,0)
        h.add(base,card,-1,-2,8)
    }
}
