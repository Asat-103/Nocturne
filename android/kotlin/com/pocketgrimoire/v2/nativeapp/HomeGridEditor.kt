package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.IntConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*

/** Single native Home grid and its transactional tile-edit session. Auto uses
 * the same visible script count (plus the Manage tile) in both modes. */
internal class HomeGridEditor(private val h:MainActivity,private val base:LinearLayout){
    companion object {
        private val choices=intArrayOf(0,2,3,4,5)
        @JvmStatic fun columnsLabel(n:Int)=if(n==0)"Auto" else "$n columns"
        @JvmStatic fun columns(preference:Int,availableDp:Int,windowDp:Int,wide:Boolean,scriptCount:Int):Int=
            if(preference in 2..5)preference else if(availableDp>=660&&wide||scriptCount+1==4&&windowDp>=300)4 else 3
        @JvmStatic fun chooseColumns(h:MainActivity,current:Int,changed:IntConsumer){
            h.chooseSheet("Home script columns",choices.map{columnsLabel(it)+(if(it==current)" ✓" else "")}.toTypedArray(),
                {i->changed.accept(choices[i]);h.dismissUserSheet()},h::dismissUserSheet)
        }
    }
    private var editing=false
    private var draftColumns=0
    private val draftOrder=ArrayList<String>()
    private val draftSize=LinkedHashMap<String,Int>()
    private val holder=h.vertical()
    private val tools=h.vertical().apply{gravity=Gravity.CENTER_HORIZONTAL}
    private val editTiles=h.pill("Edit tiles",false,Runnable(::begin))
    private val overlay=FrameLayout(h)
    private val spacer=View(h)
    private lateinit var columnButton:TextView
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun addAction(p:LinearLayout,v:View,width:Int,height:Int,margin:Int){
        p.addView(v,h.lp(width,height).apply{this.height=maxOf(h.touchSize(),dp(height));bottomMargin=dp(margin)})
    }
    fun mount(){
        h.add(base,holder,-1,-2,0)
        val cc=h.image("branding/community-dark.png",192);cc.adjustViewBounds=true;cc.contentDescription="Community created content"
        IconGlyph.apply(editTiles,"sliders-horizontal",TEXT,18,true);h.fitLine(editTiles,11f,14f)
        addAction(tools,editTiles,124,48,14);h.add(tools,cc,if(h.sheetWidthEstimateDp()>=400)176 else 160,60,6);h.add(base,tools,-1,-2,9)
        overlay.tag="home-edit-floating";overlay.visibility=View.GONE;overlay.elevation=dp(16).toFloat()
        val buttons=h.row().apply{setPadding(dp(5),dp(4),dp(5),dp(4));background=h.bg(PANEL,GOLD,13f)}
        val discard=h.pill("Discard",false,Runnable(::finish))
        val done=h.pill("Done",true,Runnable(::commit)).apply{background=h.innerGradient(GOLD,GOLD2,0,13f,5f)}
        IconGlyph.apply(discard,"x",TEXT,17,true);IconGlyph.apply(done,"check",ON_ACCENT,17,true)
        h.fitLine(discard,11f,14f);h.fitLine(done,11f,14f)
        columnButton=h.pill("Auto",false){chooseColumns(h,draftColumns){n->draftColumns=n;paintColumns();draw()}}
        IconGlyph.apply(columnButton,"columns-2",TEXT,17,true);h.fitLine(columnButton,10f,13f)
        h.weighted(buttons,discard,3);h.weighted(buttons,columnButton,3);h.weighted(buttons,done,3)
        overlay.addView(buttons,FrameLayout.LayoutParams(-1,dp(58)))
        val floating=FrameLayout.LayoutParams(-1,dp(58),Gravity.BOTTOM)
        val w=AdaptiveWindow.of(h);var editLeft=dp(14);var editRight=dp(14)
        if(h.adaptiveHomeDesk(w)){
            val rightRegion=h.adaptiveHomeRightRegion(w);val gridWidth=h.adaptiveHomeScriptPaneWidth(w)
            editLeft=w.widthPx-rightRegion+(rightRegion-gridWidth)/2+dp(14)
            editRight=(rightRegion-gridWidth)/2+dp(14)
        }
        floating.setMargins(editLeft,0,editRight,if(w.rail())dp(14) else dp(101))
        h.root.addView(overlay,floating)
        h.add(base,spacer,-1,64,0);spacer.visibility=View.GONE
        draw()
    }
    private fun paintColumns(){
        val label=columnsLabel(draftColumns)
        columnButton.text=if(draftColumns==0)"Auto" else draftColumns.toString()
        columnButton.contentDescription="Home script columns: $label"
        IconGlyph.apply(columnButton,"columns-2",TEXT,17,true)
    }
    private fun begin(){
        if(editing)return
        draftOrder.clear();draftOrder.addAll(h.homeScriptKeys());draftSize.clear();draftSize.putAll(h.uiPersonalization.scriptSizes())
        draftColumns=h.uiPersonalization.homeColumns();editing=true;h.setHomeGridDiscard(Runnable(::finish));paintColumns()
        tools.visibility=View.GONE;spacer.visibility=View.VISIBLE;overlay.visibility=View.VISIBLE;overlay.bringToFront();draw();h.haptic()
    }
    private fun finish(){
        editing=false;h.setHomeGridDiscard(null);overlay.visibility=View.GONE;spacer.visibility=View.GONE;tools.visibility=View.VISIBLE;draw()
    }
    private fun commit(){
        try{h.uiPersonalization.applyHomeLayout(draftSize,draftColumns);h.commitVisibleOrder(draftOrder);finish();h.toast("Home layout saved")}
        catch(_:RuntimeException){h.toast("Could not save Home layout")}
    }
    private fun sizeLabel(size:Int,columns:Int)="${minOf(columns,HomeGridPacking.spanWidth(size))} × ${HomeGridPacking.spanHeight(size)}"
    private fun draw(){
        holder.removeAllViews()
        val map=h.homeScriptMap()
        val keys=if(editing)ArrayList(draftOrder) else h.homeScriptKeys().apply{add("@manage")}
        val w=AdaptiveWindow.of(h)
        val wide=h.adaptiveHomeDesk(w)
        val effectiveWidth=Math.round((if(wide)h.adaptiveHomeScriptPaneWidth(w)else w.widthPx)/(w.density*h.layoutScale()))
        val columns=columns(if(editing)draftColumns else h.uiPersonalization.homeColumns(),effectiveWidth,w.widthDp,wide,h.homeScriptKeys().size)
        val cell=maxOf(if(w.heightDp<480&&wide)50 else 76,minOf(156,(effectiveWidth-40)/columns))
        val grid=HomeScriptGrid(h,columns,cell){order->if(editing){draftOrder.clear();draftOrder.addAll(order)}}.apply{
            tag="home-script-grid"
            contentDescription="Home scripts, $columns columns"
        }
        for(key in keys){
            val script=map[key]
            val tile=FrameLayout(h).apply{setPadding(dp(5),dp(5),dp(5),dp(5));background=h.bg(SURFACE,LINE,12f);isFocusable=true}
            if(key=="@manage"){
                val plus=ImageView(h);plus.setImageDrawable(IconGlyph.drawable(h,"material:add",GOLD,42))
                tile.addView(plus,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER));tile.contentDescription="Manage and add scripts"
                tile.setOnClickListener{h.manageScripts()};grid.addTile(key,tile,tile,false,1);continue
            }
            val name=h.homeScriptName(key,script);val artHost=FrameLayout(h)
            tile.addView(artHost,FrameLayout.LayoutParams(-1,-1).apply{setMargins(dp(3),dp(3),dp(3),dp(3))})
            val art=Runnable{
                artHost.removeAllViews();val logo=ScriptIdentity.homeTileLogo(h,name);logo.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                artHost.addView(logo,FrameLayout.LayoutParams(-1,-1))
                if(editing&&!h.data.reduceMotion){logo.alpha=0f;logo.animate().alpha(1f).setDuration(170).start()}
            };art.run()
            val size=if(editing)draftSize[key]?:1 else h.uiPersonalization.scriptSize(key)
            tile.contentDescription="$name, ${sizeLabel(size,columns)}, hold to edit"
            if(!editing){tile.setOnClickListener{h.openHomeScript(key,script)};tile.setOnLongClickListener{begin();true}}
            val resize=if(editing)CornerResizeHandle(h)else null
            resize?.let{
                it.contentDescription="Resize $name, ${sizeLabel(size,columns)}"
                tile.addView(it,FrameLayout.LayoutParams(maxOf(dp(48),h.touchSize()),maxOf(dp(48),h.touchSize()),Gravity.BOTTOM or Gravity.RIGHT))
            }
            grid.addTile(key,tile,tile,editing,size)
            if(resize!=null){
                val changed=IntConsumer{n->
                    if(n==1)draftSize.remove(key)else draftSize[key]=n
                    grid.setSpan(key,n);resize.contentDescription="Resize $name, ${sizeLabel(n,columns)}"
                    tile.contentDescription="$name, ${sizeLabel(n,columns)}, edit tile";art.run()
                }
                resize.setOnClickListener{
                    val sizes=(1..6).filter{HomeGridPacking.spanWidth(it)<=columns}
                    h.chooseSheet("Tile size",sizes.map{sizeLabel(it,columns)}.toTypedArray(),{i->changed.accept(sizes[i]);h.dismissUserSheet()},h::dismissUserSheet)
                }
                grid.bindResizeHandle(key,resize,changed)
            }
        }
        h.add(holder,grid,-1,-2,8)
    }
}
