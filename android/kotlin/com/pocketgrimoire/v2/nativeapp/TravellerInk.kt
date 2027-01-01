package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.TextView

/** Traveller types have no inherited alignment. Keep their public name dual-coloured;
 * actual player alignment remains explicit in Storyteller controls. */
object TravellerInk {
    @JvmStatic fun text(value:CharSequence,team:String,light:Boolean=Color.red(MainActivity.BG)>160):CharSequence {
        if(team!="traveller" || value.length<2)return value
        val s=SpannableString(value)
        var split=(s.length+1)/2
        if(split<s.length && Character.isLowSurrogate(s[split]))split++
        if(split>=s.length)split=s.length-1
        s.setSpan(ForegroundColorSpan(if(light)0xff245b85.toInt() else 0xffa7caff.toInt()),0,split,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(ForegroundColorSpan(if(light)0xff982f3c.toInt() else 0xffef9da4.toInt()),split,s.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }
    @JvmStatic @JvmOverloads fun name(view:TextView,role:GrimoireData.Role,value:CharSequence=view.text) {
        view.text=text(value,role.team)
    }
}
