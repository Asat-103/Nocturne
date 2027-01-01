package com.pocketgrimoire.v2.nativeapp

import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.IntConsumer
import kotlin.math.abs

/** Shared native filter rows for official catalogue, creator picker and public
 * Homebrew discovery. The original three-column multi-choice semantics and
 * all-selected behavior are preserved. */
internal object GlossaryFilters{
    @JvmStatic fun multi(ui:CharactersUi,host:LinearLayout,title:String,allLabel:String,ids:Array<String>,labels:Array<String>,selected:MutableSet<String>,changed:Runnable){
        val a=ui.a
        ui.add(host,ui.section(title,if(title=="Team")"users" else "book-marked"),-2,9)
        val controls=arrayOfNulls<TextView>(ids.size+1)
        val status=ui.text("",12f,MainActivity.MUTED,false)
        val paint=Runnable{
            val all=selected.size==ids.size
            status.text=when{selected.isEmpty()->"None selected";all->"All selected";else->"${selected.size} of ${ids.size} selected"}
            controls.forEachIndexed{i,v->
                if(v==null)return@forEachIndexed
                val on=if(i==0)all else ids[i-1] in selected
                val label=if(i==0)allLabel else labels[i-1]
                v.isSelected=on;v.text=label
                v.setTextColor(if(on){if(i==0)MainActivity.ON_ACCENT else MainActivity.GOLD}else MainActivity.TEXT)
                v.background=CornerSurface.concentric(a.bg(if(on&&i==0)MainActivity.GOLD else if(on)MainActivity.RAISED else MainActivity.PANEL,if(on)MainActivity.GOLD else MainActivity.LINE,10f))
                v.contentDescription=label+if(on)", selected" else ", not selected"
            }
        }
        val names=arrayOf(allLabel)+labels
        for(i in names.indices step 3){
            val line=ui.row()
            for(j in i until minOf(i+3,names.size)){
                val v=ui.action(names[j],null,false){
                    if(j==0){selected.clear();selected.addAll(ids)}else if(!selected.remove(ids[j-1]))selected.add(ids[j-1])
                    paint.run();a.haptic();changed.run()
                }
                v.setSingleLine(false);v.maxLines=2;v.gravity=Gravity.CENTER
                if(j>0&&title=="Team")CharacterTypeArtwork.applyHeader(v,ids[j-1],ui.dp(22f),ui.dp(4f))
                fit(ui,v);controls[j]=v;ui.weight(line,v,ui.touch(),5)
            }
            for(k in minOf(3,names.size-i) until 3)ui.weight(line,View(a),ui.touch(),5)
            ui.add(host,line,-2,5)
        }
        ui.add(host,status,-2,4);paint.run()
    }
    @JvmStatic fun fit(ui:CharactersUi,v:TextView){
        val base=v.textSize
        v.addOnLayoutChangeListener{_,l,t,r,b,ol,ot,or,ob->
            val available=r-l-v.compoundPaddingLeft-v.compoundPaddingRight-ui.dp(2f)
            if(available>0){
                val p=Paint(v.paint);p.textSize=base
                var largest=0f
                for(word in v.text.toString().split(Regex("\\s+")))largest=maxOf(largest,p.measureText(word))
                val size=maxOf(base*.60f,minOf(base,base*available/maxOf(1f,largest)))
                if(abs(v.textSize-size)>.15f)v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size)
            }
        }
    }
    @JvmStatic fun single(ui:CharactersUi,host:LinearLayout,title:String,names:Array<String>,selected:Int,changed:IntConsumer){
        val a=ui.a
        ui.add(host,ui.section(title,if(title=="Group by")"layout-grid" else "list"),-2,10)
        var active=selected.coerceIn(0,names.lastIndex)
        val controls=arrayOfNulls<TextView>(names.size)
        val paint=Runnable{
            controls.forEachIndexed{j,v->
                if(v==null)return@forEachIndexed
                val on=j==active;v.isSelected=on
                v.setTextColor(if(on)MainActivity.ON_ACCENT else MainActivity.TEXT)
                v.background=CornerSurface.concentric(a.bg(if(on)MainActivity.GOLD else MainActivity.PANEL,if(on)0 else MainActivity.LINE,10f))
                v.contentDescription=names[j]+if(on)", selected" else ""
            }
        }
        for(i in names.indices step 3){
            val row=ui.row()
            for(j in i until minOf(i+3,names.size)){
                val v=ui.action(names[j],null,j==active){active=j;paint.run();a.haptic();changed.accept(j)}
                v.maxLines=2;v.setSingleLine(false);v.gravity=Gravity.CENTER
                fit(ui,v);controls[j]=v;ui.weight(row,v,ui.touch(),5)
            }
            for(k in minOf(3,names.size-i) until 3)ui.weight(row,View(a),ui.touch(),5)
            ui.add(host,row,-2,5)
        }
        paint.run()
    }
}
