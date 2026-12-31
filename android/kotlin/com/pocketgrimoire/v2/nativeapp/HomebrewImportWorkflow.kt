package com.pocketgrimoire.v2.nativeapp

import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.util.concurrent.CompletableFuture
import java.util.function.BiConsumer
import java.util.function.Consumer

/** Public role import and detail actions. No implicit save: live directory
 * data becomes durable only through the explicit import/selection callbacks. */
internal class HomebrewImportWorkflow(private val ui:CharactersUi){
    private val a=ui.a
    private val data=ui.data
    private val homebrew=ui.homebrew
    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun row()=ui.row()
    private fun column()=ui.column()
    private fun text(s:String,size:Int,color:Int,bold:Boolean)=ui.text(s,size.toFloat(),color,bold)
    private fun action(s:String,glyph:String?,primary:Boolean,run:Runnable)=ui.action(s,glyph,primary,run)
    private fun add(parent:LinearLayout,child:View,height:Int,gap:Int)=ui.add(parent,child,height,gap)
    private fun weight(parent:LinearLayout,child:View,height:Int,gap:Int)=ui.weight(parent,child,height,gap)
    fun summary(result:HomebrewCatalog.ImportResult):String{
        val lines=ArrayList<String>()
        lines.add("${result.imported().size} imported · ${result.duplicates().size} already saved"+if(result.conflicts().isEmpty())"" else " · ${result.conflicts().size} conflicts")
        if(result.errors().isNotEmpty())lines.add("${result.errors().size} definitions could not be imported")
        if(result.conflicts().isNotEmpty())lines.add("Conflicting IDs were left unchanged.")
        return lines.joinToString("\n")
    }
    fun showFeatured(changed:Runnable){
        a.openBottom("Community favourites",590){l->
            val scroll=PanelScrollbars.create(a);val content=column();scroll.addView(content);l.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            add(content,text("Homebrew Wiki’s December 2026 activity report. Popularity does not guarantee balance or compatibility.",12,MainActivity.MUTED,false),-2,0)
            add(content,action("View popularity source","external-link",false,Runnable{a.openSite(CharactersUi.FEATURE_SOURCE)}),touch(),6)
            val status=text("",12,MainActivity.MUTED,false);val imports=ArrayList<TextView>()
            fun busy(on:Boolean){for(button in imports){button.isEnabled=!on;button.alpha=if(on).5f else 1f}}
            val fetchAll=Runnable{
                busy(true);status.text="Importing five public character exports…"
                var work:CompletableFuture<ArrayList<String>> = CompletableFuture.completedFuture(ArrayList())
                for(feature in CharactersUi.FEATURES)if(feature[4]=="import"){
                    work=work.thenCompose{lines->homebrew.fetchCharacter(feature[3]).thenCompose(homebrew::withArt).handle{result,error->
                        val outcome=when{error!=null||result==null->"Unavailable / unsupported";result.imported().isNotEmpty()->"Imported";result.duplicates().isNotEmpty()->"Already saved";else->"Conflict"}
                        lines.add(feature[0]+": "+outcome);lines
                    }}
                }
                work.whenComplete{lines,error->a.runOnUiThread{
                    if(!content.isAttachedToWindow)return@runOnUiThread
                    busy(false);status.text=if(error!=null)"Some public exports could not be imported." else lines.joinToString("\n")
                    changed.run();a.refitActiveSheet(content)
                }}
            }
            val allButton=action("Import featured five","file-down",true,fetchAll);imports.add(allButton);add(content,allButton,touch(),8);add(content,status,-2,5)
            for(feature in CharactersUi.FEATURES){
                val card=column().apply{background=a.bg(MainActivity.SURFACE,MainActivity.LINE,12f);setPadding(dp(9),dp(8),dp(9),dp(8))}
                val heading=row();heading.addView(text(feature[0],16,MainActivity.TEXT,true),LinearLayout.LayoutParams(0,-2,1f))
                val link=ui.icon("external-link","View "+feature[0]+" on Homebrew Wiki"){a.openSite(feature[3])}
                heading.addView(link,LinearLayout.LayoutParams(touch(),touch()));add(card,heading,-2,0)
                add(card,text("By "+feature[1]+" · "+feature[2],12,MainActivity.MUTED,false),-2,0)
                if(feature[4]!="import")add(card,text("Very large jinx list: online reference only.",11,MainActivity.MUTED,false),-2,3)
                else{
                    val button=action("Import "+feature[0],"file-down",false,Runnable{
                        busy(true);status.text="Importing "+feature[0]+"…"
                        homebrew.fetchCharacter(feature[3]).thenCompose(homebrew::withArt).whenComplete{result,error->a.runOnUiThread{
                            if(!content.isAttachedToWindow)return@runOnUiThread
                            busy(false);status.text=if(error==null&&result!=null)feature[0]+": "+summary(result) else "Could not import "+feature[0]+". Public export unavailable or incompatible."
                            if(error==null&&result!=null&&result.imported().isNotEmpty())changed.run()
                        }}
                    })
                    imports.add(button);add(card,button,touch(),5)
                }
                add(content,card,-2,8)
            }
            add(l,action("Done","check",true,Runnable{a.dismissUserSheet()}),touch(),6)
        }
    }
    fun showImport(changed:Runnable){
        a.openBottom("Import roles",620){l->
            val page=column();val sc=PanelScrollbars.create(a);sc.isFillViewport=false;sc.addView(page);l.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
            add(page,text("Import a selected character, collection or script export. Homebrew remains unofficial.",13,MainActivity.MUTED,false),-2,0)
            if(data.homebrewDiscovery){
                add(page,action("Browse Homebrew Wiki","external-link",false,Runnable{a.openSite(HomebrewCatalog.WIKI+"all-characters")}),touch(),6)
                add(page,action("Community favourites","material:favorite",true,Runnable{showFeatured(changed)}),touch(),6)
            }
            add(page,ui.section("Public Wiki export link","external-link"),-2,9)
            val link=ui.field("Character, collection or script URL",""){}
            link.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI;link.filters=arrayOf(InputFilter.LengthFilter(1024))
            link.contentDescription="Homebrew Wiki character URL";add(page,link,touch(),4)
            val status=Array(2){text("",13,MainActivity.MUTED,false).apply{visibility=View.GONE}}
            val buttons=arrayOfNulls<TextView>(2)
            fun restoreButtons(){buttons.forEach{it?.let{button->button.isEnabled=true;button.alpha=1f}}}
            fun completed(index:Int,result:HomebrewCatalog.ImportResult?,error:Throwable?){
                a.runOnUiThread{
                    if(!page.isAttachedToWindow)return@runOnUiThread
                    restoreButtons();val line=status[index];line.visibility=View.VISIBLE
                    if(error!=null||result==null)line.text=if(index==0)"Could not import. Check the public character, collection or script link and try again." else "Could not import. Check the character JSON and try again."
                    else{
                        line.text=summary(result)
                        if(result.imported().isNotEmpty()){changed.run();a.toast("${result.imported().size} homebrew character(s) imported")}
                    }
                    a.refitActiveSheet(page)
                    line.post{if(line.isAttachedToWindow&&(line.top<sc.scrollY||line.bottom>sc.scrollY+sc.height))sc.smoothScrollTo(0,maxOf(0,line.bottom-sc.height+dp(8)))}
                }
            }
            fun busy(index:Int){
                ui.hideKeyboard(page)
                buttons.forEach{it?.let{button->button.isEnabled=false;button.alpha=.55f}}
                status[index].visibility=View.VISIBLE;status[index].text="Importing…";a.refitActiveSheet(page)
            }
            val previewButton=action("Preview & select","list",true,Runnable{
                val raw=link.text.toString().trim{it<=' '}
                if(raw.isEmpty()){a.toast("Enter a public Homebrew Wiki export URL");return@Runnable}
                busy(0);status[0].text="Loading public export…"
                homebrew.previewPublicExport(raw).whenComplete{result,error->a.runOnUiThread{
                    if(!page.isAttachedToWindow)return@runOnUiThread
                    restoreButtons()
                    if(error!=null||result==null){status[0].text="Public export unavailable or incompatible. Check the link.";return@runOnUiThread}
                    status[0].visibility=View.GONE;ui.showExportPreview(result,changed)
                }}
            })
            buttons[0]=previewButton;add(page,previewButton,touch(),5);add(page,status[0],-2,5)
            add(page,ui.section("Character JSON","file-text"),-2,15)
            val json=ui.field("Paste character JSON",""){}
            json.setSingleLine(false);json.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            json.gravity=Gravity.TOP or Gravity.START;json.setPadding(dp(10),dp(8),dp(10),dp(8))
            json.filters=arrayOf(InputFilter.LengthFilter(1000000));json.contentDescription="Paste homebrew character JSON";add(page,json,dp(116),4)
            val credit=ui.field("Creator (optional)",""){};credit.filters=arrayOf(InputFilter.LengthFilter(160));add(page,credit,touch(),6)
            val importButton=action("Import JSON","file-up",false,Runnable{
                val raw=json.text.toString()
                if(raw.trim{it<=' '}.isEmpty()){a.toast("Paste character JSON first");return@Runnable}
                val author=credit.text.toString().trim{it<=' '};busy(1)
                CompletableFuture.supplyAsync{homebrew.importJson(raw,author,"")}.thenCompose(homebrew::withArt).whenComplete{result,error->completed(1,result,error)}
            })
            buttons[1]=importButton;add(page,importButton,touch(),5);add(page,status[1],-2,5)
            add(l,action("Done","check",true,Runnable{a.dismissUserSheet()}),touch(),6)
            page.isFocusableInTouchMode=true;page.requestFocus()
        }
    }

