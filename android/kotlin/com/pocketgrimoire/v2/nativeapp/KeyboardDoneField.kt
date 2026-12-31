package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout

/**
 * A stable full-size confirm target beside private typing fields.  The text is
 * already live-saved by the caller; Done only finishes input. Multiline notes
 * retain Enter/newline and can dismiss IME with the visible tick.
 */
object KeyboardDoneField {
    @JvmStatic fun wrap(h:MainActivity,field:EditText,description:String,multiline:Boolean):LinearLayout{
        val box=h.row().apply{
            gravity=Gravity.TOP
            isFocusableInTouchMode=true
            tag="keyboard-done-field"
        }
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
        box.addView(field,LinearLayout.LayoutParams(0,-1,1f))
        val tick=h.vectorButton("check",description,Runnable{finish()})
        tick.tag="keyboard-done-tick"
        tick.contentDescription=description
        val target=maxOf(h.touchSize(),h.dp(48f))
        box.addView(tick,LinearLayout.LayoutParams(target,target).apply{marginStart=h.dp(5f)})
        return box
    }
}
