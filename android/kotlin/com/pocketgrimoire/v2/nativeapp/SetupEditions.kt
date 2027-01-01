package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.util.function.BiConsumer

/** The Setup edition page is a retained native page. Selection changes only its
 * tile state, title, and dependent hidden character page, never the enclosing sheet.
 */
internal object SetupEditions {
    private data class Entry(val key:String,val script:JSONArray?)
    private fun entries(h:MainActivity):List<Entry>{
        val map=h.homeScriptMap();val keys=LinkedHashSet<String>()
        for(key in h.data.scriptOrder)if(map.containsKey(key))keys.add(key)
        keys.addAll(map.keys);keys.add("@import")
        return keys.map{Entry(it,map[it])}
    }
    private fun columns(size:Int)=if(size==4)4 else 3
    private fun tileHeight(h:MainActivity,cols:Int)=minOf(106,maxOf(72,(h.sheetWidthEstimateDp()-28)/cols))
    @JvmStatic fun height(h:MainActivity):Int{
        val size=entries(h).size;val cols=columns(size);val rows=(size+cols-1)/cols
        // Persistent actions, heading/handle, tabs, title/footer, sheet padding + rows.
        // The sheet's own max-height clamps larger libraries; only the tiles scroll.
        val measured=(if(h.compactSetup())244 else 356)+rows*(tileHeight(h,cols)+5)
        return if(h.compactSetup())measured else maxOf(520,measured)
    }
    private fun selected(h:MainActivity,entry:Entry)=entry.key!="@import"&&if(entry.script==null)entry.key==h.data.edition else h.data.edition=="custom"&&GrimoireData.sameScript(entry.script,h.data.publicScript)
    private fun paint(h:MainActivity,tile:LinearLayout,entry:Entry){
        val active=selected(h,entry)
        tile.background=h.bg(if(active)MainActivity.RAISED else MainActivity.SURFACE,if(active)MainActivity.GOLD else MainActivity.LINE,10f)
        tile.isSelected=active
        if(entry.key!="@import")tile.contentDescription=h.homeScriptName(entry.key,entry.script)+if(active)", selected" else ""
    }
    @JvmStatic fun mount(h:MainActivity,l:LinearLayout,choose:BiConsumer<String,JSONArray?>){
        val entries=entries(h);val cols=columns(entries.size);val tileHeight=tileHeight(h,cols)
        val content=h.vertical().apply{tag="setup-editions-grid"}
        for(i in entries.indices step cols){
            val rr=h.row()
            for(j in 0 until cols){
                if(i+j>=entries.size){h.weighted(rr,View(h),2);continue}
                val entry=entries[i+j];val tile=h.vertical().apply{tag="setup-edition-"+entry.key;gravity=Gravity.CENTER;setPadding(h.dp(4f),h.dp(4f),h.dp(4f),h.dp(4f))}
                paint(h,tile,entry)
                if(entry.key=="@import"){
                    val import=Runnable{h.importScriptMenu{h.showSetup(0)}}
                    // The whole tile is the affordance; avoid placing a second
                    // independently styled/clickable button inside it.
                    val icon=ImageView(h).apply{
                        setImageDrawable(IconGlyph.drawable(h,"plus",MainActivity.TEXT,34))
                        scaleType=ImageView.ScaleType.CENTER
                        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                    tile.addView(icon,LinearLayout.LayoutParams(h.dp(42f),h.dp(42f)))
                    tile.isFocusable=true;tile.setOnClickListener{import.run()}
                    tile.contentDescription="Import custom script";h.pressFeedback(tile)
                }else{
                    h.add(tile,ScriptIdentity.logo(h,h.homeScriptName(entry.key,entry.script)),-1,tileHeight-10,0)
                    tile.setOnClickListener{if(!selected(h,entry))choose.accept(entry.key,entry.script)}
                }
                rr.addView(tile,LinearLayout.LayoutParams(0,h.dp(tileHeight.toFloat()),1f).apply{setMargins(h.dp(2f),0,h.dp(2f),0)})
            }
            h.add(content,rr,-1,tileHeight,5)
        }
        val sc=h.scroll(content).apply{tag="setup-editions-scroll"};l.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
        val compact=h.compactSetup()
        val title=h.text(h.data.scriptName,13f,MainActivity.TEXT,true).apply{tag="setup-edition-title";gravity=Gravity.CENTER;setSingleLine(true);h.fitLine(this,10f,13f);contentDescription="Selected script: "+h.data.scriptName}
        if(!compact)h.add(l,title,-1,32,4)
        val next=h.pill("Select characters",true){h.showSetup(1)}.apply{IconGlyph.apply(this,"arrow-right",MainActivity.ON_ACCENT,19,true);setSingleLine(true);h.fitLine(this,12f,14f)}
        h.setupAction(l,next,52,if(compact)2 else 6)
    }

    @JvmStatic fun refresh(h:MainActivity,l:LinearLayout,choose:BiConsumer<String,JSONArray?>){
        val current=entries(h)
        val grid=l.findViewWithTag<LinearLayout>("setup-editions-grid")
        val oldKeys=ArrayList<String>()
        if(grid!=null)for(i in 0 until grid.childCount){
            val row=grid.getChildAt(i) as? ViewGroup?:continue
            for(j in 0 until row.childCount){val tag=row.getChildAt(j).tag as? String?:continue;if(tag.startsWith("setup-edition-"))oldKeys.add(tag.removePrefix("setup-edition-"))}
        }
        if(oldKeys!=current.map{it.key}){
            val y=l.findViewWithTag<ScrollView>("setup-editions-scroll")?.scrollY?:0
            l.removeAllViews();mount(h,l,choose);l.findViewWithTag<ScrollView>("setup-editions-scroll")?.let{it.post{it.scrollTo(0,y)}}
        }else for(entry in current)l.findViewWithTag<LinearLayout>("setup-edition-"+entry.key)?.let{paint(h,it,entry)}
        l.findViewWithTag<TextView>("setup-edition-title")?.let{it.text=h.data.scriptName;it.contentDescription="Selected script: "+h.data.scriptName}
    }
}