    /** Bounded public export roster; no role becomes locally retained until
     * the player explicitly confirms their selected import list. */
    fun preview(preview:HomebrewCatalog.Preview,changed:Runnable,target:AdaptiveCataloguePane?,key:String,caption:String){
        val builder=Consumer<LinearLayout>{l->
            val compactTicket=AdaptiveCataloguePane.compactTicket(a,"glossary:collections",key)
            if(target==null&&compactTicket>0)l.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){}
                override fun onViewDetachedFromWindow(v:View){AdaptiveCataloguePane.closeCompact(a,"glossary:collections",key,compactTicket)}
            })
            val visible=ArrayList(preview.entries());val selected=LinkedHashSet<String>()
            val summary=text("${preview.entries().size} homebrew characters"+if(preview.omitted()>0)" · ${preview.omitted()} official or incompatible omitted" else "",12,MainActivity.MUTED,false)
            if(target!=null){
                val sourceRow=row();sourceRow.addView(summary,LinearLayout.LayoutParams(0,-2,1f))
                val sourceLink=ui.icon("external-link","Open collection on botchomebrew.wiki"){a.openSite(preview.source())}
                sourceRow.addView(sourceLink,LinearLayout.LayoutParams(touch(),touch()));add(l,sourceRow,-2,2)
            }else add(l,summary,-2,2)
            val list=ListView(a).apply{divider=null;dividerHeight=dp(4);isVerticalScrollBarEnabled=false}
            l.addView(list,LinearLayout.LayoutParams(-1,0,1f))
            val footer=row()
            val allButton=action("Select visible","check",false,Runnable{})
            val save=action("Save selected (0)","bookmark",true,Runnable{})
            weight(footer,allButton,touch(),5);weight(footer,save,touch(),5)
            val paint=Runnable{
                save.text="Save selected (${selected.size})";save.contentDescription="Save ${selected.size} selected homebrew characters"
                save.isEnabled=selected.isNotEmpty();save.alpha=if(selected.isEmpty()).6f else 1f
            }
            val adapter=object:BaseAdapter(){
                override fun getCount()=visible.size
                override fun getItem(i:Int):Any=visible[i]
                override fun getItemId(i:Int)=i.toLong()
                override fun getView(index:Int,convert:View?,parent:ViewGroup):View{
                    val entry=visible[index];val on=entry.id() in selected
                    val card=row().apply{
                        setPadding(dp(8),dp(7),dp(8),dp(7));gravity=Gravity.CENTER_VERTICAL
                        background=a.bg(if(on)MainActivity.RAISED else MainActivity.SURFACE,if(on)MainActivity.GOLD else MainActivity.LINE,12f)
                    }
                    val copy=column();val role=entry.role()
                    add(copy,text(entry.name(),14,ui.roleColor(role),true),-2,0)
                    add(copy,text(CharactersUi.teamLabel(entry.team())+if(entry.creator().isEmpty())"" else " · "+entry.creator(),11,MainActivity.MUTED,false),-2,3)
                    add(copy,text(entry.ability(),12,MainActivity.TEXT,false),-2,3);card.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
                    val check=ui.icon(if(on)"check" else "plus",if(on)"Remove "+entry.name() else "Select "+entry.name()){}
                    check.background=a.bg(if(on)MainActivity.GOLD else MainActivity.PANEL,if(on)0 else MainActivity.LINE,10f)
                    IconGlyph.apply(check,if(on)"check" else "plus",if(on)MainActivity.ON_ACCENT else MainActivity.TEXT,20,false)
                    card.addView(check,LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(5)})
                    val toggle=Runnable{if(!selected.remove(entry.id()))selected.add(entry.id());paint.run();notifyDataSetChanged()}
                    check.setOnClickListener{toggle.run()};card.contentDescription=entry.name()+", "+CharactersUi.teamLabel(entry.team())+if(on)", selected" else ""
                    card.setOnClickListener{toggle.run()};card.isFocusable=true;card.layoutParams=AbsListView.LayoutParams(-1,-2);return card
                }
            }
            list.adapter=adapter
            val search=ui.field("Find character",""){q->
                visible.clear();val match=CharactersUi.fold(q)
                visible.addAll(preview.entries().filter{e->match in CharactersUi.fold(e.name()+" "+e.creator()+" "+e.team()+" "+e.ability())});adapter.notifyDataSetChanged()
            }
            add(l,ScriptTools.clearableField(a,search),touch(),4);add(l,footer,touch(),5)
            allButton.setOnClickListener{
                val all=visible.all{it.id() in selected}
                for(e in visible){if(all)selected.remove(e.id()) else selected.add(e.id())}
                paint.run();adapter.notifyDataSetChanged()
            }
            save.setOnClickListener{
                if(selected.isEmpty())return@setOnClickListener
                ui.hideKeyboard(search);save.isEnabled=false;allButton.isEnabled=false;save.text="Saving…"
                homebrew.savePreview(preview,selected).whenComplete{result,error->a.runOnUiThread{
                    if(!l.isAttachedToWindow)return@runOnUiThread
                    if(error==null&&result!=null){
                        a.toast(summary(result));if(result.imported().isNotEmpty())changed.run()
                        if(target==null)a.dismissUserSheet()else{selected.clear();allButton.isEnabled=true;paint.run();adapter.notifyDataSetChanged()}
                    }else{a.toast("Could not save selected characters");allButton.isEnabled=true;paint.run()}
                }}
            }
            paint.run()
        }
        if(target!=null)target.page(key,caption,builder)else a.openBottom("Select roles",minOf(710,maxOf(340,205+preview.entries().size*86)),builder)
    }
    fun detailRole(r:GrimoireData.Role,changed:Runnable?){
        val playable=r.id in ui.playableIds
        val label=if(playable){if(ui.model.contains(r.id))"Remove from draft" else "Add to draft"}else null
        val modify=if(playable)Runnable{
            if(ui.model.contains(r.id))ui.model.remove(r.id)else ui.model.add(r.id)
            a.haptic();a.toast("Draft updated");if(ui.state.mode==1)ui.refreshCreatorRoster();changed?.run()
        }else null
        val extras=BiConsumer<LinearLayout,ImageView>{page,icon->
            val entry=ui.importedById[r.id]
            if(entry!=null){
                if((data.homebrewDiscovery||homebrew.hasSavedArticle(entry))&&entry.verifiedWiki()&&entry.sourceUrl().contains("/c/")){
                    add(page,action("Read full character","book-open",false,Runnable{HomebrewArticleUi(ui).openImported(entry,changed)}),touch(),6)
                }
                if(entry.hasIcon()){
                    lateinit var load:TextView
                    load=action("Load icon","image",false,Runnable{
                        load.isEnabled=false
                        val done=BiConsumer<Boolean?,Throwable?>{ok,error->a.runOnUiThread{
                            if(!load.isAttachedToWindow)return@runOnUiThread
                            load.isEnabled=true
                            if(error==null&&ok==true){CharacterPanel.bindArt(a,r,icon,maxOf(1,icon.width));changed?.run();a.toast("Icon loaded")}
                            else a.toast("No permitted icon available")
                        }}
                        try{homebrew.fetchArt(entry.id()).whenComplete(done)}catch(error:RuntimeException){done.accept(false,error)}
                    })
                    add(page,load,touch(),6)
                }
                add(page,action("Remove from glossary","trash-2",false,Runnable{
                    a.confirm("Remove this imported character from the glossary? Saved scripts, current draft, and live game remain unchanged."){
                        try{if(homebrew.remove(entry.id())){ui.reloadCatalogue();a.closeSheet();ui.renderMode();a.toast("Homebrew character removed")}}
                        catch(_:RuntimeException){a.toast("Could not remove imported character")}
                    }
                }),touch(),6)
            }else if(ui.isHomebrew(r))add(page,text("Homebrew · retained draft definition",13,MainActivity.GOLD,true),-2,6)
            if(!playable){val reference=text("Reference only · this definition is not playable in the script builder.",13,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER};add(page,reference,-2,8)}
        }
        val pane=ui.pane
        if(pane!=null&&ui.state.mode==0&&pane.root.isAttachedToWindow){
            pane.page("role:"+r.id,"Character reference"){l->
                CharacterPanel.renderInline(a,r,l,label,modify?.let{action->Runnable{action.run();detailRole(r,changed)}},changed,extras)
            }
        }else{
            val channel=if(ui.state.tab==1)"glossary:saved" else "glossary:official";val key="role:"+r.id
            val ticket=AdaptiveCataloguePane.compactTicket(a,channel,key)
            CharacterPanel.show(a,r,label,modify,changed,extras,if(ticket>0)Runnable{AdaptiveCataloguePane.closeCompact(a,channel,key,ticket)}else null)
        }
    }
}
