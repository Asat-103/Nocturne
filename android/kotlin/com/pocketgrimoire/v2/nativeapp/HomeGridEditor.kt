package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.IntConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD2
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Single native Home grid and its transactional tile-edit session. Auto uses
 * the same visible script count (plus the Manage tile) in both modes. */
internal class HomeGridEditor(private val h:MainActivity,private val base:LinearLayout){
    companion object {
        private val choices=intArrayOf(0,2,3,4,5)
        @JvmStatic fun columnsLabel(n:Int)=if(n==0)"Auto" else "$n Columns"
        @JvmStatic fun columns(preference:Int,availableDp:Int,windowDp:Int,wide:Boolean,scriptCount:Int):Int=
            if(preference in 2..5) preference else if(!wide && windowDp>=600 && scriptCount<=3) 2 else if((wide || windowDp>=600) && availableDp>=820 && scriptCount>3) 5 else if((wide || windowDp>=600) && availableDp>=500) 4 else if(wide && (availableDp<350 || scriptCount<=3 && availableDp<470)) 2 else 3
        @JvmStatic fun chooseColumns(h:MainActivity,current:Int,changed:IntConsumer){
            h.openBottom("Home script columns",390){ panel ->
                val list=h.vertical().apply{background=h.bg(SURFACE,LINE,13f);clipToOutline=true}
                val target=maxOf(h.touchSize(),h.dp(52f))
                for(n in choices){
                    if(n!=choices.first())h.actionDivider(list)
                    val selected=n==current
                    val row=h.actionRow("columns-2",columnsLabel(n),Runnable{
                        h.closeSheet();changed.accept(n)
                    }).apply {
                        gravity=Gravity.CENTER_VERTICAL;isSelected=selected
                        background=h.actionSurface(android.graphics.Color.TRANSPARENT,0,0f,TEXT)
                        contentDescription=columnsLabel(n)+(if(selected)", selected" else "")
                    }
                    val icon=row.getChildAt(0) as ImageView
                    icon.setImageDrawable(ColumnsGlyph(n,if(selected)GOLD else MUTED))
                    val check=row.getChildAt(2) as ImageView
                    check.setImageDrawable(if(selected)IconGlyph.drawable(h,"check",GOLD,18)else null)
                    list.addView(row,LinearLayout.LayoutParams(-1,target))
                }
                panel.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f))
            }
        }
    }
    /** Native line diagram showing the actual number of grid columns, not a
     * generic navigation chevron. Auto deliberately shows a two-row adaptive grid. */
    private class ColumnsGlyph(private val n:Int,private val tint:Int):Drawable(){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c:Canvas){
            val r=bounds;val w=r.width().toFloat();val height=r.height().toFloat()
            if(w<=0||height<=0)return
            p.color=tint;p.strokeWidth=minOf(w,height)*.047f;p.style=Paint.Style.STROKE
            fun line(cols:Int,top:Float,bottom:Float){
                val inset=.12f*w;val gap=.05f*w;val cell=(w-2*inset-(cols-1)*gap)/cols
                repeat(cols){i->val x=r.left+inset+i*(cell+gap)
                    c.drawRoundRect(x,top,x+cell,bottom,w*.045f,w*.045f,p)}
            }
            if(n==0){line(2,r.top+.17f*height,r.top+.43f*height);line(3,r.top+.57f*height,r.top+.83f*height)}
            else line(n,r.top+.18f*height,r.top+.82f*height)
        }
        override fun setAlpha(alpha:Int){p.alpha=alpha;invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){p.colorFilter=filter;invalidateSelf()}
        @Suppress("DEPRECATION") override fun getOpacity()=PixelFormat.TRANSLUCENT
        override fun getIntrinsicWidth()=30
        override fun getIntrinsicHeight()=30
    }
    private var editing=false
    private var draftColumns=0
    private val draftOrder=ArrayList<String>()
    private val draftSize=LinkedHashMap<String,Int>()
    private val holder=h.vertical()
    private val tools=h.vertical().apply{gravity=Gravity.CENTER_HORIZONTAL}
    private val editTiles=h.pill("Edit tiles",false,Runnable(::begin)).apply{tag="hint-home-edit"}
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
        val tablet=AdaptiveWindow.of(h).workspace()
        editTiles.setSingleLine(true);editTiles.ellipsize=null;editTiles.setPadding(dp(12),0,dp(12),0)
        addAction(tools,editTiles,if(tablet)164 else 136,48,if(tablet)10 else 14)
        h.add(tools,cc,if(tablet)136 else if(h.sheetWidthEstimateDp()>=400)176 else 160,if(tablet)52 else 60,6)
        h.add(base,tools,-1,-2,9)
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
        else if(w.workspace()){
            val centered=(w.contentWidthPx()-minOf(w.contentWidthPx(),Math.round(680*w.density)))/2
            editLeft=centered+dp(20);editRight=centered+dp(20)
        }
        floating.setMargins(editLeft,0,editRight,if(w.rail())dp(14) else dp(101))
        (h.root ?: return).addView(overlay,floating)
        h.add(base,spacer,-1,64,0);spacer.visibility=View.GONE
        draw()
    }
    private fun paintColumns(){
        val label=columnsLabel(draftColumns)
        columnButton.text=if(draftColumns==0)"Auto" else draftColumns.toString()
        columnButton.contentDescription="Home script columns: $label"
        IconGlyph.apply(columnButton,"columns-2",TEXT,17,true)
    }
    private fun begin(){begin(null)}
    private fun begin(grid:HomeScriptGrid?){
        if(editing)return
        draftOrder.clear();draftOrder.addAll(h.homeScriptKeys());draftSize.clear();draftSize.putAll(h.uiPersonalization.scriptSizes())
        draftColumns=h.uiPersonalization.homeColumns();editing=true;h.setHomeGridDiscard(Runnable(::finish));paintColumns()
        tools.visibility=View.GONE;spacer.visibility=View.VISIBLE;overlay.visibility=View.VISIBLE;overlay.bringToFront()
        if(grid==null){draw();h.haptic()}else{
            grid.removeManageTile()
            val map=h.homeScriptMap()
            for(key in grid.order){val tile=grid.tiles.getValue(key) as FrameLayout
                decorateEditTile(grid,key,tile,h.homeScriptName(key,map[key]),grid.sizes[key]?:1)
            }
        }
    }
    private fun finish(){
        editing=false;h.setHomeGridDiscard(null);overlay.visibility=View.GONE;spacer.visibility=View.GONE;tools.visibility=View.VISIBLE;draw()
    }
    private fun commit(){
        try{h.uiPersonalization.applyHomeLayout(draftSize,draftColumns);h.commitVisibleOrder(draftOrder);finish();h.toast("Home layout saved")}
        catch(_:RuntimeException){h.toast("Could not save Home layout")}
    }
    private fun sizeLabel(size:Int,columns:Int)="${minOf(columns,HomeGridPacking.spanWidth(size))} × ${HomeGridPacking.spanHeight(size)}"
    private fun paintArt(host:FrameLayout,name:String){
        host.removeAllViews();val logo=ScriptIdentity.homeTileLogo(h,name);logo.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        host.addView(logo,FrameLayout.LayoutParams(-1,-1))
        if(editing&&!h.data.reduceMotion){logo.alpha=0f;logo.animate().alpha(1f).setDuration(170).start()}
    }
    private fun decorateEditTile(grid:HomeScriptGrid,key:String,tile:FrameLayout,name:String,size:Int){
        val columns=grid.columns;val artHost=tile.getChildAt(0) as FrameLayout
        tile.contentDescription="$name, ${sizeLabel(size,columns)}, edit tile"
        tile.setOnClickListener(null);tile.isClickable=true;grid.bindMoveAccessibility(key,tile)
        val resize=CornerResizeHandle(h).apply{contentDescription="Resize $name, ${sizeLabel(size,columns)}"}
        tile.addView(resize,FrameLayout.LayoutParams(maxOf(dp(48),h.touchSize()),maxOf(dp(48),h.touchSize()),Gravity.BOTTOM or Gravity.RIGHT))
        val changed=IntConsumer{n->
            if(n==1)draftSize.remove(key)else draftSize[key]=n
            grid.setSpan(key,n);resize.contentDescription="Resize $name, ${sizeLabel(n,columns)}"
            tile.contentDescription="$name, ${sizeLabel(n,columns)}, edit tile";paintArt(artHost,name)
        }
        resize.setOnClickListener{
            val sizes=(1..6).filter{HomeGridPacking.spanWidth(it)<=columns}
            h.chooseSheet("Tile Size",sizes.map{sizeLabel(it,columns)}.toTypedArray(),{i->changed.accept(sizes[i]);h.dismissUserSheet()},h::dismissUserSheet)
        }
        grid.bindResizeHandle(key,resize,changed)
    }
    private fun draw(){
        holder.removeAllViews()
        val map=h.homeScriptMap()
        val keys=if(editing)ArrayList(draftOrder) else h.homeScriptKeys().apply{add("@manage")}
        val w=AdaptiveWindow.of(h)
        val wide=h.adaptiveHomeDesk(w)
        val effectiveWidth=Math.round((if(wide)h.adaptiveHomeScriptPaneWidth(w)else if(w.workspace())minOf(w.contentWidthPx(),Math.round(680*w.density)) else w.widthPx)/(w.density*h.layoutScale()))
        val columns=columns(if(editing)draftColumns else h.uiPersonalization.homeColumns(),effectiveWidth,w.widthDp,wide,h.homeScriptKeys().size)
        val cell=maxOf(if(w.heightDp<480&&wide)50 else 76,minOf(if(w.workspace()&&!wide)300 else if(w.separatingHinge()!=null)220 else if(w.workspace())200 else 156,(effectiveWidth-40)/columns))
        val grid=HomeScriptGrid(h,columns,cell){order->if(editing){draftOrder.clear();draftOrder.addAll(order)}}.apply{
            tag="home-script-grid"
            contentDescription="Home scripts, $columns columns"
        }
        for(key in keys){
            val script=map[key]
            val tile=FrameLayout(h).apply{setPadding(dp(5),dp(5),dp(5),dp(5));background=h.bg(SURFACE,LINE,12f);isFocusable=true}
            if(key=="@manage"){
                val edit=ImageView(h);edit.setImageDrawable(IconGlyph.drawable(h,"pencil",GOLD,28))
                tile.addView(edit,FrameLayout.LayoutParams(dp(36),dp(36),Gravity.CENTER));tile.contentDescription="Manage scripts";tile.tag="home-manage-scripts"
                tile.setOnClickListener{h.manageScripts()};tile.setOnLongClickListener{h.manageScripts();true};grid.addTile(key,tile,tile,false,1);continue
            }
            val name=h.homeScriptName(key,script);val artHost=FrameLayout(h)
            tile.addView(artHost,FrameLayout.LayoutParams(-1,-1).apply{setMargins(dp(3),dp(3),dp(3),dp(3))})
            paintArt(artHost,name)
            val size=if(editing)draftSize[key]?:1 else h.uiPersonalization.scriptSize(key)
            tile.contentDescription="$name, ${sizeLabel(size,columns)}, hold to edit"
            if(!editing)tile.setOnClickListener{h.openHomeScript(key,script)}
            grid.addTile(key,tile,tile,false,size)
            grid.bindHomeDrag(key,tile){begin(grid)}
            if(editing)decorateEditTile(grid,key,tile,name,size)
        }
        h.add(holder,grid,-1,-2,8)
    }
}
