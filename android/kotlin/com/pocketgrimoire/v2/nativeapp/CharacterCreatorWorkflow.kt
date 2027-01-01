package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Native draft editor; changes only ScriptBuilderModel, never active seats.
 * Uses the existing shared export codec/renderer and character catalogue. */
internal class CharacterCreatorWorkflow(private val ui:CharactersUi){
    private val a=ui.a
    private val data=ui.data
    private val model get()=ui.model
    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun row()=ui.row()
    private fun column()=ui.column()
    private fun text(s:String,size:Int,color:Int,bold:Boolean)=ui.text(s,size.toFloat(),color,bold)
    private fun action(s:String,glyph:String?,primary:Boolean,run:Runnable)=ui.action(s,glyph,primary,run)
    private fun add(parent:LinearLayout,child:View,height:Int,gap:Int)=ui.add(parent,child,height,gap)
    private fun weight(parent:LinearLayout,child:View,height:Int,gap:Int)=ui.weight(parent,child,height,gap)
    fun mount(){
        val body=ui.body?:return
        val scroll=PanelScrollbars.create(a);ui.creatorScroll=scroll
        scroll.isVerticalScrollBarEnabled=false;scroll.clipToPadding=true
        val page=column().apply{setPadding(0,dp(10),0,dp(16))}
        scroll.addView(page);body.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val metadata=ui.surface(14).apply{setPadding(dp(12),dp(7),dp(12),dp(12))}
        val titleBar=row()
        val titleLabel=ui.label("Script Details")
        IconGlyph.apply(titleLabel,"file-text",MainActivity.GOLD,18,true);titleLabel.gravity=Gravity.START or Gravity.CENTER_VERTICAL
        titleBar.addView(titleLabel,LinearLayout.LayoutParams(0,-2,1f))
        val reset=ui.icon("rotate-cw","Reset draft"){a.confirm("Clear this script draft? Saved scripts are not affected."){model.reset();ui.renderMode()}}
        reset.background=ColorDrawable(Color.TRANSPARENT)
        titleBar.addView(reset,LinearLayout.LayoutParams(touch(),touch()));add(metadata,titleBar,-2,0)
        val title=ui.field("Script Title",model.title()){s->model.setTitle(s);updateActions()}
        title.filters=arrayOf(InputFilter.LengthFilter(160));title.contentDescription="Script Title";add(metadata,title,touch(),7)
        val author=ui.field("Author",model.author(),model::setAuthor)
        author.filters=arrayOf(InputFilter.LengthFilter(160));author.contentDescription="Script author";add(metadata,author,touch(),10)
        val kind=AnimatedSegments(a,arrayOf("Full","Teensyville"),null,if(model.kind()=="Teensyville")1 else 0){i->model.setKind(if(i==0)"Full" else "Teensyville");updateActions()}
        add(metadata,kind,touch(),12);add(page,metadata,-2,0)
        ui.separate(page,12)
        val rosterBar=row().apply{gravity=Gravity.CENTER_VERTICAL}
        val count=text("",15,MainActivity.GOLD,true);ui.rosterCount=count
        IconGlyph.apply(count,"users",MainActivity.GOLD,18,true)
        if(Build.VERSION.SDK_INT>=28)count.isAccessibilityHeading=true
        rosterBar.addView(count,LinearLayout.LayoutParams(0,-2,1f))
        val addChars=action("Add","material:add",true,Runnable(::pickCharacters));ui.addCharactersButton=addChars
        rosterBar.addView(addChars,LinearLayout.LayoutParams(dp(105),touch()));add(page,rosterBar,-2,9)
        val breakdown=text("",12,MainActivity.MUTED,false).apply{visibility=View.GONE};ui.rosterBreakdown=breakdown;add(page,breakdown,-2,6)
        val warning=action("Warnings","triangle-alert",false,Runnable(::showWarnings));ui.warningButton=warning
        warning.setTextColor(MainActivity.GOLD);warning.background=a.bg(MainActivity.SURFACE,MainActivity.GOLD,10f);add(page,warning,touch(),10)
        val roster=column();ui.rosterContainer=roster;add(page,roster,-2,10);refreshRoster()
        val footer=row()
        val preview=action("Preview","material:visibility",false,Runnable(::preview));ui.previewButton=preview
        val save=ui.icon("material:bookmark_border","Save script",Runnable(::save));ui.saveButton=save
        val export=action("Export","material:share",true,Runnable(::export));ui.exportButton=export
        weight(footer,preview,touch(),6);footer.addView(save,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(6)})
        weight(footer,export,touch(),6);add(body,footer,-2,10);updateActions()
    }
    fun refreshRoster(){
        val container=ui.rosterContainer?:return
        val y=ui.creatorScroll?.scrollY?:0
        container.removeAllViews()
        val selected=model.selected()
        val countLabel="${selected.size} "+if(selected.size==1)"character" else "characters"
        ui.rosterCount?.let{count->
            count.text=countLabel;IconGlyph.apply(count,"users",MainActivity.GOLD,18,true)
            count.gravity=Gravity.START or Gravity.CENTER_VERTICAL;count.contentDescription=countLabel
        }
        ui.rosterBreakdown?.let{breakdown->
            val counts=ArrayList<String>()
            for(i in CharactersUi.TEAMS.indices){val n=model.count(CharactersUi.TEAMS[i]);if(i<4||n>0)counts.add(CharactersUi.TEAM_LABELS[i]+" "+n)}
            breakdown.text=counts.joinToString(" · ");breakdown.visibility=if(selected.isEmpty())View.GONE else View.VISIBLE
        }
        if(selected.isEmpty()){
            val empty=text("No characters selected",14,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER;setPadding(dp(8),dp(16),dp(8),dp(16))}
            add(container,empty,-2,4)
        }else{
            val reorder=ReorderLayout(a,1,54,true){ids->
                for(i in ids.indices){val from=model.selected().indexOf(ids[i]);if(from>=0&&from!=i)model.move(from,i)}
                updateActions()
            }
            for(id in selected){
                val role=ui.byId[id]?:continue
                val tile=row().apply{setPadding(dp(6),0,dp(3),0);background=a.bg(MainActivity.SURFACE,MainActivity.LINE,10f)}
                val art=ui.art(37);ui.bindArt(art,role,37)
                tile.addView(art,LinearLayout.LayoutParams(dp(37),dp(37)))
                val name=ui.line(role.name,13,ui.roleColor(role),true).apply{TravellerInk.name(this,role,role.name)}
                tile.addView(name,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=dp(7)})
                name.gravity=Gravity.CENTER_VERTICAL;name.setOnClickListener{ui.detailRole(role)}
                val remove=ui.icon("circle-minus","Remove "+role.name){model.remove(id);a.haptic();refreshRoster()}
                remove.background=ColorDrawable(Color.TRANSPARENT)
                tile.addView(remove,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(3)})
                val grip=ui.icon("grip","Drag to reorder "+role.name){}
                grip.background=ColorDrawable(Color.TRANSPARENT)
                tile.addView(grip,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(4)})
                tile.contentDescription=role.name+", "+CharactersUi.teamLabel(role.team)
                reorder.addTile(id,tile,grip,true)
            }
            add(container,reorder,-2,0)
        }
        updateActions();ui.creatorScroll?.let{scroll->scroll.post{scroll.scrollTo(0,y)}}
    }
    fun updateActions(){
        val ready=model.canExport()
        for(v in arrayOf(ui.previewButton,ui.saveButton,ui.exportButton))v?.let{it.isEnabled=ready;it.alpha=if(ready)1f else .48f}
        ui.warningButton?.let{warning->
            val warnings=model.warnings();warning.visibility=if(warnings.isEmpty()||model.selected().isEmpty())View.GONE else View.VISIBLE
            warning.text="${warnings.size} "+if(warnings.size==1)"warning" else "warnings";IconGlyph.apply(warning,"triangle-alert",MainActivity.GOLD,18,true)
        }
    }
    fun pickCharacters(){a.openBottom("Add characters",680){l->ui.Catalog(l,ui.state.picker,true,Runnable(::refreshRoster))}}
    fun showWarnings(){
        a.openBottom("Script warnings",460){l->
            val sc=PanelScrollbars.create(a);val list=column();sc.addView(list);l.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
            val warnings=ui.surface(10).apply{setPadding(dp(10),dp(4),dp(10),dp(4))}
            for((i,warning) in model.warnings().withIndex()){
                if(i>0)ui.separate(warnings,0)
                val line=row().apply{gravity=Gravity.TOP;setPadding(0,dp(9),0,dp(9))}
                val hint=ui.art(21);hint.setImageDrawable(IconGlyph.drawable(a,"triangle-alert",MainActivity.GOLD,18));hint.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                line.addView(hint,LinearLayout.LayoutParams(dp(23),dp(23)))
                val copy=text(warning,13,MainActivity.TEXT,false)
                line.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(8)});add(warnings,line,-2,0)
            }
            add(list,warnings,-2,4);add(l,action("Done","check",true,Runnable{a.dismissUserSheet()}),touch(),6)
        }
    }
    fun preview(){
        if(!model.canExport())return
        try{val result=model.script();val item=ScriptTools.localItem(data,result);ScriptTools.detail(a,data,item,result,"",a::useCatalogueScript,a::savePublicScript,::updateActions,null)}
        catch(_:Exception){a.toast("Couldn't preview the script")}
    }
    fun save(){
        if(!model.canExport())return
        try{a.toast(if(model.save())"Saved to script library" else "Already saved");a.haptic()}catch(_:Exception){a.toast("Couldn't save the script")}
    }
    fun export(){
        if(!model.canExport())return
        a.openBottom("Export script",550){l->
            val options=PdfExportOptions(data);add(l,options.content(a),-2,4)
            lateinit var pdf:TextView
            pdf=action("Export PDF","file-text",true,Runnable{
                val chosen=options.selection();pdf.isEnabled=false;pdf.alpha=.55f
                model.sharePdf(a,chosen.theme,chosen.style,chosen.print()).whenComplete{_,error->a.runOnUiThread{
                    pdf.isEnabled=true;pdf.alpha=1f;if(error!=null)a.toast("Couldn't export PDF")
                }}
            })
            val pdfRow=row()
            weight(pdfRow,action("Preview PDF","eye",false,Runnable{try{ScriptTools.openPdfPreview(a,data,model.script(),options.selection())}catch(_:Exception){a.toast("Couldn't preview PDF")}}),touch(),6)
            weight(pdfRow,pdf,touch(),6);add(l,pdfRow,-2,8)
            ui.separate(l,8)
            val json=row()
            weight(json,action("Copy JSON","copy",false,Runnable{try{model.copyJson(a)}catch(_:Exception){a.toast("Couldn't copy JSON")}}),touch(),6)
            weight(json,action("Export JSON","file-up",false,Runnable{try{model.shareJson(a)}catch(_:Exception){a.toast("Couldn't export JSON")}}),touch(),6)
            add(l,json,-2,6)
        }
    }
}
