package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.RAISED

/** Portable player layout editor. All draft mutations remain isolated until Done. */
class PersonalizationEditor private constructor(private val h:MainActivity,private val changed:Runnable?){
    private val model=h.uiPersonalization
    private val order=ArrayList(model.controlOrder())
    private val sizes=LinkedHashMap<String,Int>().apply{for(id in order)put(id,model.controlSize(id))}
    private val cards=LinkedHashMap<String,FrameLayout>()
    private lateinit var grid:HomeScriptGrid
    private var selected=order.first()
    private var reminderRight=model.reminderAddRight()
    private lateinit var status:TextView
    private lateinit var earlier:TextView
    private lateinit var later:TextView
    private lateinit var removeDivider:TextView
    private lateinit var sideToggle:TextView

    private fun open()=with(h){
        openBottom("Player layout",740,Consumer{root->
            val content=vertical();fixed(content,"Character header","user-round")
            grid=HomeScriptGrid(h,3,64,Consumer{ids->order.clear();order.addAll(ids);refresh()})
            for(id in order){val v=tile(id);grid.addTile(id,v,v,true,sizes.getValue(id));bindCorner(id,v)}
            add(content,grid,-1,-2,8);fixed(content,"Remove player · always last","trash-2")
            root.addView(scroll(content),LinearLayout.LayoutParams(-1,0,1f))
            val controls=row();status=text("",12f,MUTED,false);status.maxLines=2;status.gravity=Gravity.CENTER_VERTICAL
            controls.addView(status,LinearLayout.LayoutParams(0,dp(48f),1f))
            earlier=vectorButton("material:arrow_upward","Move selected control earlier",Runnable{move(-1)})
            later=vectorButton("material:arrow_downward","Move selected control later",Runnable{move(1)})
            appendControl(controls,earlier,48,48,4);appendControl(controls,later,48,48,4)
            appendControl(controls,vectorButton("rotate-cw","Reset layout draft",Runnable{reset()}),48,48,4)
            add(root,controls,-1,48,5)
            val dividers=row()
            val horizontal=pill("Horizontal",false,Runnable{addDivider(false)});IconGlyph.apply(horizontal,"minus",TEXT,17,true)
            val verticalLine=pill("Vertical",false,Runnable{addDivider(true)});IconGlyph.apply(verticalLine,"grip-vertical",TEXT,17,true)
            removeDivider=vectorButton("trash-2","Remove selected line",Runnable{deleteDivider()})
            weighted(dividers,horizontal,2);weighted(dividers,verticalLine,2);appendControl(dividers,removeDivider,48,48,4)
            add(root,dividers,-1,48,5)
            sideToggle=pill("",false,Runnable{reminderRight=!reminderRight;refresh();haptic()})
            sideToggle.contentDescription="Move add reminder button to opposite side"
            add(root,sideToggle,-1,48,5)
            val footer=row();weighted(footer,pill("Discard",false,Runnable{dismissUserSheet()}),2)
            val done=pill("Done",true,Runnable{commit()});done.contentDescription="Save layout";weighted(footer,done,2);add(root,footer,-1,48,0)
            refresh()
        })
    }
    private fun fixed(host:LinearLayout,title:String,glyph:String)=with(h){
        val t=text(title,13f,MUTED,false);IconGlyph.apply(t,glyph,MUTED,17,true);t.setPadding(dp(10f),0,dp(10f),0)
        t.gravity=Gravity.CENTER_VERTICAL;t.background=bg(SURFACE,LINE,8f);add(host,t,-1,48,6)
    }
    private fun tile(id:String):FrameLayout=with(h){
        val card=FrameLayout(h);cards[id]=card;card.isFocusable=true;card.isClickable=true
        card.setOnClickListener{selected=id;refresh()}
        if(UiPersonalization.divider(id)){
            val line=vertical();line.gravity=Gravity.CENTER;line.setPadding(dp(6f),dp(6f),dp(6f),dp(6f))
            val rule=View(h);rule.setBackgroundColor(GOLD)
            if(UiPersonalization.verticalDivider(id))line.addView(rule,LinearLayout.LayoutParams(dp(2f),0,1f))
            else add(line,rule,-1,2,7)
            val name=text(if(UiPersonalization.verticalDivider(id))"Vertical line" else "Horizontal line",11f,MUTED,false);name.gravity=Gravity.CENTER;add(line,name,-1,-2,0)
            card.addView(line,FrameLayout.LayoutParams(-1,-1));card.contentDescription=label(id)+" · hold to move"
        } else if(id=="reminders"){
            card.addView(reminderPreview(),FrameLayout.LayoutParams(-1,-1));card.contentDescription="Reminders control. Hold to move. Use the side control to change add button placement."
        } else {
            val content=vertical();content.gravity=Gravity.CENTER;content.setPadding(dp(4f),dp(3f),dp(4f),dp(8f))
            val icon=text("",15f,GOLD,false);IconGlyph.apply(icon,glyph(id),GOLD,21,false);icon.gravity=Gravity.CENTER;add(content,icon,-1,26,0)
            val title=text(label(id),12f,TEXT,false);title.gravity=Gravity.CENTER;title.maxLines=2;title.includeFontPadding=false;add(content,title,-1,-2,2)
            content.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            card.addView(content,FrameLayout.LayoutParams(-1,-1));card.contentDescription=label(id)+" control. Hold to move."
        }
        card
    }
    private fun reminderPreview():LinearLayout=with(h){
        val container=row();container.gravity=Gravity.CENTER_VERTICAL;container.setPadding(dp(6f),dp(6f),dp(6f),dp(6f))
        val plus=text("",15f,GOLD,false);plus.gravity=Gravity.CENTER;plus.background=bg(RAISED,LINE,8f);IconGlyph.apply(plus,"plus",GOLD,22,false)
        val tray=text("Reminders",12f,MUTED,false);tray.gravity=Gravity.CENTER;tray.background=bg(SURFACE,LINE,8f)
        val trayP=LinearLayout.LayoutParams(0,-1,1f);val plusP=lp(40,-1)
        if(reminderRight){trayP.rightMargin=dp(6f);container.addView(tray,trayP);container.addView(plus,plusP)}
        else{trayP.leftMargin=dp(6f);container.addView(plus,plusP);container.addView(tray,trayP)}
        container.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        container
    }
    private fun legal(id:String,n:Int)=if(UiPersonalization.verticalDivider(id))if(HomeGridPacking.spanHeight(n)>1)5 else 1 else n
    private fun bindCorner(id:String,tile:FrameLayout)=with(h){
        if(UiPersonalization.fixedWidthControl(id))return@with
        val handle=CornerResizeHandle(h);handle.tag="layout_resize";handle.contentDescription="Resize "+label(id)
        tile.addView(handle,FrameLayout.LayoutParams(dp(48f),dp(48f),Gravity.RIGHT or Gravity.BOTTOM))
        handle.setOnClickListener{
            selected=id;val n=if(UiPersonalization.verticalDivider(id)){if(sizes[id]==5)1 else 5}else sizes.getValue(id)%6+1
            sizes[id]=n;grid.setSpan(id,n);refresh()
        }
        grid.bindResizeHandle(id,handle){raw->val n=legal(id,raw);sizes[id]=n;if(n!=raw)grid.setSpan(id,n);selected=id;refresh()}
    }
    private fun refresh()=with(h){
        for((id,v) in cards){val active=id==selected;v.background=bg(if(id=="show")RAISED else SURFACE,if(active)GOLD else LINE,10f);v.isSelected=active}
        if(!::status.isInitialized)return@with
        val i=order.indexOf(selected);status.text=label(selected)+" · "+HomeScriptGrid.sizeLabel(sizes.getValue(selected))
        earlier.isEnabled=i>0;earlier.alpha=if(i>0)1f else .4f;later.isEnabled=i<order.lastIndex;later.alpha=if(i<order.lastIndex)1f else .4f
        removeDivider.isEnabled=UiPersonalization.divider(selected);removeDivider.alpha=if(removeDivider.isEnabled)1f else .4f
        if(::sideToggle.isInitialized){
            cards["reminders"]?.let{v->v.removeAllViews();v.addView(reminderPreview(),FrameLayout.LayoutParams(-1,-1))}
            sideToggle.text=if(reminderRight)"Add reminder · right" else "Add reminder · left"
            IconGlyph.apply(sideToggle,if(reminderRight)"material:arrow_forward" else "material:arrow_back",TEXT,18,true)
        }
    }
    private fun move(delta:Int)=with(h){
        val i=order.indexOf(selected);val j=i+delta;if(i<0||j !in order.indices)return@with
        grid.reflow(i,j);grid.commit();haptic()
    }
    private fun addDivider(vertical:Boolean)=with(h){
        if(order.count{UiPersonalization.divider(it)}>=6){toast("Up to six spacing lines");return@with}
        val prefix=if(vertical)"divider-v:" else "divider:"
        val id=(1..6).map{prefix+it}.first{it !in order};val after=(order.indexOf(selected)+1).coerceAtLeast(0)
        val span=UiPersonalization.defaultControlSize(id);sizes[id]=span
        val v=tile(id);grid.addTile(id,v,v,true,span);bindCorner(id,v);order.add(id)
        grid.reflow(order.lastIndex,after);selected=id;grid.commit();refresh()
        if(!data.reduceMotion){v.alpha=0f;v.animate().alpha(1f).setDuration(180).start()};haptic()
    }
    private fun deleteDivider(){
        if(!UiPersonalization.divider(selected))return
        val id=selected;val at=order.indexOf(id);grid.reflow(at,order.lastIndex)
        grid.tiles.remove(id)?.let(grid::removeView);grid.order.remove(id);grid.sizes.remove(id);cards.remove(id);sizes.remove(id)
        grid.requestLayout();selected=grid.order[minOf(at,grid.order.lastIndex)];grid.commit();refresh()
    }
    private fun reset(){
        while(order.any{UiPersonalization.divider(it)}){selected=order.first{UiPersonalization.divider(it)};deleteDivider()}
        val defaults=UiPersonalization.defaultControls()
        for(id in defaults)if(UiPersonalization.divider(id)&&id !in grid.order){
            val n=UiPersonalization.defaultControlSize(id);sizes[id]=n;val v=tile(id);grid.addTile(id,v,v,true,n);bindCorner(id,v);order.add(id)
        }
        for((i,id) in defaults.withIndex()){val from=grid.order.indexOf(id);if(from!=i)grid.reflow(from,i)}
        grid.commit();for(id in order){val n=UiPersonalization.defaultControlSize(id);sizes[id]=n;grid.setSpan(id,n)}
        reminderRight=false;selected=order.first();refresh()
    }
    private fun commit()=with(h){
        try{model.applyControls(order,sizes,reminderRight)}catch(_:Exception){toast("Layout could not be saved");return@with}
        changed?.run();dismissUserSheet();toast("Player layout saved")
    }

    companion object{
        @JvmStatic fun show(h:MainActivity,changed:Runnable?)=PersonalizationEditor(h,changed).open()
        @JvmStatic fun label(id:String):String=if(UiPersonalization.divider(id))if(UiPersonalization.verticalDivider(id))"Vertical line" else "Horizontal line" else when(id){
            "name"->"Player name";"shroud"->"Shroud";"ghost"->"Ghost vote";"alignment"->"Alignment";"show"->"Show character";"reminders"->"Reminders";"change"->"Change role";"swap"->"Swap roles";"shown"->"Shown role";"rotate"->"Rotate 90°";"front"->"Bring to front";"back"->"Send to back";"notes"->"Player notes";else->id}
        @JvmStatic fun glyph(id:String):String=if(UiPersonalization.divider(id))if(UiPersonalization.verticalDivider(id))"grip-vertical" else "minus" else when(id){
            "name"->"user-round";"shroud"->"shroud";"ghost"->"ghost";"alignment"->"shield";"show"->"visibility";"reminders"->"plus";"change"->"refresh-cw";"swap"->"arrow-left-right";"shown"->"user-round";"rotate"->"rotate-cw";"front"->"material:arrow_upward";"back"->"material:arrow_downward";else->"notebook-pen"}
    }
}
