package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Typeface
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import java.util.Collections
import java.util.Locale

/** Retained setup pages and the selected bag. */
internal class SetupFlowController(private val h:MainActivity) {
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.title(value:String,size:Int)=title(value,size.toFloat())
    private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())

    private fun dp(n:Int)=h.dp(n.toFloat())
    private var pageAnimator:ValueAnimator?=null
    private var editionFitHeight=0
    private var editionOpenHeight=0
    fun setupTabs(l:LinearLayout,n:Int) {
        if(h.townUi?.linked()==true) {
            val locked=h.text("Town game · "+h.data.count+" locked players",13,GOLD,false)
            locked.gravity=Gravity.CENTER; h.add(l,locked,-1,38,4); h.setupSegment=null; return
        }
        val segment=AnimatedSegments(h,arrayOf("Editions","Characters ("+h.data.bag.size+")"),null,n,h::showSetup)
        h.setupSegment=segment;h.setupAction(l,segment,48,4)
    }
    fun mountedSetup()=h.activePage?.caption=="Setup" && h.setupOwner===h.sheetSurface && h.setupSwitcher?.isAttachedToWindow==true
    fun swapSetup(n:Int,motion:Boolean) {
        val switcher=h.setupSwitcher ?: return
        pageAnimator?.let { pageAnimator=null;it.cancel() }
        h.sheetHeightAnimator?.let { it.cancel();h.sheetHeightAnimator=null }
        val old=if(h.setupStep==0) h.setupEditionPage else h.setupCharacterPage
        h.setupStep=n
        h.setupSegment?.let { it.setSelectedIndex(n,true); it.visibility=if(h.tinySetup()) View.GONE else View.VISIBLE }
        val incoming=(if(n==0) h.setupEditionPage else h.setupCharacterPage) ?: h.vertical().also { next ->
            if(n==0) { h.setupEditionPage=next;h.editionPanel(next) } else { h.setupCharacterPage=next;h.setupWarnings=null;h.setupWarningButton=null;h.characterPanel(next) }
            switcher.addView(next,FrameLayout.LayoutParams(-1,-1))
        }
        for(i in 0 until switcher.childCount) {
            val page=switcher.getChildAt(i)
            page.animate().cancel();page.alpha=1f;page.translationY=0f
            page.visibility=if(page===old || page===incoming) View.VISIBLE else View.GONE
            page.importantForAccessibility=if(page===incoming) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        incoming.bringToFront();if(n==1) refreshBag()
        val page=h.activePage;val surface=h.sheetSurface;val mounted=mountedSetup()&&page!=null&&surface!=null;val dock=mounted && h.docked();val window=if(mounted) h.sheet else null
        val start=surface?.height ?: 0
        if(mounted&&n==1&&old!==incoming&&old===h.setupEditionPage){
            editionFitHeight=page?.fitHeight?:0;editionOpenHeight=start
        }
        val target=if(mounted&&page!=null&&surface!=null){
            page.height=if(n==0)SetupEditions.height(h) else 836
            val maximum=h.maxSheetHeight(dock)
            if(n==0){
                // The first visit uses the grid's intrinsic initial viewport;
                // returning from Characters restores the user's expanded size.
                val fixed=if(editionFitHeight>0)editionFitHeight else if(h.adaptiveGrim()&&dock)maximum else {
                    old?.takeIf{it!==incoming}?.visibility=View.GONE
                    val fit=h.contentFitHeight(surface as LinearLayout,page,dock)
                    old?.takeIf{it!==incoming}?.visibility=View.VISIBLE
                    fit
                }
                page.fitHeight=minOf(maximum,fixed)
                minOf(maximum,maxOf(page.fitHeight,editionOpenHeight))
            }else minOf(maximum,dp(page.height)).also{page.fitHeight=it}
        }else 0
        if(old!=null && old!==incoming && mounted && motion && !h.data.reduceMotion && ValueAnimator.areAnimatorsEnabled() && switcher.height>0 && start>0 && surface!=null) {
            val travel=dp(36)*(if(n==1) 1f else -1f);incoming.translationY=travel; incoming.alpha=0f
            val animation=ValueAnimator.ofFloat(0f,1f);pageAnimator=animation
            animation.duration=260;animation.interpolator=PathInterpolator(.2f,0f,0f,1f)
            animation.addUpdateListener { value ->
                if(h.sheetSurface!==surface) return@addUpdateListener
                val p=value.animatedValue as Float
                old.translationY=-travel*p;old.alpha=maxOf(0f,1-p*2.5f)
                incoming.translationY=travel*(1-p);incoming.alpha=((p-.18f)/.68f).coerceIn(0f,1f)
                if(start!=target) h.setSheetHeight(surface,window,Math.round(start+(target-start)*p),dock)
            }
            animation.addListener(object:AnimatorListenerAdapter(){
                override fun onAnimationEnd(done:Animator) {
                    if(pageAnimator===animation) {
                        pageAnimator=null;old.visibility=View.GONE;old.alpha=1f;old.translationY=0f;incoming.alpha=1f;incoming.translationY=0f
                        if(h.sheetSurface===surface) h.setSheetHeight(surface,window,target,dock)
                    }
                }
            }); animation.start()
        } else {
            if(old!=null && old!==incoming) old.visibility=View.GONE
            if(mounted && surface!=null) h.setSheetHeight(surface,window,target,dock)
        }
        FirstRunHelp.setupStep(h,n)
    }
    fun showSetup(requested:Int) {
        var requestedStep=requested
        val towns=h.townUi
        if(towns?.linked()==true) { if(!towns.linkedPreparing()) { towns.openLinkedTown();return };requestedStep=1 }
        if(h.data.drawActive) { if(h.data.manualDraw) h.manualSheet() else h.showDrawHandover();return }
        val n=if(requestedStep==0) 0 else 1
        if(mountedSetup()) { if(h.setupStep!=n) swapSetup(n,true) else if(n==1) refreshBag();return }
        h.setupStep=n;h.setupWarnings=null;h.setupWarningButton=null;editionFitHeight=0;editionOpenHeight=0
        h.openBottom("Setup",if(n==0) SetupEditions.height(h) else 836) { l ->
            h.setupOwner=h.sheetSurface;setupTabs(l,n)
            val switcher=FrameLayout(h);h.setupSwitcher=switcher;switcher.tag="setup-pages"
            h.setupEditionPage=null;h.setupCharacterPage=null;l.addView(switcher,LinearLayout.LayoutParams(-1,0,1f));swapSetup(n,false)
        }
    }
    fun refreshSetupSelection():Boolean {
        while(h.activePage?.caption?.let{it!="Setup"}==true && !h.sheetHistory.isEmpty() && h.inEditionSetup()) h.restoreParentSheet()
        val editionPage=h.setupEditionPage?:return false
        val switcher=h.setupSwitcher?:return false
        if(!mountedSetup() || h.setupStep!=0) return false
        h.setupCharacterPage?.let { switcher.removeView(it);h.setupCharacterPage=null }
        h.setupSegment?.setLabel(1,"Characters ("+h.data.bag.size+")")
        SetupEditions.refresh(h,editionPage,h::selectSetupEdition)
        h.root?.findViewWithTag<LinearLayout>("grim-script-header-holder")?.let { holder -> val bounds=holder.getChildAt(0)?.layoutParams;holder.removeAllViews();val mark=ScriptIdentity.header(h,h.data.scriptName);mark.contentDescription=h.data.scriptName+", script options";holder.addView(mark,bounds?:LinearLayout.LayoutParams(-1,h.catalogueControlHeightPx())) }
        h.board?.reload()
        if(h.data.players.isEmpty() && h.emptyBoardAction==null && h.boardFrame!=null) h.mountEmptyBoardAction()
        h.statusChanged();h.refreshGameNotification(true)
        // Selection changes only retained views. Keep the current measured
        // panel height and bottom anchor, whether collapsed or expanded.
        return true
    }
    fun refreshBag() {
        FirstRunHelp.bagReady(h);h.setupSegment?.setLabel(1,"Characters ("+h.data.bag.size+")");h.renderSetupWarnings();h.bagCount?.text="Players: "+h.data.count
        h.setupCharacterPage?.findViewWithTag<MainActivity.NativeToggle>("setup-duplicates")?.let{toggle->
            if(toggle.checked!=h.data.allowDuplicates){toggle.checked=h.data.allowDuplicates;toggle.track.animateTo(toggle.checked)}
        }
        h.bagButton?.let { button ->
            button.text="Bag "+h.data.bag.size+"/"+h.data.count
            button.contentDescription="Bag, "+h.data.bag.size+" of "+h.data.count+" selected. Review selected characters"
            IconGlyph.apply(button,"eye",GOLD,17,true)
            button.setOnDragListener { _,e ->
                if(e.action==DragEvent.ACTION_DROP && e.localState is String) {
                    h.data.role(e.localState as String)?.let { r -> if(!h.data.bag.contains(r.id) || h.data.allowDuplicates) { if(h.data.addBag(r.id)) { h.setupPing(r);h.haptic();refreshBag() } else h.toast("Bag is full") } }
                }
                true
            }
        }
        SetupCharacterPage.refreshSplit(h)
        for((id,v) in h.roleTiles) {
            val selected=id in h.data.bag;v.background=h.bg(if(selected) RAISED else SURFACE,if(selected) GOLD else 0,10)
            val r=h.data.role(id)!!;val jinx=selected && h.hasSelectedJinx(id);val bracket=h.setupBracketLines(r).isNotEmpty()
            h.roleWarningBadges[id]?.let { warning -> warning.visibility=if(selected && (bracket || jinx)) View.VISIBLE else View.GONE;warning.text=if(bracket) "!" else "?";warning.background=h.bg(if(bracket) 0xffb53e42.toInt() else 0xffa67a25.toInt(),0,99) }
            val copies=Collections.frequency(h.data.bag,id)
            v.contentDescription=r.name+(if(bracket) ", setup warning" else "")+(if(jinx) ", active jinx" else "")+(if(selected) ", "+copies+" selected, "+(if(h.data.allowDuplicates) "tap to manage copies" else "tap to remove") else ", tap to add")
            h.roleNames[id]?.let { label -> label.text=r.name+(if(copies>0) " ✓"+(if(copies>1 || h.data.allowDuplicates) " ×"+copies else "") else "");label.setTextColor(if(selected) GOLD else TEXT) }
        }
    }
    fun copyCounter(role:GrimoireData.Role,updated:Runnable?) {
        h.openBottom("Copies · "+role.name,340) { l ->
            val hero=h.row();hero.gravity=Gravity.CENTER_VERTICAL;hero.addView(GrimoireBoard.TokenView(h,h.data,role,if(role.evil()) "evil" else "good",false,false,0),h.lp(82,82))
            val ability=h.text(role.ability,13,TEXT,false);ability.maxLines=5
            val ap=LinearLayout.LayoutParams(0,-2,1f);ap.leftMargin=dp(10);hero.addView(ability,ap);h.add(l,hero,-1,90,10)
            val counter=h.row();counter.gravity=Gravity.CENTER;val value=h.title("",23);value.gravity=Gravity.CENTER
            val controls=arrayOfNulls<TextView>(2)
            val refresh=Runnable {
                val n=Collections.frequency(h.data.bag,role.id);value.text="×"+n;value.contentDescription=n.toString()+" copies of "+role.name
                controls[0]!!.isEnabled=n>0;controls[0]!!.alpha=if(n>0) 1f else .4f
                val canAdd=h.data.bag.size<h.data.count && (h.data.allowDuplicates || n==0)
                controls[1]!!.isEnabled=canAdd;controls[1]!!.alpha=if(canAdd) 1f else .4f
                refreshBag();updated?.run()
            }
            controls[0]=h.vectorButton("minus","Remove one "+role.name) { if(h.data.bag.remove(role.id)) { h.data.save();refresh.run();h.haptic() } }
            controls[1]=h.vectorButton("plus","Add one "+role.name) { if(h.data.addBag(role.id)) { h.setupPing(role);refresh.run();h.haptic() } }
            counter.addView(controls[0],h.lp(60,56));counter.addView(value,LinearLayout.LayoutParams(0,dp(56),1f));counter.addView(controls[1],h.lp(60,56))
            h.add(l,counter,-1,56,10);h.add(l,h.pill("Done",true,h::dismissUserSheet),-1,50,0);refresh.run()
        }
    }
    fun showSplitTable() {
        h.openBottom("Distribution",420) { l ->
            val hs=HorizontalScrollView(h);PanelScrollbars.style(hs);hs.isFillViewport=false;val table=h.vertical()
            for(r in -1 until 4) {
                val rr=h.row();val header=h.text(if(r<0) "Team" else h.teamLabel(r),12,if(r<0) GOLD else h.teamColor(r),false)
                header.gravity=Gravity.CENTER_VERTICAL;rr.addView(header,h.lp(96,48))
                for(n in 5..15) {
                    val t=h.text(if(r<0) n.toString() else GrimoireData.split(n)[r].toString(),13,when { n>h.data.maxSetupPlayers()->MUTED;n==h.data.count->GOLD;else->TEXT },false)
                    t.gravity=Gravity.CENTER;t.isEnabled=n<=h.data.maxSetupPlayers();t.alpha=if(t.isEnabled) 1f else .48f;t.background=h.bg(if(n==h.data.count) RAISED else SURFACE,if(n==h.data.count) GOLD else 0,8)
                    t.contentDescription=n.toString()+" players, "+(if(r<0) "select" else h.teamLabel(r)+" "+GrimoireData.split(n)[r])
                    t.setOnClickListener { if(n<=h.data.maxSetupPlayers()) { h.setSetupCount(n);showSetup(1) } };rr.addView(t,h.lp(48,48))
                };h.add(table,rr,-2,48,2)
            }
            hs.addView(table);l.addView(hs,LinearLayout.LayoutParams(-1,0,1f));h.add(l,h.pill("Done",true) { showSetup(1) },-1,48,0)
        }
        h.sheetBack=Runnable { showSetup(1) }
    }
    fun showSeatNames() {
        val back=h.setupStep;h.data.ensureSeats()
        h.openBottom("Seat names",730) { l ->
            val list=h.vertical();val fields=ArrayList<EditText>()
            for(i in 0 until h.data.count) { val e=h.edit("Player "+(i+1),h.data.seats[i]);fields.add(e);h.add(list,e,-1,48,5) }
            l.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f))
            h.add(l,h.pill("Numbered seats",false) { fields.forEachIndexed { i,e -> e.setText("Player "+(i+1)) } },-1,48,5)
            h.add(l,h.pill("Save names",true) { fields.forEachIndexed { i,e -> h.data.seats[i]=e.text.toString() };h.data.save();showSetup(back) },-1,48,0)
        };h.sheetBack=Runnable { showSetup(back) }
    }
    fun openInventory() {
        h.openBottom("Inside the bag",680) { l ->
            val list=h.vertical();val controls=h.row();val count=h.title(h.data.bag.size.toString()+" selected",16);controls.addView(count,LinearLayout.LayoutParams(0,-2,1f))
            lateinit var render:Runnable
            render=Runnable {
                list.removeAllViews();count.text=h.data.bag.size.toString()+" selected";val viewer=NativePicker.viewer(h);val cols=NativePicker.columns(h,viewer,true)
                val ids=h.data.bag.distinct()
                for(i in ids.indices step cols) {
                    val row=h.row()
                    for(j in 0 until cols) {
                        if(i+j>=ids.size) { h.weighted(row,View(h),2);continue }
                        val id=ids[i+j];val r=h.data.role(id)
                        if(r==null) { h.weighted(row,View(h),2);continue }
                        val copies=Collections.frequency(h.data.bag,id)
                        val t=NativePicker.tile(h,viewer,r,true,true) { if(h.data.allowDuplicates) copyCounter(r,render) else if(h.data.bag.remove(id)) { h.data.save();refreshBag();render.run() } }
                        t.view.contentDescription=r.name+", "+copies+" selected, tap to "+(if(h.data.allowDuplicates) "manage copies" else "remove");t.name.text=r.name+" ×"+copies;h.weighted(row,t.view,2)
                    };h.add(list,row,-1,-2,4)
                }
            }
            h.appendControl(controls,NativePicker.viewButton(h,render),144,48,6);h.add(l,controls,-1,48,6);render.run();l.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f));h.add(l,h.pill("Back to characters",true,h::dismissUserSheet),-1,48,0)
        }
    }
    fun chooseDisguise(id:String) {
        val choices=h.data.scriptRoles().filter { h.data.validDisguise(id,it.id) }
        h.openBottom("Shown Character",700) { l ->
            val controls=h.row();val search=h.edit("Find character","");controls.addView(search,LinearLayout.LayoutParams(0,dp(48),1f));val list=h.vertical()
            val render=Runnable {
                list.removeAllViews();val q=search.text.toString().lowercase(Locale.US);val filtered=choices.filter { it.name.lowercase(Locale.US).contains(q) }
                NativePicker.rows(h,list,filtered,true,{ r -> h.data.disguises[id]=r.id;h.data.save();showSetup(1);h.startDrawFromSelection() },null)
            }
            h.appendControl(controls,NativePicker.viewButton(h,render),144,48,6);h.add(l,controls,-1,48,6);h.watch(search) { render.run() };render.run();l.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f))
        }
    }
    fun manualSheet() {
        h.openBottom("Manual assignment",780) { l ->
            val list=h.vertical();h.add(list,h.text("Choose seats to swap their roles.",13,MUTED,false),-1,-2,8)
            for((i,id) in h.data.drawOrder.withIndex()) {
                val r=h.data.role(id)!!;val row=h.seatRoleRow(r,(i+1).toString()+". "+h.data.seats[i]) {
                    val options=Array(h.data.drawOrder.size) { j -> h.data.seats[j]+" · "+h.data.role(h.data.drawOrder[j])!!.name }
                    h.chooseSheet("Swap Seat "+(i+1),options,{ w -> Collections.swap(h.data.drawOrder,i,w);h.data.save();manualSheet() },{ manualSheet() })
                };h.add(list,row,-1,60,5)
            }
            l.addView(h.scroll(list),LinearLayout.LayoutParams(-1,0,1f))
            h.add(l,h.pill("Confirm assignments",true) confirm@{
                val i=h.data.drawOrder.indexOf("marionette")
                if(i>=0) { val n=h.data.drawOrder.size;if(h.data.role(h.data.drawOrder[(i+n-1)%n])!!.team!="demon" && h.data.role(h.data.drawOrder[(i+1)%n])!!.team!="demon") { h.toast("Marionette must sit next to the Demon.");return@confirm } }
                h.data.dealAll();h.closeSheet();h.showBoard()
            },-1,48,5)
            h.add(l,h.pill("Cancel setup",false) { h.data.drawActive=false;h.data.manualDraw=false;h.data.drawOrder.clear();h.data.drawSlots.clear();h.data.drawChosen=false;h.data.covered=false;h.data.save();showSetup(2) },-1,48,0)
        }
    }
}
