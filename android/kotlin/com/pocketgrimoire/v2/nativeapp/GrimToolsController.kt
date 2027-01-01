package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BLUE

/** Storyteller's playable reference and game controls, without opening secondary sheets. */
internal class GrimToolsController(private val h:MainActivity){
    fun open()=with(h){
        openBottom("Grimoire tools",740,Consumer{outer->
            val body=vertical().apply{tag="grim-more-body"};val sections=LinkedHashMap<String,LinearLayout>()
            fun section(id:String):LinearLayout=vertical().also{it.tag="grim-more-section-$id";sections[id]=it}
            val history=section("history")
            val actions=row()
            val undo=playerAction("undo-2","Undo",false,Runnable{if(data.undoBoard()){closeSheet();showBoard()}else toast("Nothing to undo")})
            val redo=playerAction("redo-2","Redo",false,Runnable{if(data.redoBoard()){closeSheet();showBoard()}else toast("Nothing to redo")})
            undo.isEnabled=data.canUndoBoard();undo.alpha=if(undo.isEnabled)1f else .45f
            redo.isEnabled=data.canRedoBoard();redo.alpha=if(redo.isEnabled)1f else .45f
            weighted(actions,undo,2);weighted(actions,redo,2);add(history,actions,-1,48,8)
            val arrangementSection=section("arrangement")
            val controls=arrangementCard()
            val expanded=controls.findViewWithTag<android.view.View>("grim-more-arrangement-content")
            val disclosure=pill("Arrange & display",false,Runnable{});disclosure.tag="grim-more-arrangement-disclosure"
            var arrangementExpanded=InteractionPreferences.arrangeExpanded(h)
            fun refreshArrangement(){
                expanded.visibility=if(arrangementExpanded)android.view.View.VISIBLE else android.view.View.GONE
                disclosure.isSelected=arrangementExpanded
                disclosure.contentDescription=if(arrangementExpanded)"Collapse Arrange & display" else "Expand Arrange & display"
                IconGlyph.apply(disclosure,if(arrangementExpanded)"chevron-up" else "chevron-down",MainActivity.TEXT,18,true)
            }
            disclosure.setOnClickListener{
                arrangementExpanded=!arrangementExpanded
                if(!data.reduceMotion){
                    // Animate bounds across the entire scroll content. Capturing
                    // just arrangementSection leaves every section below it jumping.
                    val easing=android.view.animation.DecelerateInterpolator()
                    val transition=android.transition.TransitionSet()
                        .setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER)
                        .addTransition(android.transition.ChangeBounds().setDuration(220).setInterpolator(easing))
                        .addTransition(android.transition.Fade().addTarget(expanded).setDuration(150).setInterpolator(easing))
                    android.transition.TransitionManager.beginDelayedTransition(body,transition)
                }
                refreshArrangement()
            }
            // The size slider and arrangement disclosure live in one card.
            // Insert the disclosure after the persistent scale group, before
            // the expandable placement/display controls.
            controls.addView(disclosure,controls.indexOfChild(expanded),LinearLayout.LayoutParams(-1,dp(48f)).apply{bottomMargin=dp(4f)})
            add(arrangementSection,controls,-1,-2,4)
            refreshArrangement()
            add(section("reference"),referenceCard(),-1,-2,8)
            val gameSection=section("game")
            sectionLine(gameSection,"Game","file-text",6)
            val game=row()
            val export=playerManagerAction("share-2","Export game","Export game (The Grim)",Runnable{exportCurrentGrim()})
            val archive=playerManagerAction("plus","Start New","Start New",Runnable{startSetup()})
            val caution=archiveWarningColor(data.theme == "light")
            archive.background=bg(SURFACE,caution,9f);IconGlyph.apply(archive.getChildAt(0) as TextView,"plus",caution,19,false)
            (archive.getChildAt(1) as TextView).setTextColor(caution)
            val end=playerManagerAction("x","End game","End game",Runnable{endGameMenu()})
            end.background=bg(SURFACE,RED,9f);IconGlyph.apply(end.getChildAt(0) as TextView,"x",RED,19,false)
            (end.getChildAt(1) as TextView).setTextColor(RED)
            playerManagerWeight(game,export);playerManagerWeight(game,archive);playerManagerWeight(game,end);add(gameSection,game,-1,60,6)
            val script=row();playerManagerWeight(script,playerManagerAction("file-text","Script","Script reference",Runnable{reference()}))
            if(officialWiki())playerManagerWeight(script,playerManagerAction("book-open-text","Open Wiki","Open Wiki",Runnable{openCurrentWiki()}))
            add(section("script"),script,-1,60,12)
            val layout=section("layout")
            sectionLine(layout,"Navigation","layout-grid",5)
            val tabs=pill("Customize grimoire tabs",false,Runnable{quickViews()})
            tabs.setSingleLine(true);tabs.setPadding(dp(3f),0,dp(3f),0);fitLine(tabs,10f,13f)
            IconGlyph.apply(tabs,"layout-grid",MainActivity.TEXT,16,true)
            tabs.contentDescription="Customize grimoire tabs"
            val tabsBar=row();tabsBar.gravity=Gravity.CENTER;tabs.maxWidth=dp(210f);tabsBar.addView(tabs,LinearLayout.LayoutParams(-2,dp(48f)));add(layout,tabsBar,-1,60,0)
            // The editor is an out-of-band affordance, not another reorderable tool.
            // Match the smaller centered Edit panel control in the player and info panels.
            val customize=pill("Edit panel",false,Runnable{})
            customize.setSingleLine(true);customize.setPadding(dp(3f),0,dp(3f),0);fitLine(customize,10f,13f)
            IconGlyph.apply(customize,"sliders-horizontal",MainActivity.TEXT,16,true)
            customize.contentDescription="Edit More panel"
            val editBar=row();editBar.gravity=Gravity.CENTER;editBar.addView(customize,lp(132,48))
            fun redraw(){
                body.removeAllViews()
                uiPersonalization.moreOrder().forEach{id->sections[id]?.let{section->
                    // A retained parent may be reattached by navigation while its editor closes.
                    (section.parent as? android.view.ViewGroup)?.removeView(section)
                    add(body,section,-1,-2,6)
                }}
                add(body,editBar,-1,60,0)
            }
            customize.setOnClickListener{editMore(Runnable{redraw()})}
            redraw()
            outer.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f))
        })
    }
    private fun editMore(onDone:Runnable)=with(h){
        openBottom("Edit More panel",540,Consumer{outer->
            var draft=ArrayList(uiPersonalization.moreOrder().filter { it in UiPersonalization.defaultMoreOrder() })
            val names=mapOf("history" to "Undo and redo","arrangement" to "Arrange and display","reference" to "Table reference","game" to "Game actions","script" to "Script","layout" to "Navigation tabs")
            val glyphs=mapOf("history" to "undo-2","arrangement" to "layout-grid","reference" to "users","game" to "file-text","script" to "book-open-text","layout" to "sliders-horizontal")
            add(outer,text("Hold and drag the sections to put your most-used tools first.",13f,MUTED,false),-1,-2,6)
            val holder=vertical()
            fun draw(){
                holder.removeAllViews()
                val reorder=ReorderLayout(h,1,52,true,Consumer{ids->draft=ArrayList(ids)})
                draft.forEach{id->
                    val tile=playerAction(glyphs.getValue(id),UiLabels.titleCase(names.getValue(id)),false,Runnable{})
                    tile.contentDescription="Reorder "+names.getValue(id)
                    reorder.addTile(id,tile,tile,true)
                }
                reorder.contentDescription="Reorder More panel sections"
                add(holder,reorder,-1,-2,0)
            }
            draw();outer.addView(scroll(holder),LinearLayout.LayoutParams(-1,0,1f))
            val footer=row()
            weighted(footer,vectorButton("rotate-cw","Reset order",Runnable{draft=ArrayList(UiPersonalization.defaultMoreOrder());draw()}),2)
            weighted(footer,pill("Discard",false,Runnable{dismissUserSheet()}),2)
            weighted(footer,pill("Done",true,Runnable{
                try { uiPersonalization.applyMoreOrder(draft) } catch (_:IllegalArgumentException) { toast("Cannot save this layout");return@Runnable } catch (_:IllegalStateException) { toast("Could not save layout");return@Runnable }
                dismissUserSheet();onDone.run();toast("More layout saved")
            }),2)
            add(outer,footer,-1,48,4)
        })
    }
    private fun referenceCard():LinearLayout=with(h){
        val host=card();host.setPadding(dp(10f),dp(10f),dp(10f),dp(10f));host.background=bg(SURFACE,LINE,16f)
        sectionLine(host,"Table reference","users",5)
        val alive=data.players.count{!it.dead};val threshold=voteThreshold(alive);val row=row()
        fun metric(label:String,n:Int,weight:Float){
            val cell=vertical();cell.gravity=Gravity.CENTER;cell.background=bg(PANEL,LINE,10f);cell.setPadding(dp(4f),dp(6f),dp(4f),dp(6f))
            val value=title(n.toString(),20f);value.gravity=Gravity.CENTER;add(cell,value,-1,-2,2)
            val caption=text(label,12f,MUTED,false);caption.gravity=Gravity.CENTER;add(cell,caption,-1,-2,0)
            val p=LinearLayout.LayoutParams(0,-2,weight);if(row.childCount>0)p.leftMargin=dp(6f);row.addView(cell,p)
        }
        metric("Alive",alive,1f);metric("Vote threshold",threshold,1.5f);add(host,row,-1,-2,8)
        val regular=data.regularPlayers()
        if(regular in 5..20){
            val split=GrimoireData.split(regular)
            val title=text("Base role split · $regular players",12f,MUTED,false);add(host,title,-1,-2,4)
            val roster=row()
            val labels=arrayOf("Townsfolk","Outsiders","Minions","Demons")
            val colors=intArrayOf(BLUE,0xff82b0cb.toInt(),RED,0xffda8365.toInt())
            for(i in labels.indices){
                val cell=vertical();cell.gravity=Gravity.CENTER;cell.setPadding(dp(2f),dp(4f),dp(2f),dp(4f))
                val amount=text(split[i].toString(),18f,colors[i],true);amount.gravity=Gravity.CENTER;add(cell,amount,-1,-2,0)
                val small=text(labels[i],10f,MUTED,false);small.gravity=Gravity.CENTER;fitLine(small,8f,10f);add(cell,small,-1,-2,0)
                val p=LinearLayout.LayoutParams(0,-2,1f);if(i>0)p.leftMargin=dp(3f);roster.addView(cell,p)
            }
            add(host,roster,-1,-2,0)
            if(regular>15){val extra=text("Seats above 15 use the 15-player base split.",10f,MUTED,false);add(host,extra,-1,-2,0)}
        }else add(host,text("Base role split is available from five players.",11f,MUTED,false),-1,-2,0)
        host
    }
    companion object{
        @JvmStatic fun archiveWarningColor(light:Boolean)=if(light)0xff8a5a08.toInt() else 0xffefc66f.toInt()
        @JvmStatic fun voteThreshold(alive:Int)=((alive.coerceAtLeast(0))+1)/2
    }
}
