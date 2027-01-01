package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** One native reminder tray with current-game groups, recents, search and custom entry. */
internal class ReminderTrayController(private val h:MainActivity) {
    fun tile(preview:GrimoireData.Reminder,index:Int,size:Int,choose:Consumer<GrimoireData.Reminder>):LinearLayout=with(h){
        val role=data.role(preview.roleId)
        val tile=vertical().apply{
            gravity=Gravity.CENTER;setPadding(dp(2f),dp(3f),dp(2f),dp(3f));minimumHeight=touchSize();background=bg(SURFACE,0,7f)
        }
        tile.addView(GrimoireBoard.Chip(h,data,preview,index,-1),LinearLayout.LayoutParams(size,size))
        val general=ReminderCatalog.generalKind(preview)!=null
        val sourceName=text(role?.name?:if(general)"General" else "Custom",10f,MUTED,false).apply{gravity=Gravity.CENTER;maxLines=2}
        if(role!=null&&!role.name.contains(" ")){sourceName.isSingleLine=true;fitLine(sourceName,8f,10f)}
        sourceName.includeFontPadding=false;add(tile,sourceName,-1,-2,0)
        tile.contentDescription="Add "+(role?.name?:if(general)"general" else "custom")+" "+preview.text
        tile.setOnClickListener{v->choose.accept(preview);v.background=bg(RAISED,GOLD,7f)
            v.postDelayed({if(v.isAttachedToWindow)v.background=bg(SURFACE,0,7f)},if(data.reduceMotion)0L else 180L)}
        pressFeedback(tile);tile
    }

