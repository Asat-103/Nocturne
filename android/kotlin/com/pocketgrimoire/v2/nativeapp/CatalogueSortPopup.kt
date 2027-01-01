@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.IntConsumer

/** One anchored control for directory scope and ordering. No persistent page-height
 * status bar. Curata/All/Partial are content filters, independent of order. */
object CatalogueSortPopup {
    @JvmStatic fun show(a:MainActivity,anchor:View,title:String,
                       scopes:Array<String>,scope:Int,scopeChanged:IntConsumer,
                       labels:Array<String>,glyphs:Array<String>,order:Int,orderChanged:IntConsumer) {
        val short=ScriptTools.shortLandscape(a)
        val f=ExpressiveChoices.Floating(a,anchor,a.dp(if(short)340f else 266f),title)
        fun heading(label:String) {
            val copy=ScriptTools.t(a,label,13,MainActivity.MUTED,false)
            copy.gravity=Gravity.CENTER
            f.body.addView(copy,LinearLayout.LayoutParams(-1,-2))
        }
        heading("Show")
        f.divider()
        val scopeTabs=AnimatedSegments(a,scopes,null,scope) { selected ->
            f.dialog.dismiss()
            if(selected!=scope)scopeChanged.accept(selected)
        }.setSelectionActionAfterAnimation(false)
        scopeTabs.tag="directory-scope-popup"
        f.body.addView(scopeTabs,LinearLayout.LayoutParams(-1,ExpressiveChoices.touch(a)))
        f.divider()
        heading("Sort")
        if(!short) ExpressiveChoices.floatingOptions(f,labels,glyphs,order,orderChanged)
        else {
            // Three columns keep the entire anchored popup reachable when height
            // rather than width is the constraint. Touch targets stay physical 48dp.
            for(start in labels.indices step 3){
                val row=ScriptTools.row(a)
                for(i in start until minOf(start+3,labels.size)) {
                    val selected=i==order
                    val ink=if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT
                    val option=ScriptTools.t(a,labels[i],13,ink,true)
                    option.gravity=Gravity.CENTER;option.maxLines=2
                    option.setPadding(f.dp(3f),0,f.dp(3f),0)
                    option.background=CornerSurface.concentric(ScriptTools.shape(a,if(selected)MainActivity.GOLD else MainActivity.SURFACE,
                        if(selected)0 else MainActivity.LINE,9))
                    if(glyphs.size==labels.size)IconGlyph.apply(option,glyphs[i],ink,16,true)
                    option.isSelected=selected;option.isFocusable=true
                    option.contentDescription=labels[i]+if(selected)", selected" else ""
                    option.setOnClickListener{f.dialog.dismiss();if(i!=order)orderChanged.accept(i)}
                    ScriptTools.press(a,option)
                    row.addView(option,LinearLayout.LayoutParams(0,ExpressiveChoices.touch(a),1f).apply {
                        if(i>start)leftMargin=f.dp(4f)
                    })
                }
                for(i in minOf(start+3,labels.size) until start+3)row.addView(View(a),LinearLayout.LayoutParams(0,1,1f))
                f.body.addView(row,LinearLayout.LayoutParams(-1,ExpressiveChoices.touch(a)).apply{topMargin=f.dp(4f)})
            }
        }
        f.show()
    }
}

