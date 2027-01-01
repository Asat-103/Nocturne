package com.pocketgrimoire.v2.nativeapp

import android.content.ClipData
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.Locale
import java.util.function.Consumer
import java.util.function.BooleanSupplier

/** One native character-picker page for normal and Town setup; unchanged bag commands and contextual actions. */
internal object SetupCharacterPage {
    private fun linked(h:MainActivity)=h.townUi?.linked()==true
    @JvmStatic fun count(h:MainActivity,value:Int){
        if(linked(h))return
        h.data.count=value.coerceIn(5,h.data.maxSetupPlayers());h.data.setupTargetChoice=""
        while(h.data.bag.size>h.data.count)h.data.bag.removeAt(h.data.bag.lastIndex)
        h.data.ensureSeats();h.data.save();h.refreshBag()
    }
    private fun splitCells(h:MainActivity,row:LinearLayout){
        h.splitCells=Array(5){i->
            h.text("",11.5f,h.teamColor(i),false).apply{
                gravity=Gravity.CENTER;h.fitTwoLines(this,8f,11.5f)
                tag="setup-split-count-$i"
                visibility=if(i==4&&h.data.count<=15)View.GONE else View.VISIBLE
                row.addView(this,LinearLayout.LayoutParams(0,h.dp(38f),1f).apply{setMargins(h.dp(2f),0,h.dp(2f),0)})
            }
        }
    }
    @JvmStatic fun refreshSplit(h:MainActivity){
        val actual=h.data.actual();val target=h.data.target()
        val base=GrimoireData.split(h.data.count)
        val branches=SetupDrawCommands.variants(h.data)
        h.splitCells?.forEachIndexed{i,cell->
            if(cell==null)return@forEachIndexed
            val delta=target[i]-base[i]
            cell.visibility=if(i==4&&target[i]==0&&actual[i]==0)View.GONE else View.VISIBLE
            val team=h.teamLabel(i)
            val modified=delta!=0||branches.any{it[i]!=base[i]}
            val label=team+if(modified)" *" else ""
            val count=label+"\n"+actual[i]+" / "+target[i]
            cell.text=if(!modified)count else SpannableString(count).apply{
                setSpan(ForegroundColorSpan(MainActivity.GOLD),team.length,label.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            cell.setOnClickListener(if(branches.size>1)View.OnClickListener{SetupWarnings.chooseSplit(h)} else null)
            cell.contentDescription=h.teamLabel(i)+", "+actual[i]+" selected of "+target[i]+
                if(delta==0)"" else ", adjusted from base "+base[i]
            cell.background=if(actual[i]==target[i])h.bg(MainActivity.blend(MainActivity.SURFACE,0xff4ade80.toInt(),.12f),0,8f)else null
        }
    }
    @JvmStatic fun split(h:MainActivity,changed:Runnable,touched:BooleanSupplier,onTouch:Runnable):LinearLayout{
        if(linked(h)){
            val strip=h.card();val distribution=h.row();splitCells(h,distribution);h.add(strip,distribution,-1,42,0);return strip
        }
        val compact=h.resources.configuration.screenHeightDp/h.layoutScale()<720
        // A newly installed app starts expanded even on short phones. A
        // Storyteller's own saved collapse preference is still respected.
        val expanded=h.data.splitExpanded
        val controls=h.card();if(compact)controls.setPadding(h.dp(8f),h.dp(5f),h.dp(8f),h.dp(5f))
        val head=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
        val bagCount=h.title("Players: "+h.data.count,16f);h.bagCount=bagCount
        bagCount.apply{gravity=Gravity.CENTER_VERTICAL;setSingleLine(true);h.fitLine(this,12f,16f)}
        val strip=DistributionStrip(h,h.data.count){n->count(h,n);changed.run()};strip.setExpanded(expanded)
        strip.tag="setup-count-slider"
        val expand=h.vectorButton(if(expanded)"chevron-up" else "chevron-down",if(expanded)"Collapse team table" else "Expand team table",Runnable{})
        expand.tag="setup-split-toggle"
        val arrange={
            // Keep the number on the immediate left of the compact track.
            // The expanded track aligns precisely above its distribution table.
            (strip.parent as? LinearLayout)?.removeView(strip)
            head.removeAllViews()
            head.addView(bagCount,if(strip.expanded)LinearLayout.LayoutParams(0,-2,1f) else LinearLayout.LayoutParams(-2,-2).apply{rightMargin=h.dp(7f)})
            if(!strip.expanded)head.addView(strip,LinearLayout.LayoutParams(0,h.dp(48f),1f))
            head.addView(expand,h.lp(48,48).apply{leftMargin=h.dp(4f)})
            if(strip.expanded)controls.addView(strip,1,LinearLayout.LayoutParams(-1,h.dp(164f)).apply{bottomMargin=h.dp(3f)})
        }
        h.add(controls,head,-1,48,0);arrange()
        expand.setOnClickListener{
            onTouch.run();h.data.splitExpanded=!strip.expanded;h.data.save();strip.setExpanded(h.data.splitExpanded)
            arrange()
            IconGlyph.apply(expand,if(h.data.splitExpanded)"chevron-up" else "chevron-down",MainActivity.TEXT,22,false)
            expand.contentDescription=if(h.data.splitExpanded)"Collapse team table" else "Expand team table";h.haptic()
        }
        val travellers=h.vertical()
        val extra=h.text("Travellers: "+maxOf(0,h.data.count-15),13f,MainActivity.MUTED,false);h.add(travellers,extra,-1,-2,1)
        val slider=h.expressiveSlider().apply{max=5;progress=maxOf(0,h.data.count-15)}
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){}
            override fun onStopTrackingTouch(b:SeekBar){}
            override fun onProgressChanged(b:SeekBar,n:Int,fromUser:Boolean){if(fromUser){count(h,15+n);strip.setCount(h.data.count);extra.text="Travellers: $n";changed.run()}}
        })
        h.add(travellers,slider,-1,48,2);travellers.visibility=if(h.data.maxSetupPlayers()>15&&h.data.count>=15)View.VISIBLE else View.GONE
        h.add(controls,travellers,-1,-2,2)
        strip.setCountListener{n->count(h,n);travellers.visibility=if(h.data.maxSetupPlayers()>15&&h.data.count>=15)View.VISIBLE else View.GONE;slider.progress=maxOf(0,h.data.count-15);extra.text="Travellers: "+maxOf(0,h.data.count-15);changed.run()}
        val splitSummary=h.row();h.summaryText=null;splitCells(h,splitSummary);h.add(controls,splitSummary,-1,38,0)
        return controls
    }
    private fun duplicates(h:MainActivity):MainActivity.NativeToggle=h.NativeToggle(h,"Duplicates",h.data.allowDuplicates){on->
        h.data.allowDuplicates=on
        if(!on)h.data.bag=ArrayList(LinkedHashSet(h.data.bag))
        h.data.save();h.refreshBag();rows(h)
    }.apply{
        tag="setup-duplicates";gravity=Gravity.START or Gravity.CENTER_VERTICAL
        // The toggle remains one accessible control; its visual label and
        // track no longer separate across the entire panel.
        getChildAt(0).layoutParams=LinearLayout.LayoutParams(-2,-2).apply{rightMargin=h.dp(9f)}
    }
    @JvmStatic fun mount(h:MainActivity,l:LinearLayout){
        val data=h.data
        if(data.count>data.maxSetupPlayers()){data.count=data.maxSetupPlayers();while(data.bag.size>data.count)data.bag.removeAt(data.bag.lastIndex);data.save()}
        data.ensureSeats();val short=h.compactSetup();val all=h.vertical().apply{isFocusableInTouchMode=true}
        val paneWidth=h.sheetWidthEstimateDp()
        val paneHeight=h.grimInspectorHeight()/(h.resources.displayMetrics.density*h.layoutScale())
        // The board stays full size on tablets. A slim landscape inspector
        // cannot dedicate most of its height to the expanded player table.
        // Keep that table expanded inside its options panel, not in front
        // of the role list; the count remains visible in the header.
        val inspectorCompact=h.adaptiveGrim()&&h.landscape()&&paneWidth<540&&paneHeight in 1f..720f
        val optionsMode=short||inspectorCompact
        val wide=AdaptiveTransient.splitSetup(paneWidth, AdaptiveWindow.of(h).heightDp)
        val details=if(wide)h.vertical() else all
        if(!optionsMode)h.add(details,h.splitControl{rows(h)},-1,-2,6)
        val warnings=h.vertical();h.setupWarnings=warnings
        val searchRow=h.row();val search=h.edit("Characters",h.filter);searchRow.addView(search,LinearLayout.LayoutParams(0,h.setupTouch(48),1f))
        searchRow.addView(NativePicker.viewButton(h){
            val y=h.roleScroll?.scrollY?:0;rows(h);h.roleScroll?.post{h.roleScroll?.scrollTo(0,y)};h.roleRows?.let{NativePicker.animate(h,it)}
        },LinearLayout.LayoutParams(CharacterViewer.compactWidth(h),h.setupTouch(48)).apply{leftMargin=h.dp(8f)})
        h.watch(search){v->h.filter=v;rows(h)}
        if(optionsMode){
            if(h.tinySetup()&&!linked(h)){
                val editions=h.vectorButton("chevron-left","Back to editions"){h.showSetup(0)}
                searchRow.addView(editions,0,LinearLayout.LayoutParams(h.setupTouch(48),h.setupTouch(48)))
            }
            val options=h.pill(if(inspectorCompact)"${data.count} Players" else "",false,Runnable{}).apply{
                tag="setup-player-options";contentDescription="Player count and duplicates"
                if(inspectorCompact){h.fitLine(this,9f,12f);setPadding(h.dp(4f),0,h.dp(4f),0)}
                else IconGlyph.apply(this,"settings",MainActivity.TEXT,22,false)
            }
            options.setOnClickListener{h.openBottom("Setup options",420){panel->
                val body=h.vertical();h.add(body,h.splitControl{options.contentDescription="Player count "+data.count+" and duplicates";if(inspectorCompact)options.text="${data.count} Players";rows(h)},-1,-2,5)
                h.setupAction(body,duplicates(h),48,4);panel.addView(h.scroll(body),LinearLayout.LayoutParams(-1,0,1f));h.setupAction(panel,h.pill("Done",true,h::dismissUserSheet),48,0)
            }}
            h.bagCount=null;searchRow.addView(options,LinearLayout.LayoutParams(if(inspectorCompact)h.dp(98f) else h.setupTouch(48),h.setupTouch(48)).apply{leftMargin=h.dp(4f)})
        }
        if(!wide)h.setupAction(all,searchRow,48,3)
        val controls=h.row();controls.addView(duplicates(h),LinearLayout.LayoutParams(0,h.setupTouch(48),1f));if(!optionsMode)h.setupAction(details,controls,48,4)
        val roleRows=h.vertical().apply{if(wide)tag="setup-split-picker"};h.roleRows=roleRows;h.add(all,roleRows,-1,-2,0);h.roleScroll=h.scroll(all)
        val roleViewport=FrameLayout(h).apply{tag="setup-role-viewport";clipChildren=false}
        roleViewport.addView(h.roleScroll,FrameLayout.LayoutParams(-1,-1))
        // A compact warning stays with the role list without consuming its
        // entire width or a permanent extra footer row.
        warnings.tag="setup-warning-floating";warnings.gravity=Gravity.END
        roleViewport.addView(warnings,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.END).apply{
            rightMargin=h.dp(8f);bottomMargin=h.dp(6f)
        })
        if(wide){
            val workspace=h.row()
            val splitScroll=h.scroll(details);splitScroll.isFillViewport=false
            workspace.addView(splitScroll,LinearLayout.LayoutParams(h.dp(340f),-1).apply{rightMargin=h.dp(12f)})
            val picker=h.vertical().apply{tag="setup-adaptive-picker-pane"}
            h.setupAction(picker,searchRow,48,6)
            picker.addView(roleViewport,LinearLayout.LayoutParams(-1,0,1f))
            workspace.addView(picker,LinearLayout.LayoutParams(0,-1,1f))
            l.addView(workspace,LinearLayout.LayoutParams(-1,0,1f))
        }else l.addView(roleViewport,LinearLayout.LayoutParams(-1,0,1f))
        val counts=h.row()
        lateinit var random:TextView
        random=h.pill("Randomize",false){
            val randomize=Runnable{
                val request=SetupDrawCommands.bagRequest(data)
                val complete:(List<String>?)->Unit = { planned->
                    if(random.isAttachedToWindow&&!h.isFinishing&&!h.isDestroyed){
                        random.isEnabled=true;random.alpha=1f
                        if(SetupDrawCommands.applyBag(data,request,planned)){
                            data.save();h.toast("Bag randomized for variety. Review the setup warnings.")
                        }else if(SetupDrawCommands.bagRequest(data)!=request)h.toast("Selection changed. Randomize again.")
                        else h.toast("No supported starting split found. Choose characters manually for this setup.")
                        h.refreshBag();rows(h)
                    }
                }
                if(request.options.size>40){
                    // Large imported catalogues can require a bounded search.
                    // Resolve immutable inputs off the UI thread, and apply
                    // only if the live bag still matches the original request.
                    random.isEnabled=false;random.alpha=.6f
                    Thread({
                        val result=try{SetupDrawCommands.plan(request,java.security.SecureRandom())}catch(_:RuntimeException){null}
                        h.runOnUiThread{complete(result)}
                    },"setup-bag-planner").start()
                }else complete(SetupDrawCommands.plan(request,java.security.SecureRandom()))
            }
            if(data.bag.isEmpty())randomize.run()else h.confirm("Replace the "+data.bag.size+" selected characters with a new randomized bag?",randomize)
        }.apply{setPadding(h.dp(4f),0,h.dp(4f),0);minWidth=h.touchSize();tag="setup-randomize";h.fitLine(this,10f,13f)
            if(short){contentDescription="Randomize";text="";IconGlyph.apply(this,"dice-5",MainActivity.TEXT,22,false)}}
        counts.addView(random,LinearLayout.LayoutParams(0,maxOf(h.dp(48f),h.touchSize()),1f).apply{setMargins(h.dp(2f),0,h.dp(2f),0)})
        val bag=h.pill("Bag "+data.bag.size+"/"+data.count,false,h::openInventory).apply{
            gravity=Gravity.CENTER;setSingleLine(true);setPadding(h.dp(4f),0,h.dp(4f),0);minWidth=h.touchSize();tag="setup-bag";h.fitLine(this,9f,13f)
            contentDescription="Bag, "+data.bag.size+" of "+data.count+" selected. Review selected characters";IconGlyph.apply(this,"eye",MainActivity.GOLD,17,true)
        }
        h.bagButton=bag;counts.addView(bag,LinearLayout.LayoutParams(0,h.setupTouch(48),1f).apply{setMargins(h.dp(2f),0,h.dp(2f),0)})
        if(!short)h.setupAction(l,counts,48,4)
        val actions=h.row();val draw=h.pill(if(linked(h))"Publish tokens" else "Draw tokens",true,h::startDrawFromSelection).apply{
            minHeight=h.touchSize();setSingleLine(true);h.fitLine(this,10f,14f)
            if(h.tinySetup()||h.sheetWidthEstimateDp()<360||AdaptiveWindow.of(h).widthDp<380){text=if(linked(h))"Publish" else "Draw";contentDescription=if(linked(h))"Publish tokens" else "Draw tokens"}
        }
        h.weighted(actions,draw,2);draw.layoutParams.height=h.setupTouch(48)
        val add=h.pill("Add to grim",false){
            if(data.bag.isEmpty())h.toast("Select character tokens")else if(data.players.size+data.bag.size>20)h.toast("Maximum 20 seats")else{data.addSelectedToBoard();h.closeSheet();h.showBoard()}
        }.apply{setSingleLine(true);setPadding(h.dp(3f),0,h.dp(3f),0);setTextSize(TypedValue.COMPLEX_UNIT_PX,12.5f*h.resources.displayMetrics.density*h.uiScale());IconGlyph.apply(this,"plus",MainActivity.TEXT,17,true);minHeight=h.touchSize()}
        if(!linked(h)){h.weighted(actions,add,2);add.layoutParams.height=h.setupTouch(48)}
        if(short){
            val footer=h.row()
            footer.addView(counts,LinearLayout.LayoutParams(0,h.setupTouch(52),.9f))
            footer.addView(actions,LinearLayout.LayoutParams(0,h.setupTouch(52),1.3f).apply{leftMargin=h.dp(5f)})
            h.setupAction(l,footer,52,0)
        }else h.setupAction(l,actions,52,0)
        rows(h);h.refreshBag();all.requestFocus()
    }
    @JvmStatic fun rows(h:MainActivity){
        val parent=h.roleRows?:return
        parent.removeAllViews();h.roleNames.clear();h.roleTiles.clear();h.roleWarningBadges.clear()
        val query=h.filter.lowercase(Locale.US)
        for(i in 0 until 5){
            val roles=h.data.playable().filter{it.team==GrimoireData.TEAMS[i]&&it.name.lowercase(Locale.US).contains(query)}
            if(roles.isEmpty())continue
            val group=h.text(h.teamLabel(i).uppercase(Locale.US),12f,h.teamColor(i),false).apply{
                typeface=Typeface.DEFAULT_BOLD;gravity=Gravity.CENTER_VERTICAL
                CharacterTypeArtwork.applyHeader(this,GrimoireData.TEAMS[i],h.dp(28f),h.dp(6f))
            };h.add(parent,group,-1,-2,5)
            if(h.tinySetup())compactRows(h,roles)else NativePicker.rows(h,parent,roles,true,true,{r->h.toggleBag(r,h.roleTiles[r.id])},{r,t->
                h.roleTiles[r.id]=t.view;h.roleNames[r.id]=t.name;h.roleWarningBadges[r.id]=t.badge
                t.view.setOnLongClickListener{v->v.startDragAndDrop(ClipData.newPlainText("Role",r.id),View.DragShadowBuilder(t.token),r.id,0);h.haptic();true}
            })
        };h.refreshBag()
    }
    @JvmStatic fun compactRows(h:MainActivity,roles:List<GrimoireData.Role>){
        val parent=h.roleRows?:return
        val viewer=NativePicker.viewer(h);val columns=if(viewer.mode==CharacterViewer.SINGLE)1 else 2;viewer.mode=CharacterViewer.SINGLE
        val target=h.touchSize()+h.dp(4f)
        for(i in roles.indices step columns){
            val rr=h.row()
            for(j in 0 until columns){
                if(i+j>=roles.size){rr.addView(View(h),LinearLayout.LayoutParams(0,target,1f));continue}
                val r=roles[i+j];val tile=viewer.card(r,true,{h.toggleBag(r,h.roleTiles[r.id])},null,false)
                tile.view.setPadding(h.dp(4f),0,h.dp(4f),0);tile.view.minimumHeight=h.touchSize();tile.view.gravity=Gravity.CENTER_VERTICAL
                val art=minOf(h.dp(38f),target-h.dp(6f));(tile.art.parent as View).layoutParams=LinearLayout.LayoutParams(art,art)
                h.fitLine(tile.name,10f,13f);tile.name.gravity=Gravity.CENTER_VERTICAL;tile.name.includeFontPadding=false
                tile.view.addView(h.vectorButton("info","Read "+r.name+" ability"){CharacterPanel.show(h,r)},LinearLayout.LayoutParams(h.touchSize(),h.touchSize()))
                h.roleTiles[r.id]=tile.view;h.roleNames[r.id]=tile.name;h.roleWarningBadges[r.id]=tile.badge
                tile.view.setOnLongClickListener{v->v.startDragAndDrop(ClipData.newPlainText("Role",r.id),View.DragShadowBuilder(tile.art),r.id,0);h.haptic();true}
                rr.addView(tile.view,LinearLayout.LayoutParams(0,target,1f).apply{if(j>0)leftMargin=h.dp(4f)})
            }
            h.add(parent,rr,-1,-2,3)
        }
    }
}