    fun open(index:Int,changed:Runnable?)=with(h){
        val target=reminderList(index)
        openBottom("Reminder tray",740){l->
            val bar=row().apply{tag="reminder-tray-header"}
            val search=edit("Find reminder","").apply{tag="reminder-search-field";visibility=View.GONE}
            val list=vertical().apply{tag="reminder-tile-grid"}
            var allRoles=false;var searchOpen=false
            val gridLabels=arrayOf("Small grid","Medium grid","Large grid")
            val placed=text("",13f,GOLD,false).apply{tag="reminder-count"}
            val updateCount=Runnable{
                placed.text=(if(index>=0&&index<data.players.size)"Player reminders" else "Loose reminders")+" · "+target.size
            }
            updateCount.run()
            val grid=vectorButton("layout-grid",gridLabels[data.reminderGridSize]+", tap to cycle size"){}.apply{tag="reminder-view"}
            val searchButton=vectorButton("search","Search reminders"){}.apply{tag="reminder-search-toggle"}
            val recentRow=row().apply{tag="reminder-recents";gravity=Gravity.CENTER_VERTICAL}
            val recentTiles=row()
            val recentName=text("Recent",12f,MUTED,false).apply{setPadding(0,0,dp(6f),0)}
            recentRow.addView(recentName,lp(-2,-2))
            val recentScroll=HorizontalScrollView(h).apply{tag="reminder-recents-scroll"}
            ReminderTrayStyle.apply(h,recentScroll)
            recentTiles.setPadding(dp(2f),0,dp(4f),0);recentTiles.gravity=Gravity.CENTER_VERTICAL
            recentScroll.addView(recentTiles,FrameLayout.LayoutParams(-2,-1))
            recentRow.addView(recentScroll,LinearLayout.LayoutParams(0,maxOf(dp(62f),touchSize()+dp(10f)),1f))
            recentRow.visibility=View.GONE

            val availableTokens=ArrayList<GrimoireData.Reminder>()
            lateinit var renderRecent:Runnable
            val place=Consumer<GrimoireData.Reminder>{preview->
                data.checkpoint()
                val actual=GrimoireData.Reminder(preview.text,preview.roleId,preview.color)
                actual.inGutter=index<0&&uiPersonalization.reminderGutterMode()!="off"&&uiPersonalization.reminderGutterOpen()
                target.add(actual);ReminderCatalog.remember(data,preview);data.save()
                board?.let{it.reload();if(actual.inGutter)it.goToLatestGutterPage();if(index>=0)it.burstForPlayer(index)}
                updateCount.run();changed?.run();renderRecent.run()
                toast("Reminder added · "+preview.text);haptic()
            }
            fun query()=if(searchOpen)search.text.toString()else ""
            renderRecent=Runnable{
                recentTiles.removeAllViews()
                val recent=ReminderCatalog.recents(data,availableTokens,query())
                recentRow.visibility=if(recent.isEmpty()||bar.visibility==View.GONE)View.GONE else View.VISIBLE
                for(preview in recent){
                    val role=data.role(preview.roleId)
                    val chip=GrimoireBoard.Chip(h,data,preview,index,-1)
                    chip.contentDescription="Add "+(role?.name?:if(ReminderCatalog.generalKind(preview)!=null)"general" else "custom")+" "+preview.text
                    chip.setOnClickListener{place.accept(preview)};pressFeedback(chip)
                    val side=maxOf(dp(54f),touchSize())
                    recentTiles.addView(chip,LinearLayout.LayoutParams(side,side).apply{rightMargin=dp(5f)})
                }
                recentScroll.scrollTo(0,0)
            }
            var lastGridWidth=0
            val render=Runnable{
                list.removeAllViews();availableTokens.clear()
                val groups=ReminderCatalog.groups(data,allRoles,query())
                availableTokens.addAll(groups.inPlay);availableTokens.addAll(groups.notInPlay);availableTokens.addAll(groups.custom)
                val measured=if(list.width>0)list.width else dp(maxOf(1,sheetWidthEstimateDp()-30).toFloat())
                lastGridWidth=measured
                val spec=ReminderTrayStyle.grid(measured,resources.displayMetrics.density,layoutScale(),data.reminderGridSize)
                val cols=spec.columns;val size=spec.chipPx
                val sections=listOf(groups.inPlay,groups.notInPlay,groups.custom)
                val headings=arrayOf("In play","Not in play","Custom reminders")
                val tags=arrayOf("reminder-in-play","reminder-not-in-play","reminder-custom-group")
                var previous=false
                for(k in sections.indices){
                    val tokens=sections[k];if(tokens.isEmpty())continue
                    if(previous){
                        val separator=View(h).apply{setBackgroundColor(LINE)}
                        list.addView(separator,LinearLayout.LayoutParams(-1,maxOf(1,dp(1f))).apply{topMargin=dp(10f);bottomMargin=dp(8f)})
                    }
                    val section=vertical().apply{tag=tags[k]}
                    val heading=text(headings[k],13f,if(k==0)GOLD else MUTED,true).apply{tag=tags[k]+"-heading"}
                    add(section,heading,-1,-2,5)
                    for(i in tokens.indices step cols){
                        val rr=row()
                        for(j in 0 until cols){
                            val tile=if(i+j<tokens.size)tile(tokens[i+j],index,size,place)else View(h)
                            rr.addView(tile,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(2f),0,dp(2f),0)})
                        }
                        add(section,rr,-1,-2,4)
                    }
                    list.addView(section,LinearLayout.LayoutParams(-1,-2));previous=true
                }
                renderRecent.run()
            }
            list.addOnLayoutChangeListener{_,left,_,right,_,_,_,_,_->
                val width=right-left
                if(width>0&&width!=lastGridWidth)list.post{if(list.width>0&&list.width!=lastGridWidth)render.run()}
            }
            val scope=AnimatedSegments(h,arrayOf("Script reminders","All reminders"),null,if(allRoles)1 else 0){i->allRoles=i==1;render.run()}
            scope.tag="reminder-scope"
            for(i in 0 until scope.childCount){
                (scope.getChildAt(i) as TextView).apply{isSingleLine=false;maxLines=2;ellipsize=null;setHorizontallyScrolling(false)}
            }
            val switcher=FrameLayout(h)
            switcher.addView(scope,FrameLayout.LayoutParams(-1,-1));switcher.addView(search,FrameLayout.LayoutParams(-1,-1))
            val height=maxOf(dp(48f),touchSize())
            bar.addView(switcher,LinearLayout.LayoutParams(0,height,1f))
            bar.addView(searchButton,LinearLayout.LayoutParams(height,height).apply{leftMargin=dp(4f)})
            bar.addView(grid,LinearLayout.LayoutParams(height,height).apply{leftMargin=dp(4f)})
            grid.setOnClickListener{
                data.reminderGridSize=(data.reminderGridSize+1)%3;data.save()
                grid.contentDescription=gridLabels[data.reminderGridSize]+", tap to cycle size"
                IconGlyph.apply(grid,"layout-grid",TEXT,18+data.reminderGridSize*3,false);render.run();haptic()
            }
            val keyboard=getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val closeSearch=Runnable{
                searchOpen=false;keyboard?.hideSoftInputFromWindow(search.windowToken,0)
                search.clearFocus();search.visibility=View.GONE;scope.visibility=View.VISIBLE
                searchButton.contentDescription="Search reminders";IconGlyph.apply(searchButton,"search",TEXT,22,false);render.run()
            }
            searchButton.setOnClickListener{
                if(searchOpen)closeSearch.run()else{
                    searchOpen=true;scope.visibility=View.GONE;search.visibility=View.VISIBLE
                    searchButton.contentDescription="Close reminder search";IconGlyph.apply(searchButton,"x",TEXT,22,false)
                    search.requestFocus();search.setSelection(search.length())
                    search.post{if(searchOpen)keyboard?.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT)}
                    render.run()
                }
                haptic()
            }
            if(search is MainActivity.ClearSearchField)search.onExplicitClear=closeSearch
            l.addView(bar,LinearLayout.LayoutParams(-1,height).apply{bottomMargin=dp(5f)})
            add(l,placed,-1,-2,4);add(l,recentRow,-1,-2,5)
            watch(search){if(searchOpen)render.run()};render.run()
            val trayScroll=scroll(list).apply{tag="reminder-scroll"}
            l.addView(trayScroll,LinearLayout.LayoutParams(-1,0,1f))

            val custom=edit("Custom reminder","").apply{tag="custom-reminder-field";visibility=View.GONE;imeOptions=EditorInfo.IME_ACTION_DONE}
            val done=pill("Done",true){
                if(changed!=null){changed.run();dismissUserSheet()}else if(index>=0&&index<data.players.size)openPlayer(index)else closeSheet()
            }.apply{tag="reminder-done"}
            val entry=FrameLayout(h);entry.addView(done,FrameLayout.LayoutParams(-1,-1));entry.addView(custom,FrameLayout.LayoutParams(-1,-1))
            val footer=row().apply{tag="reminder-footer"};footer.addView(entry,LinearLayout.LayoutParams(0,height,1f))
            var customOpen=false
            var customVisual=-1
            fun anchorCustom(open:Boolean){
                // In keyboard-constrained panes, fixed controls above the weighted list must
                // never consume the editor's row. Reparent it first while it has no focus.
                l.removeView(footer)
                if(open){
                    bar.visibility=View.GONE;placed.visibility=View.GONE;recentRow.visibility=View.GONE
                    l.addView(footer,0,LinearLayout.LayoutParams(-1,height).apply{bottomMargin=dp(5f)})
                }else{
                    bar.visibility=View.VISIBLE;placed.visibility=View.VISIBLE
                    l.addView(footer,LinearLayout.LayoutParams(-1,height));renderRecent.run()
                }
                l.requestLayout()
            }
            val customAdd=pill("Custom",false){}.apply{tag="custom-reminder-add";contentDescription="Custom reminder"}
            val refreshCustom=Runnable{
                val ready=customOpen&&custom.text.toString().trim{it<=' '}.isNotEmpty()
                val state=if(ready)2 else if(customOpen)1 else 0
                if(state==customVisual)return@Runnable;customVisual=state
                customAdd.text=if(customOpen)"" else "Custom";customAdd.setTextColor(if(ready)ON_ACCENT else TEXT)
                customAdd.background=bg(if(ready)GOLD else RAISED,LINE,11f)
                IconGlyph.apply(customAdd,if(ready)"check" else if(customOpen)"x" else "plus",if(ready)ON_ACCENT else TEXT,if(ready)22 else 18,!customOpen)
                customAdd.contentDescription=if(ready)"Confirm custom reminder" else if(customOpen)"Cancel custom reminder" else "Custom reminder"
            }
            val closeCustom=Runnable{
                customOpen=false;keyboard?.hideSoftInputFromWindow(custom.windowToken,0);custom.clearFocus()
                custom.setText("");custom.visibility=View.GONE;done.visibility=View.VISIBLE;anchorCustom(false);refreshCustom.run()
            }
            val commitCustom=Runnable{
                val label=custom.text.toString().trim{it<=' '}
                if(label.isEmpty()){closeCustom.run();return@Runnable}
                place.accept(GrimoireData.Reminder(label,"",0xffd9c89b.toInt()));closeCustom.run()
            }
            customAdd.setOnClickListener{
                if(customOpen)commitCustom.run()else{
                    if(searchOpen)closeSearch.run()
                    customOpen=true;anchorCustom(true);done.visibility=View.GONE;custom.visibility=View.VISIBLE;refreshCustom.run()
                    custom.requestFocus();custom.post{if(customOpen){custom.requestRectangleOnScreen(android.graphics.Rect(0,0,custom.width,custom.height),true);keyboard?.showSoftInput(custom,InputMethodManager.SHOW_IMPLICIT)}};haptic()
                }
            }
            custom.setOnEditorActionListener{_,action,_->
                if(action==EditorInfo.IME_ACTION_DONE){commitCustom.run();true}else false
            }
            watch(custom){refreshCustom.run()};refreshCustom.run()
            footer.addView(customAdd,LinearLayout.LayoutParams(maxOf(dp(94f),touchSize()),height).apply{leftMargin=dp(4f)})
            l.addView(footer,LinearLayout.LayoutParams(-1,height))
        }
    }
}
