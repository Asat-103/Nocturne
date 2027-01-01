package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer

/** Same drag/resize grid as player controls, with an attachment-side preview.
 * Draft preference and dimensions are committed together, or not at all. */
internal class InfoLayoutEditor private constructor(private val h:MainActivity,private val done:Runnable?){
    private val model=h.uiPersonalization
    private val sizes=LinkedHashMap<String,Int>().apply{for(id in model.infoOrder())put(id,if(id=="custom")1 else model.infoSize(id))}
    private val cards=LinkedHashMap<String,FrameLayout>()
    private lateinit var browse:HomeScriptGrid
    private lateinit var actions:HomeScriptGrid
    private var ultra=false
    private lateinit var status:TextView
    private lateinit var earlier:TextView
    private lateinit var later:TextView
    private lateinit var saveButton:TextView
    private lateinit var sideToggle:TextView
    private var selected=model.infoOrder().first()
    private var attachRight=model.infoAttachRight()

    private fun open()=with(h){
        openBottom("Info layout",780,Consumer{root->
            val body=vertical();val browsePane=vertical();val actionPane=vertical()
            val screenHeight=resources.configuration.screenHeightDp
            val split=sheetWidthEstimateDp()>=410&&screenHeight<600
            ultra=split&&screenHeight<420
            val physical= kotlin.math.ceil(touchSize()/(resources.displayMetrics.density*layoutScale())).toInt()
            val cell=if(ultra)maxOf(42,physical) else maxOf(58,SettingsHub.touchDp(h))
            if(split){
                val panes=row();panes.gravity=Gravity.TOP
                panes.addView(browsePane,LinearLayout.LayoutParams(0,-2,1f))
                panes.addView(actionPane,LinearLayout.LayoutParams(0,-2,1.12f).apply{leftMargin=dp(10f)})
                add(body,panes,-1,-2,0)
            }else{
                add(body,browsePane,-1,-2,0);add(body,actionPane,-1,-2,0)
            }
            sectionSubheading(browsePane,"Browse sections")
            browse=HomeScriptGrid(h,3,cell,Consumer{refresh()});browse.tag="info-editor-browse"
            for(id in model.infoOrder())if(UiPersonalization.infoBrowse(id))addTile(browse,id)
            add(browsePane,browse,-1,-2,12)
            sectionSubheading(actionPane,"Always-visible actions")
            actions=HomeScriptGrid(h,3,cell,Consumer{refresh()});actions.tag="info-editor-actions"
            for(id in model.infoOrder())if(!UiPersonalization.infoBrowse(id)&&id!="custom")addTile(actions,id)
            add(actionPane,actions,-1,-2,10)
            root.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f))

            sideToggle=pill("",false,Runnable{attachRight=!attachRight;refresh();haptic()})
            sideToggle.contentDescription="Move attach button to opposite side"
            add(root,sideToggle,-1,if(ultra)physical else SettingsHub.touchDp(h),5)
            val controls=row()
            status=text("",12f,MainActivity.MUTED,false);status.maxLines=2;status.gravity=Gravity.CENTER_VERTICAL
            val td=if(ultra)physical else SettingsHub.touchDp(h)
            controls.addView(status,LinearLayout.LayoutParams(0,if(ultra)touchSize() else maxOf(dp(48f),touchSize()),1f))
            earlier=vectorButton("material:arrow_upward","Move selected information control earlier",Runnable{move(-1)})
            later=vectorButton("material:arrow_downward","Move selected information control later",Runnable{move(1)})
            appendControl(controls,earlier,td,td,4);appendControl(controls,later,td,td,4)
            appendControl(controls,vectorButton("rotate-cw","Reset information layout draft",Runnable{reset()}),td,td,4)
            saveButton=pill("Done",true,Runnable{commit()});saveButton.contentDescription="Save information layout"
            if(ultra){
                saveButton.text="";saveButton.setPadding(0,0,0,0);IconGlyph.apply(saveButton,"check",MainActivity.ON_ACCENT,22,false)
                appendControl(controls,vectorButton("x","Discard",Runnable{dismissUserSheet()}),td,td,4)
                appendControl(controls,saveButton,td,td,4);add(root,controls,-1,td,0)
            }else{
                add(root,controls,-1,SettingsHub.touchDp(h),8)
                val footer=row()
                footer.addView(pill("Discard",false,Runnable{dismissUserSheet()}),LinearLayout.LayoutParams(0,maxOf(dp(48f),touchSize()),1f))
                footer.addView(saveButton,LinearLayout.LayoutParams(0,maxOf(dp(48f),touchSize()),1f).apply{leftMargin=dp(8f)})
                add(root,footer,-1,SettingsHub.touchDp(h),0)
            }
            refresh()
        })
    }

    private fun attachmentPreview():LinearLayout=with(h){
        val box=row();box.gravity=Gravity.CENTER_VERTICAL;box.setPadding(dp(6f),dp(5f),dp(6f),dp(5f))
        val plus=text("",15f,MainActivity.GOLD,false);plus.gravity=Gravity.CENTER;plus.background=bg(MainActivity.RAISED,MainActivity.LINE,8f)
        IconGlyph.apply(plus,"plus",MainActivity.GOLD,22,false)
        val tray=text("Attachments",if(ultra)10.5f else 12f,MainActivity.MUTED,false)
        tray.gravity=Gravity.CENTER;tray.background=bg(MainActivity.SURFACE,MainActivity.LINE,8f)
        val field=LinearLayout.LayoutParams(0,-1,1f);val button=lp(if(ultra)34 else 40,-1)
        if(attachRight){field.rightMargin=dp(6f);box.addView(tray,field);box.addView(plus,button)}
        else {field.leftMargin=dp(6f);box.addView(plus,button);box.addView(tray,field)}
        box.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        box
    }

    private fun addTile(grid:HomeScriptGrid,id:String)=with(h){
        val card=FrameLayout(h);cards[id]=card;card.isFocusable=true;card.isClickable=true
        card.setOnClickListener{selected=id;refresh()}
        if(id=="attach")card.addView(attachmentPreview(),FrameLayout.LayoutParams(-1,-1))
        else {
            val visual=vertical();visual.gravity=Gravity.CENTER
            visual.setPadding(dp(4f),dp(if(ultra)2f else 4f),dp(4f),dp(if(ultra)3f else 7f))
            val icon=text("",14f,MainActivity.GOLD,false);IconGlyph.apply(icon,glyph(id),MainActivity.GOLD,20,false)
            icon.gravity=Gravity.CENTER;add(visual,icon,-1,if(ultra)16 else 25,0)
            val name=text(if(id=="character")"Character" else label(id),if(ultra)10.5f else 12f,MainActivity.TEXT,false)
            name.gravity=Gravity.CENTER;name.maxLines=2;fitTwoLines(name,9f,if(ultra)10.5f else 12f);name.includeFontPadding=false
            add(visual,name,-1,-2,0);visual.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            card.addView(visual,FrameLayout.LayoutParams(-1,-1))
        }
        card.contentDescription=label(id)+" information control; hold to move"
        grid.addTile(id,card,card,true,sizes.getValue(id))
        if(id!="attach"){
            val handle=CornerResizeHandle(h);handle.contentDescription="Resize "+label(id)
            val cap=maxOf(dp(48f),touchSize())
            card.addView(handle,FrameLayout.LayoutParams(cap,cap,Gravity.BOTTOM or Gravity.RIGHT))
            handle.setOnClickListener{
                val previous=sizes.getValue(id)
                val next=if(UiPersonalization.infoBrowse(id)){if(previous==4)6 else 4}else when(previous){1->2;2->4;else->1}
                resize(grid,id,next)
            }
            grid.bindResizeHandle(id,handle){n->resize(grid,id,UiPersonalization.legalInfoSize(id,n))}
        }
    }

    private fun resize(grid:HomeScriptGrid,id:String,n:Int){selected=id;sizes[id]=n;grid.setSpan(id,n);refresh()}
    private fun selectedGrid()=if(UiPersonalization.infoBrowse(selected))browse else actions
    private fun refresh()=with(h){
        for((id,card) in cards){
            val on=id==selected
            card.background=bg(if(id=="show")MainActivity.RAISED else MainActivity.SURFACE,if(on)MainActivity.GOLD else MainActivity.LINE,11f)
            card.isSelected=on
        }
        if(!::status.isInitialized||!::browse.isInitialized||!::actions.isInitialized||!::saveButton.isInitialized)return@with
        cards["attach"]?.let{it.removeAllViews();it.addView(attachmentPreview(),FrameLayout.LayoutParams(-1,-1))}
        sideToggle.visibility=if(selected=="attach")View.VISIBLE else View.GONE
        sideToggle.text=if(attachRight)"Attach Button: Right" else "Attach Button: Left"
        IconGlyph.apply(sideToggle,if(attachRight)"material:arrow_forward" else "material:arrow_back",MainActivity.TEXT,18,true)
        val g=selectedGrid();val i=g.order.indexOf(selected)
        status.text=label(selected)+" · "+HomeGridPacking.sizeLabel(sizes.getValue(selected))
        earlier.isEnabled=i>0;earlier.alpha=if(i>0)1f else .4f
        later.isEnabled=i>=0&&i<g.order.lastIndex;later.alpha=if(later.isEnabled)1f else .4f
        val layout=ArrayList(browse.order).apply{addAll(actions.order);add("custom")}
        val fits=UiPersonalization.infoLayoutFits(layout,sizes);saveButton.isEnabled=fits;saveButton.alpha=if(fits)1f else .45f
        if(!fits)status.text="Fit actions within three rows"
    }
    private fun move(delta:Int)=with(h){
        val g=selectedGrid();val i=g.order.indexOf(selected);val n=i+delta
        if(i>=0&&n in g.order.indices){g.reflow(i,n);g.commit();haptic();refresh()}
    }
    private fun reset(){
        val order=UiPersonalization.defaultInfoOrder()
        for(g in listOf(browse,actions)){
            val subset=if(UiPersonalization.infoBrowse(g.order.first()))order.subList(0,2) else order.subList(2,6).filter{it!="custom"}
            for((i,id) in subset.withIndex()){val from=g.order.indexOf(id);if(from!=i)g.reflow(from,i)}
            g.commit();for(id in subset){val n=UiPersonalization.defaultInfoSize(id);sizes[id]=n;g.setSpan(id,n)}
        }
        selected=order.first();attachRight=false;refresh()
    }
    private fun commit()=with(h){
        try{
            val order=ArrayList(browse.order).apply{addAll(actions.order);add("custom")}
            model.applyInfoLayout(order,sizes,attachRight)
        }catch(_:Exception){toast("Information layout could not be saved");return@with}
        if(done!=null)done.run()else dismissUserSheet()
        toast("Information layout saved")
    }
    companion object{
        @JvmStatic fun show(h:MainActivity,changed:Runnable?)=InfoLayoutEditor(h,changed).open()
        @JvmStatic fun label(id:String)=when(id){"bluffs"->"Demon Bluffs";"tokens"->"Information Tokens";"attach"->"Attachments";"custom"->"New Custom";"character"->"Show Character";else->"Show"}
        @JvmStatic fun glyph(id:String)=when(id){"bluffs"->"users";"tokens"->"layers";"attach","custom"->"plus";"character"->"eye";else->"visibility"}
    }
}
