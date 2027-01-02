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
    private fun columns(h:MainActivity,size:Int):Int{
        val width=h.sheetWidthEstimateDp()
        return minOf(size,when {
            width>=640 -> 5
            width>=480 || size==4 -> 4
            else -> 3
        })
    }
    private fun tileHeight(h:MainActivity,cols:Int)=minOf(106,maxOf(72,(h.sheetWidthEstimateDp()-28)/cols))
    private fun chromeHeight(h:MainActivity)=if(h.compactSetup())244 else 356
    /** A compact phone initially shows 3.5 rows when available. On larger
     * displays start with the space in the real pane (not the full screen),
     * and leave the remaining space available when the panel is expanded. */
    private fun initialGridHeight(h:MainActivity,rows:Int,tile:Int):Int{
        val w=AdaptiveWindow.of(h);val stride=tile+5
        val compactPhone=w.widthDp<600&&!h.compactSetup()
        val viewportPx=if(h.adaptiveGrim())h.grimInspectorHeight().takeIf{it>0}?:w.heightPx else AdaptiveTransient.height(w)
        val viewport=Math.round(viewportPx/(w.density*h.layoutScale()))
        val room=maxOf(stride,viewport-chromeHeight(h))
        val target=if(compactPhone)minOf(room,3*stride+tile/2) else room
        return minOf(rows*stride,target)
    }
    @JvmStatic fun height(h:MainActivity):Int{
        val size=entries(h).size;val cols=columns(h,size);val rows=(size+cols-1)/cols
        val tile=tileHeight(h,cols)
        val measured=chromeHeight(h)+initialGridHeight(h,rows,tile)
        return if(h.compactSetup())measured else maxOf(520,measured)
    }

    /** The initial intrinsic measurement guides the bottom sheet's first
     * size. The weighted viewport must accept EXACTLY when the user
     * drags the sheet or the side inspector is larger than that first size. */
    private class EditionScroll(h:MainActivity,private val initialHeight:Int):ScrollView(h){
        private var selectedRow:View?=null
        private var revealPending=false
        private var initialOffset:Int?=null
        private var previousViewport=0
        init{PanelScrollbars.style(this);isFillViewport=false;clipToPadding=false;overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS}
        override fun onMeasure(w:Int,ht:Int){
            val mode=View.MeasureSpec.getMode(ht)
            if(mode==View.MeasureSpec.EXACTLY){super.onMeasure(w,ht);return}
            val offered=if(mode==View.MeasureSpec.UNSPECIFIED)initialHeight else minOf(initialHeight,View.MeasureSpec.getSize(ht))
            super.onMeasure(w,View.MeasureSpec.makeMeasureSpec(offered,View.MeasureSpec.AT_MOST))
        }
        fun reveal(row:View?,offset:Int?=null){
            selectedRow=row;revealPending=row!=null;initialOffset=offset
            if(!isLayoutRequested&&height>0)revealNow()
        }
        private fun revealNow(){
            initialOffset?.let{scrollTo(0,it)};initialOffset=null
            val row=selectedRow?:return
            if(height<=0||row.height<=0)return
            if(row.top<scrollY)scrollTo(0,row.top)
            else if(row.bottom>scrollY+height)scrollTo(0,if(row.height>height)row.top else row.bottom-height)
            revealPending=false
        }
        override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
            // Follow a visible selection through a viewport shrink, but never
            // pull the user back to a selection they deliberately scrolled away from.
            val row=selectedRow
            val wasVisible=row!=null&&previousViewport>0&&row.top>=scrollY&&row.bottom<=scrollY+previousViewport
            super.onLayout(changed,l,t,r,b)
            if(revealPending||initialOffset!=null||(wasVisible&&height!=previousViewport))revealNow()
            previousViewport=height
        }
    }
    private fun selected(h:MainActivity,entry:Entry)=entry.key!="@import"&&if(entry.script==null)entry.key==h.data.edition else h.data.edition=="custom"&&GrimoireData.sameScript(entry.script,h.data.publicScript)
    private fun paint(h:MainActivity,tile:LinearLayout,entry:Entry){
        val active=selected(h,entry)
        tile.background=h.bg(if(active)MainActivity.RAISED else MainActivity.SURFACE,if(active)MainActivity.GOLD else MainActivity.LINE,10f)
        tile.isSelected=active
        if(entry.key!="@import")tile.contentDescription=h.homeScriptName(entry.key,entry.script)+if(active)", selected" else ""
    }
    @JvmStatic fun mount(h:MainActivity,l:LinearLayout,choose:BiConsumer<String,JSONArray?>)=mount(h,l,choose,null)

    private fun mount(h:MainActivity,l:LinearLayout,choose:BiConsumer<String,JSONArray?>,offset:Int?){
        val entries=entries(h);val cols=columns(h,entries.size);val tileHeight=tileHeight(h,cols)
        val content=h.vertical().apply{tag="setup-editions-grid"}
        var selectedRow:View?=null
        for(i in entries.indices step cols){
            val rr=h.row()
            for(j in 0 until cols){
                if(i+j>=entries.size){h.weighted(rr,View(h),2);continue}
                val entry=entries[i+j];val tile=h.vertical().apply{tag="setup-edition-"+entry.key;gravity=Gravity.CENTER;setPadding(h.dp(4f),h.dp(4f),h.dp(4f),h.dp(4f))}
                paint(h,tile,entry)
                if(tile.isSelected)selectedRow=rr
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
        val preferred=h.dp(initialGridHeight(h,(entries.size+cols-1)/cols,tileHeight).toFloat())
        val sc=EditionScroll(h,preferred).apply{tag="setup-editions-scroll";addView(content,android.widget.FrameLayout.LayoutParams(-1,-2))}
        l.addView(sc,LinearLayout.LayoutParams(-1,0,1f));sc.reveal(selectedRow,offset)
        val compact=h.compactSetup()
        val title=h.text(h.data.scriptName,13f,MainActivity.TEXT,true).apply{tag="setup-edition-title";gravity=Gravity.CENTER;setSingleLine(true);h.fitLine(this,10f,13f);contentDescription="Selected script: "+h.data.scriptName}
        h.add(l,title,-1,if(compact)24 else 32,if(compact)2 else 4)
        val next=h.pill("Select characters",true){h.showSetup(1)}.apply{tag="setup-edition-next";IconGlyph.apply(this,"arrow-right",MainActivity.ON_ACCENT,19,true);setSingleLine(true);h.fitLine(this,12f,14f)}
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
            l.removeAllViews();mount(h,l,choose,y)
        }else{
            var row:View?=null
            for(entry in current)l.findViewWithTag<LinearLayout>("setup-edition-"+entry.key)?.let{tile->paint(h,tile,entry);if(tile.isSelected)row=tile.parent as? View}
            l.findViewWithTag<EditionScroll>("setup-editions-scroll")?.reveal(row)
        }
        l.findViewWithTag<TextView>("setup-edition-title")?.let{it.text=h.data.scriptName;it.contentDescription="Selected script: "+h.data.scriptName}
    }
}
