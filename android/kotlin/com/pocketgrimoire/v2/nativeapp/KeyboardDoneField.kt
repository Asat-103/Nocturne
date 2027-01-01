@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.WindowInsets
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Done is an in-field affordance, not a permanently separate button. Input
 * is live-saved by callers; Done only finishes the edit, including IME Done.
 * Preserve the multiline notes editor's Enter/newline action.
 */
object KeyboardDoneField {
    @JvmStatic fun wrap(h:MainActivity,field:EditText,description:String,multiline:Boolean):LinearLayout{
        val box=h.row().apply{
            gravity=Gravity.TOP
            isFocusableInTouchMode=true
            tag="keyboard-done-field"
        }
        val inner=FrameLayout(h)
        box.addView(inner,LinearLayout.LayoutParams(0,-1,1f))
        inner.addView(field,FrameLayout.LayoutParams(-1,-1))
        fun finish(){
            val imm=h.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(field.windowToken,0)
            field.clearFocus()
            box.requestFocus()
        }
        if(!multiline){
            field.setSingleLine(true)
            field.imeOptions=EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            field.setOnEditorActionListener{_,id,_->if(id==EditorInfo.IME_ACTION_DONE){finish();true}else false}
        }else{
            field.imeOptions=EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val tick=h.vectorButton("check",description,Runnable{finish()})
        tick.tag="keyboard-done-tick"
        tick.contentDescription=description
        tick.setBackgroundColor(Color.TRANSPARENT)
        tick.setTextColor(MainActivity.GOLD)
        IconGlyph.apply(tick,"check",MainActivity.GOLD,22,false)
        tick.setPadding(0,0,0,0)
        val target=maxOf(h.touchSize(),h.dp(48f))
        inner.addView(tick,FrameLayout.LayoutParams(target,target,Gravity.END or (if(multiline)Gravity.TOP else Gravity.CENTER_VERTICAL)))
        val start=field.paddingStart
        val end=field.paddingEnd
        val top=field.paddingTop
        val bottom=field.paddingBottom
        fun update(active:Boolean){
            val visible=if(active)View.VISIBLE else View.GONE
            if(tick.visibility!=visible)tick.visibility=visible
            val inset=if(active)maxOf(end,target) else end
            if(field.paddingEnd!=inset)field.setPaddingRelative(start,top,inset,bottom)
        }
        var softKeyboardSeen=false
        val previous=field.onFocusChangeListener
        field.setOnFocusChangeListener{v,focused->
            previous?.onFocusChange(v,focused)
            softKeyboardSeen=false
            update(focused)
        }
        // Back can dismiss the IME without removing field focus. Once an IME
        // was visible for this edit, follow its actual visibility as well.
        if(Build.VERSION.SDK_INT>=30)box.setOnApplyWindowInsetsListener{_,insets->
            if(field.hasFocus()){
                val typing=insets.isVisible(WindowInsets.Type.ime())
                if(typing){softKeyboardSeen=true;update(true)}
                else if(softKeyboardSeen)update(false)
            }
            insets
        }
        update(field.hasFocus())
        return box
    }
}
