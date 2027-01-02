package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Rect
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.SheetPage
import java.util.function.Consumer

/** Native panel stack, retained view ownership, adaptive sizing and dismissal. Activity remains the UI host. */
internal class SheetController(private val h:MainActivity){
    private fun dp(n:Int)=h.dp(n.toFloat())
    companion object {
        private val pullOwners=java.util.WeakHashMap<SheetPage,String>()
        fun isPullPage(page:SheetPage?):Boolean=page?.let{it.edgePullKey ?: pullOwners[it]}!=null
    }
    private fun owner(page:SheetPage?):String?=page?.let{it.edgePullKey ?: pullOwners[it]}
    private fun dockToolFor(page:SheetPage?):String?=when(owner(page)){
        "Show","Info"->"Info"
        "Script"->"Script"
        "Add"->"Add"
        "More"->"More"
        else->when(page?.caption){"Info"->"Info";"Script reference"->"Script";"Grimoire tools"->"More";else->null}
    }
    /** Each open pull root owns its nested pages; closing one never dismisses another. */
    fun closePull(label:String):Boolean{
        val active=owner(h.activePage)==label
        val retained=h.sheetHistory.filter{owner(it)==label}
        if(!active&&retained.isEmpty())return false
        if(active){dismissOnly();h.activePage=null}
        for(page in retained){h.sheetHistory.remove(page);discardRetained(page)}
        if(active){if(h.sheetHistory.isNotEmpty())restoreParentSheet()else closeGrimTool()}
        else h.refreshFolders()
        return true
    }
    fun hasActiveSheet()=h.activePage!=null&&(h.sheet?.isShowing==true||h.dockSurface!=null)
    private fun inspectorParked()=(h.grimWorkspace as? GrimFocusWorkspace)?.isInspectorPrimary()==false
    private fun topInspectorSurface():View?=listOfNotNull(h.nightDrawer,h.notesDrawer,h.dockSurface).maxByOrNull(PullStackOrder::of)
    private fun resumeInspector(surface:View){
        PullStackOrder.register(surface);h.focusGrimInspector(true);h.refreshFolders()
    }
    /** A board-primary peek retains its mounted content but a pull handle
     * is visually reset. Selecting it again opens/focuses it, never closes
     * the hidden panel. In focus, a lower open pull becomes the foremost pane. */
    fun resumeAdaptivePull(label:String):Boolean{
        if(!h.adaptiveGrim()||label=="Cover"||label=="Undo")return false
        val physical=when(label){"Night"->h.nightDrawer;"Notes"->h.notesDrawer;else->null}
        if(physical!=null&&(inspectorParked()||topInspectorSurface()!==physical)){
            resumeInspector(physical);return true
        }
        val active=h.dockSurface
        if(active!=null&&owner(h.activePage)==label&&(inspectorParked()||topInspectorSurface()!==active)){
            resumeInspector(active);return true
        }
        val retained=h.sheetHistory.firstOrNull{owner(it)==label&&it.retainedDock}
        if(retained!=null&&owner(h.activePage)!=label){
            if(hasActiveSheet())parkActiveSheet()
            h.sheetHistory.remove(retained);h.sheetHistory.push(retained);restoreParentSheet()
            h.dockSurface?.let(::resumeInspector);return true
        }
        return false
    }
    fun launchGrimoireTool(key:String){when(key){
        "Info","Show"->openDock("Info",Runnable{h.openInfo()})
        "Add"->h.addMenu()
        "Notes"->{if(!resumeAdaptivePull("Notes")){val drawer=h.notesDrawer;if(drawer!=null&&listOfNotNull(h.nightDrawer,h.dockSurface).any{PullStackOrder.of(it)>PullStackOrder.of(drawer)}){PullStackOrder.register(drawer);h.refreshFolders()}else h.openNotes()}}
        "Night"->{if(!resumeAdaptivePull("Night")){val drawer=h.nightDrawer;if(drawer!=null&&listOfNotNull(h.notesDrawer,h.dockSurface).any{PullStackOrder.of(it)>PullStackOrder.of(drawer)}){PullStackOrder.register(drawer);h.refreshFolders()}else h.openNight()}}
        "Cover"->h.toggleCoverDrawer(true)
        "Script"->openDock("Script",Runnable{h.reference()})
        "Undo"->if(h.data.undoBoard())h.showBoard()else h.toast("Nothing to undo")
        "More"->openDock("More",Runnable{h.moreMenu()})
    }}
    fun openDock(tool:String,action:Runnable){
        val requested=h.pendingPullKey
        if(requested!=null){if(closePull(requested))return}
        else{
            if(tool==h.dockTool&&hasActiveSheet()&&h.activePage?.edgePullKey==null){
                val active=h.dockSurface
                if(h.adaptiveGrim()&&active!=null&&(inspectorParked()||topInspectorSurface()!==active)){resumeInspector(active);return}
                closeGrimTool();return
            }
            closeSheet()
        }
        h.pendingPullKey=requested;h.dockTool=tool;action.run()
    }
    fun closeGrimTool(){closeSheet();if(h.grimLayoutPlan?.sliding==true&&h.nightDrawer==null&&h.notesDrawer==null)h.focusGrimInspector(false)}
    /** Captures view-specific setup/player binding ownership for retained panels. */
    fun retainSheetBindings(page:SheetPage):Runnable{
        val rows=h.roleRows;val summary=h.bagSummary;val warnings=h.setupWarnings;val oldPouch=h.pouch;val count=h.bagCount;val bag=h.bagButton;val warning=h.setupWarningButton;val summaryLabel=h.summaryText;val splits=h.splitCells;val sc=h.roleScroll
        val names=HashMap(h.roleNames);val badges=HashMap(h.roleWarningBadges);val tiles=HashMap(h.roleTiles)
        val step=h.setupStep;val previewSeat=h.playerTokenPreviewSeat;val managerSeat=page.managerSeat;val query=h.filter;val abilities=h.showAbilities;val distribution=h.setupDistributionTouched;val preview=h.playerTokenPreview
        return Runnable{h.roleRows=rows;h.bagSummary=summary;h.setupWarnings=warnings;h.pouch=oldPouch;h.bagCount=count;h.bagButton=bag;h.setupWarningButton=warning;h.summaryText=summaryLabel;h.splitCells=splits;h.roleScroll=sc;h.roleNames=names;h.roleWarningBadges=badges;h.roleTiles=tiles;h.setupStep=step;h.filter=query;h.showAbilities=abilities;h.setupDistributionTouched=distribution;h.playerManagerSeat=managerSeat;h.playerTokenPreviewSeat=previewSeat;h.playerTokenPreview=preview}
    }
    fun parkActiveSheet(){
        if(!hasActiveSheet())return;val p=h.activePage ?: return;p.back=h.sheetBack;p.retainedSurface=h.sheetSurface;p.retainedBody=h.sheetBody;p.retainedDialog=h.sheet;p.retainedDock=h.dockSurface!=null;p.retainedHeight=h.sheetSurface?.height?:dp(p.height);p.restoreBindings=retainSheetBindings(p)
        val surface=p.retainedSurface;surface?.apply{animate().cancel();translationX=0f;translationY=0f;alpha=1f;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
        if(p.retainedDock&&h.adaptiveGrim()&&surface!=null&&surface.parent===h.grimInspectorBody)surface.visibility=View.INVISIBLE
        else if(p.retainedDock&&h.boardFrame!=null){val shield=View(h);shield.setBackgroundColor(if(h.pendingPullKey!=null) Color.TRANSPARENT else 0x47000000);shield.isClickable=true;shield.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;shield.elevation=(surface?.elevation ?: 0f)+dp(1);h.boardFrame?.addView(shield,FrameLayout.LayoutParams(-1,-1));p.shield=shield}
        if(h.adaptiveGrim())p.retainedDialog?.hide()
        h.sheetHistory.push(p);h.activePage=null;h.sheet=null;h.sheetSurface=null;h.sheetBody=null;h.sheetBack=null;h.dockSurface=null
    }
    fun removeShield(p:SheetPage?){val shield=p?.shield?:return;(shield.parent as? ViewGroup)?.removeView(shield);p.shield=null}
    fun discardRetained(p:SheetPage?){if(p==null)return;removeShield(p);p.retainedDialog?.dismiss();val surface=p.retainedSurface;if(p.retainedDock&&surface?.parent is ViewGroup){surface.animate().cancel();(surface.parent as ViewGroup).removeView(surface)};p.retainedDialog=null;p.retainedSurface=null;p.retainedBody=null}
    fun restoreParentSheet(){
        val previous=h.sheetHistory.pollFirst()?:run{closeSheet();return};dismissOnly();removeShield(previous);h.activePage=previous;h.sheetSurface=previous.retainedSurface;h.sheetBody=previous.retainedBody;h.sheet=previous.retainedDialog;h.dockSurface=if(previous.retainedDock)h.sheetSurface as LinearLayout? else null;h.sheetBack=previous.back;h.dockTool=dockToolFor(previous) ?: h.dockTool
        previous.restoreBindings?.run();h.sheetSurface?.apply{visibility=View.VISIBLE;animate().cancel();translationX=0f;translationY=0f;clipBounds=null;alpha=1f;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO}
        if(h.adaptiveGrim())h.dockSurface?.let(PullStackOrder::register)
        if(h.adaptiveGrim())h.sheet?.let{if(!it.isShowing)it.show()}
        h.sheet?.window?.setDimAmount(if(h.sheetHistory.isEmpty()) .64f else .30f);positionDock(previous.retainedHeight,false);h.refreshFolders();h.updateBackRegistration()
    }
    fun openBottom(caption:String,height:Int,fill:Consumer<LinearLayout>,retainCharacterParent:Boolean=false){
        val old=h.activePage;val inheritedOwner=owner(old);val inheritedPull=if(!retainCharacterParent&&old!=null&&old.caption==caption)old.edgePullKey else null
        if(h.adaptiveGrim()&&caption.startsWith("Seat ")){
            val stale=h.sheetHistory.filter{it.caption.startsWith("Seat ")}
            for(page in stale){h.sheetHistory.remove(page);discardRetained(page)}
        }
        if(caption=="Info"&&h.screen=="board"&&h.dockTabs!=null&&h.dockTool==null&&!hasActiveSheet()){closeSheet();h.dockTool="Info"}
        if(hasActiveSheet()){
            if(retainCharacterParent)parkActiveSheet()
            else if((h.pendingPullKey==null||h.pendingPullKey==h.activePage?.edgePullKey)&& (h.activePage?.caption==caption||(h.adaptiveGrim()&&h.activePage?.caption?.startsWith("Seat ")==true&&caption.startsWith("Seat ")))){dismissOnly();h.activePage=null}
            else if(h.pendingPullKey==null&&h.sheetHistory.any{it.caption==caption && owner(it)==inheritedOwner}){dismissOnly();h.activePage=null;while(h.sheetHistory.isNotEmpty()){val p=h.sheetHistory.pop();discardRetained(p);if(p.caption==caption && owner(p)==inheritedOwner)break}}
            else parkActiveSheet()
        }else while(h.sheetHistory.isNotEmpty())discardRetained(h.sheetHistory.pop())
        val page=SheetPage(caption,height,fill);h.activePage=page;page.edgePullKey=h.pendingPullKey?:inheritedPull;(page.edgePullKey?:inheritedOwner)?.let{pullOwners[page]=it};h.pendingPullKey=null;renderSheet(page);ContextHints.refresh(h)
    }
    private fun forceInspectorEditorModal(page:SheetPage?):Boolean{
        if(page==null||h.screen!="board")return false;val title=page.caption;if(title in listOf("Share script","End game","Confirm"))return true
        if(h.adaptiveGrim()&&(title=="Setup"||h.sheetHistory.any{it.caption=="Setup"}))return false
        var editor=title=="Player layout"||title=="Edit More panel";if(!editor)editor=h.sheetHistory.any{it.caption=="Info"}&&title in listOf("Info layout","New info token","Edit info token","Front artwork","Reverse artwork","Characters","Token actions","Delete info token?");if(!editor)return false
        val height=if(h.adaptiveGrim())h.grimInspectorHeight()else h.boardFrame?.height?:0;val width=if(h.adaptiveGrim())h.grimInspectorWidth()else 0;return height>0&&height<dp(420)||width>0&&width<dp(420)&&adaptiveDialogArea().width()>width+dp(100)
    }
    fun docked()=!forceInspectorEditorModal(h.activePage)&&(h.adaptiveGrim()||h.dockTool!=null)&&h.screen=="board"&&h.boardFrame!=null&&h.dockTabs!=null
    fun adaptiveDialogArea():Rect=AdaptiveTransient.pane(AdaptiveWindow.of(h))
    fun adaptiveDialogWidthPx()=AdaptiveTransient.width(AdaptiveWindow.of(h),h.activePage?.caption)
    fun positionAdaptiveDialog(dialog:Dialog?,height:Int){
        val win=dialog?.window?:return;val aw=AdaptiveWindow.of(h);val area=adaptiveDialogArea();val width=adaptiveDialogWidthPx();val safeHeight=maxOf(1,minOf(height,AdaptiveTransient.height(aw)));val attr=win.attributes
        if(!AdaptiveTransient.floating(aw)){attr.gravity=Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL;attr.x=0;attr.y=0}else{attr.gravity=Gravity.TOP or Gravity.LEFT;attr.x=area.left+maxOf(0,(area.width()-width)/2);attr.y=area.top+maxOf(0,(area.height()-safeHeight)/2)};win.attributes=attr;win.setLayout(width,safeHeight)
    }
    fun sheetWidthEstimateDp():Int {
        val density=h.resources.displayMetrics.density;val scale=h.layoutScale();if(h.adaptiveGrim()&&!forceInspectorEditorModal(h.activePage))return maxOf(200,Math.round(h.grimInspectorWidth()/(density*scale)))
        val key=h.activePage?.edgePullKey;if(key!=null&&!h.adaptiveGrim()&&docked()){val width=if(h.edgeVertical(key))minOf(h.pullRailWidth(),dp(440)+h.closeClearance(key))else h.pullRailWidth();val inset=if(h.compactHorizontalSheet(key))dp(12)else dp(28)+if(h.edgeVertical(key))h.pullExtent()+h.closeClearance(key)else 0;return maxOf(140,Math.round((width-inset)/(density*scale)))}
        val measured=adaptiveDialogWidthPx();val w=if(measured>0)Math.round(measured/density)else AdaptiveWindow.of(h).widthDp;return maxOf(200,(w/scale).toInt()-(if(docked()&&h.landscape())96 else 0))
    }
    fun maxSheetHeight(dock:Boolean):Int{if(dock&&h.adaptiveGrim())return h.grimInspectorHeight();val windowHeight=h.root?.height?.takeIf{it>0}?:h.resources.displayMetrics.heightPixels;val boardHeight=if(dock&&(h.boardFrame?.height ?: 0)>0)(h.boardFrame?.height ?: 0) else windowHeight-dp(56);if(!dock&&AdaptiveTransient.floating(AdaptiveWindow.of(h)))return maxOf(1,minOf(windowHeight,AdaptiveTransient.height(AdaptiveWindow.of(h))));return maxOf(1,if(dock)boardHeight-dp(10)else windowHeight)}
    fun positionDock(panelHeight:Int,animate:Boolean){h.dockTabs?.apply{elevation=dp(10+3*h.sheetHistory.size).toFloat();this.animate().cancel();translationX=0f;translationY=0f;bringToFront();PersistentTabBar.syncDock(this)}}
    fun setSheetHeight(container:View,opened:Dialog?,height:Int,dock:Boolean){
        if(dock&&h.adaptiveGrim()&&container.parent===h.grimInspectorBody)return;val safe=minOf(maxSheetHeight(dock),maxOf(dp(150),height)).coerceAtLeast(1)
        if(dock){if(container.parent!==h.boardFrame)return;val q=container.layoutParams as FrameLayout.LayoutParams;val page=h.activePage;val key=page?.edgePullKey;q.height=if(key!=null){if(h.edgeVertical(key)||h.compactHorizontalSheet(key)||fullContentPull(page))h.pullRailHeight()else minOf(safe,h.pullRailHeight())}else safe;container.layoutParams=q;positionDock(q.height,false)}else if(opened?.window!=null)positionAdaptiveDialog(opened,safe)
    }
    fun snapHeight(container:View,opened:Dialog?,target:Int,dock:Boolean){
        h.sheetHeightAnimator?.cancel();h.sheetHeightAnimator=null;if(h.data.reduceMotion){setSheetHeight(container,opened,target,dock);return}
        val a=ValueAnimator.ofInt(container.height,target);h.sheetHeightAnimator=a;a.duration=180;a.interpolator=DecelerateInterpolator();a.addUpdateListener{if(h.sheetSurface===container)setSheetHeight(container,opened,it.animatedValue as Int,dock)};a.addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(animation:Animator){if(h.sheetHeightAnimator===a)h.sheetHeightAnimator=null}});a.start()
    }
    fun bindSheetHandle(handle:View,container:View,opened:Dialog?,initial:Int,dock:Boolean){
        handle.contentDescription="Drag to expand, collapse or dismiss panel";handle.isFocusable=true;handle.setOnClickListener{snapHeight(container,opened,if(container.height<maxSheetHeight(dock)-dp(16))maxSheetHeight(dock)else compactSheetHeight(container,initial),dock)}
        handle.setOnTouchListener(object:View.OnTouchListener{var y=0f;var x=0f;var startHeight=0;var dragging=false;override fun onTouch(v:View,e:MotionEvent):Boolean{
            val action=e.actionMasked;if(action==MotionEvent.ACTION_DOWN){y=e.rawY;x=e.rawX;container.animate().cancel();container.alpha=1f;container.translationX=0f;container.translationY=0f;startHeight=container.height;dragging=false;return true};val dy=e.rawY-y;val dx=e.rawX-x
            if(action==MotionEvent.ACTION_MOVE){if(!dragging&&kotlin.math.abs(dy)>dp(8)&&kotlin.math.abs(dy)>kotlin.math.abs(dx)*1.2f)dragging=true;if(dragging){v.parent?.requestDisallowInterceptTouchEvent(true);setSheetHeight(container,opened,startHeight-Math.round(dy),dock)};return true}
            if(action==MotionEvent.ACTION_CANCEL){if(dragging)snapHeight(container,opened,startHeight,dock);v.parent?.requestDisallowInterceptTouchEvent(false);return true}
            if(action==MotionEvent.ACTION_UP){v.parent?.requestDisallowInterceptTouchEvent(false);if(!dragging){if(kotlin.math.hypot(dx,dy)<dp(12))v.performClick();return true};if((dy>dp(65)&&startHeight<=compactSheetHeight(container,initial)+dp(20))||dy>startHeight*.55f){if(!dock&&!h.data.reduceMotion&&h.sheetSurface===container){container.animate().translationY(container.height.toFloat()).setDuration(120).withEndAction{if(h.sheetSurface===container)dismissUserSheet()}.start()}else dismissUserSheet()}else{val target=if(dy< -dp(26))maxSheetHeight(dock)else if(dy>dp(24))compactSheetHeight(container,initial)else startHeight;snapHeight(container,opened,target,dock)};return true};return true
        }})
    }
    private fun fullContentPull(page:SheetPage?)=page?.edgePullKey!=null&&(page.caption=="Info"||page.caption=="Script reference")
    fun contentFitHeight(container:LinearLayout,page:SheetPage,dock:Boolean):Int{
        if(dock&&fullContentPull(page)&&!h.adaptiveGrim())return h.pullRailHeight()
        val width=if(dock&&h.adaptiveGrim())h.grimInspectorWidth()else if(dock&&h.boardFrame!=null&&(h.boardFrame?.width ?: 0)>0)maxOf(1,(h.boardFrame?.width ?: 0)-dp(8))else adaptiveDialogWidthPx().takeIf{it>0}?:h.root?.width?.takeIf{it>0}?:h.resources.displayMetrics.widthPixels
        container.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));val cap=minOf(maxSheetHeight(dock),dp(page.height));if(containsVirtualList(container))return cap;return maxOf(1,minOf(cap,maxOf(dp(150),container.measuredHeight)))
    }
    fun containsVirtualList(view:View):Boolean{if(view is AdapterView<*>)return true;if(view is ViewGroup)for(i in 0 until view.childCount)if(containsVirtualList(view.getChildAt(i)))return true;return false}
    fun compactSheetHeight(surface:View,fallback:Int):Int{val page=h.activePage;return if(page!=null&&h.sheetSurface===surface&&page.fitHeight>0)page.fitHeight else fallback}
    fun refitActiveSheet(anchor:View?){val page=h.activePage?:return;val surface=h.sheetSurface as? LinearLayout?:return;anchor?:return;anchor.post{if(h.activePage!==page||h.sheetSurface!==surface||!anchor.isAttachedToWindow)return@post;val dock=h.dockSurface===surface;val target=contentFitHeight(surface,page,dock);page.fitHeight=target;setSheetHeight(surface,h.sheet,target,dock)}}
    fun refitCharacterSheet(anchor:View?){
        val page=h.activePage?:return;val surface=h.sheetSurface as? LinearLayout?:return;if(page.caption!="Character"||anchor==null||!anchor.isAttachedToWindow||!anchor.isShown)return
        var cursor:View=anchor;while(cursor!==surface&&cursor.parent is View)cursor=cursor.parent as View;if(cursor!==surface)return;val ticket=++h.characterFitGeneration
        anchor.post{if(ticket!=h.characterFitGeneration||h.activePage!==page||h.sheetSurface!==surface||!anchor.isAttachedToWindow||!anchor.isShown)return@post;val dock=h.dockSurface===surface;if(dock&&h.adaptiveGrim()&&surface.parent===h.grimInspectorBody)return@post;val target=contentFitHeight(surface,page,dock);page.fitHeight=target;if(surface.height<=0){setSheetHeight(surface,h.sheet,target,dock);return@post};if(kotlin.math.abs(surface.height-target)>dp(1))snapHeight(surface,h.sheet,target,dock)else{h.sheetHeightAnimator?.cancel();h.sheetHeightAnimator=null}}
    }
    private fun ownsScroll(body:LinearLayout):Boolean{for(i in 0 until body.childCount){val child=body.getChildAt(i);val params=child.layoutParams;if(child is ScrollView||params is LinearLayout.LayoutParams&&params.weight>0)return true};return false}
    fun renderSheet(page:SheetPage){
        if(h.adaptiveGrim()&&!forceInspectorEditorModal(page)){renderGrimInspectorSheet(page);return}
        val caption=page.caption;page.managerSeat=h.playerManagerSeat;h.sheetBack=page.back;val dock=docked()&&caption!="Share script";val pull=page.edgePullKey;val compactPull=h.compactHorizontalSheet(pull);val compactInfo=dock&&!h.landscape()&&pull==null&&caption=="Info"
        val opened=if(dock)null else object:Dialog(h){override fun onBackPressed(){this@SheetController.dismissUserSheet()}}.apply{h.sheet=this;requestWindowFeature(Window.FEATURE_NO_TITLE)}
        val container=h.vertical();PullStackOrder.register(container);if(pull!=null)container.tag="grim-pull-surface";container.orientation=LinearLayout.VERTICAL;h.sheetSurface=container;val shortSetup=caption=="Setup"&&h.compactSetup();var panel=container
        if(caption=="Setup"&&pull==null){SetupActionTray.mount(h,container);panel=h.vertical();container.addView(panel,LinearLayout.LayoutParams(-1,0,1f))}
        panel.setPadding(dp(14),dp(4),dp(14)+(if(dock&&h.landscape()&&!h.grimExternalDock()&&pull==null)dp(92)else 0),dp(if(compactInfo)4 else 12)+(if(dock&&!h.landscape()&&!h.grimExternalDock()&&pull==null)dp(86)else 0))
        val gd=h.gradient(PANEL,SURFACE,20f,LINE)
        if(compactPull)panel.setPadding(dp(6),0,dp(6),0)else if(pull!=null){val side=h.edgeFor(pull);val gutter=h.closeClearance(pull);panel.setPadding(dp(14)+(if(side==FourEdgePacking.RIGHT)h.pullExtent()else if(side==FourEdgePacking.LEFT)gutter else 0),dp(8)+(if(side==FourEdgePacking.BOTTOM)h.pullExtent()else if(side==FourEdgePacking.TOP)gutter else 0),dp(14)+(if(side==FourEdgePacking.LEFT)h.pullExtent()else if(side==FourEdgePacking.RIGHT)gutter else 0),dp(12)+(if(side==FourEdgePacking.TOP)h.pullExtent()else if(side==FourEdgePacking.BOTTOM)gutter else 0))}
        val sheetCorner=h.dp(h.corner(22f)).toFloat();if(!dock&&AdaptiveTransient.floating(AdaptiveWindow.of(h)))gd.cornerRadius=sheetCorner else gd.cornerRadii=floatArrayOf(sheetCorner,sheetCorner,sheetCorner,sheetCorner,0f,0f,0f,0f);panel.background=if(pull==null)gd else h.joinedFolderSurface(pull,if(compactPull)0 else h.pullExtent());panel.isClickable=true
        val handleArea=FrameLayout(h);val handle=View(h);handle.background=h.bg(MUTED,0,99f);handleArea.addView(handle,FrameLayout.LayoutParams(dp(44),dp(4),Gravity.CENTER));h.add(panel,handleArea,-1,if(compactInfo)12 else 19,1);if(shortSetup)handleArea.visibility=View.GONE
        val bar=h.row();val label=h.title(if(compactPull&&caption=="Grimoire tools")"Tools" else if(compactPull&&caption=="Script reference")"Script" else caption,19f);if(compactPull)label.contentDescription=caption;h.fitMeasuredHeading(label,19f);label.setHorizontallyScrolling(false);bar.addView(label,LinearLayout.LayoutParams(0,if(shortSetup)h.touchSize()else maxOf(dp(48),h.touchSize()),1f));label.gravity=Gravity.CENTER_VERTICAL
        if(pull==null||!h.edgeSlots.containsKey(pull)){val close=h.vectorButton(if(pull==null)"x" else h.edgeArrow(pull,true),"Close $caption",::dismissUserSheet);if(shortSetup)bar.addView(close,LinearLayout.LayoutParams(h.touchSize(),h.touchSize()).apply{leftMargin=dp(4)})else h.appendControl(bar,close,48,48,4)}
        if(compactPull){val slot=h.edgeSlots[pull]!!;val railW=h.pullRailWidth();val pad=dp(6);bar.gravity=Gravity.CENTER_VERTICAL;if(slot.x>=railW-slot.x-slot.size)bar.setPadding(pad,0,railW-slot.x+pad,0)else bar.setPadding(slot.x+slot.size+pad,0,pad,0);panel.addView(bar,LinearLayout.LayoutParams(-1,slot.size))}else panel.addView(bar,LinearLayout.LayoutParams(-1,if(shortSetup)h.touchSize()else maxOf(dp(48),h.touchSize())).apply{bottomMargin=dp(if(compactInfo||shortSetup)3 else 6)})
        val body=h.vertical();h.sheetBody=body;panel.addView(body,LinearLayout.LayoutParams(-1,0,1f));page.fill.accept(body);val bodyOwnsScroll=ownsScroll(body)
        if(compactPull&&bodyOwnsScroll&&caption!="Grimoire tools"&&caption!="Script reference"){
            panel.removeView(body);val outer=PanelScrollbars.create(h);outer.isFillViewport=false;val tall=FrameLayout(h);tall.addView(body,FrameLayout.LayoutParams(-1,-1));outer.addView(tall,FrameLayout.LayoutParams(-1,dp(330)));panel.addView(outer,LinearLayout.LayoutParams(-1,0,1f))
        }else if(!bodyOwnsScroll){panel.removeView(body);val safe=h.scroll(body);safe.isFillViewport=false;panel.addView(safe,LinearLayout.LayoutParams(-1,0,1f))}
        if(compactPull&&pull!=null&&h.edgeFor(pull)==FourEdgePacking.BOTTOM){val bp=bar.layoutParams;panel.removeView(bar);panel.addView(bar,bp)};if(pull!=null)handleArea.visibility=View.GONE
        PanelScrollbars.applyTree(container);val initial=contentFitHeight(container,page,dock);page.fitHeight=initial;if(pull==null){bindSheetHandle(handleArea,container,opened,initial,dock);bindSheetHandle(label,container,opened,initial,dock)}else handleArea.visibility=View.GONE
        if(dock){
            h.dockSurface=container;val frame=if(pull==null)FrameLayout.LayoutParams(-1,initial,Gravity.BOTTOM).apply{setMargins(dp(4),0,dp(4),0)}else{val edge=h.edgeFor(pull);val w=h.pullRailWidth();val railHeight=h.pullRailHeight();val vertical=h.edgeVertical(pull);val pw=if(vertical)minOf(w,dp(440)+h.closeClearance(pull))else w;val ph=if(vertical||compactPull||fullContentPull(page))railHeight else minOf(railHeight,initial);h.canvasPanelFrame(edge,pw,ph)}
            requireNotNull(h.boardFrame).addView(container,frame);container.elevation=dp(7+3*h.sheetHistory.size).toFloat();container.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->if(h.dockSurface===container)h.updatePullOcclusion()}
            if(pull!=null){h.setMovingOffset(pull,container,(if(h.data.reduceMotion)0 else maxOf(1,(if(h.edgeVertical(pull))frame.width else frame.height)-(if(compactPull)0 else h.pullExtent()))).toFloat());container.animate().translationX(0f).translationY(0f).setDuration(if(h.data.reduceMotion)0 else 220).setUpdateListener{h.updatePullOcclusion()}.withEndAction{if(h.dockSurface===container){container.translationX=0f;container.translationY=0f;container.clipBounds=null;container.invalidate();h.boardFrame?.invalidate();h.updatePullOcclusion()}}.start();h.refreshFolders()}
            else{container.translationY=if(h.data.reduceMotion)0f else initial.toFloat();val animation=container.animate().translationY(0f).setDuration(if(h.data.reduceMotion)0 else 220);if(!h.landscape())animation.setInterpolator(DecelerateInterpolator());animation.start();if(!h.landscape())positionDock(initial,true)}
            positionDock(initial,false);h.refreshFolders();h.updateBackRegistration()
        }else{
            val dialog=opened!!;dialog.setContentView(container);val win=dialog.window;if(win!=null){h.applyWindowPrivacy(win);win.setBackgroundDrawableResource(android.R.color.transparent);win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);win.attributes=win.attributes.apply{dimAmount=if(h.sheetHistory.isEmpty()).64f else .30f};win.setGravity(Gravity.BOTTOM);win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)}
            dialog.setCanceledOnTouchOutside(true);dialog.show();if(!h.data.reduceMotion){container.translationY=dp(34).toFloat();container.alpha=1f;container.animate().translationY(0f).setDuration(200).setInterpolator(DecelerateInterpolator()).start()};if(win!=null){positionAdaptiveDialog(dialog,initial);ImeMotion.install(win.decorView,h){arrayOf(container)};container.tag=h.registerBack(win,{container},{false},::dismissUserSheet)}
            dialog.setOnDismissListener{if(h.sheet===dialog){if(h.sheetHistory.isNotEmpty())restoreParentSheet()else{h.sheet=null;h.sheetSurface=null;h.sheetBody=null;h.activePage=null;h.sheetBack=null;h.updateBackRegistration()}}};dialog.setOnCancelListener{if(h.sheet===dialog)dismissUserSheet()};h.updateBackRegistration()
        }
    }
    fun renderGrimInspectorSheet(page:SheetPage){
        h.focusGrimInspector(true);page.managerSeat=h.playerManagerSeat;h.sheet=null;h.sheetBack=page.back;val container=h.vertical();PullStackOrder.register(container);container.tag="grim-context-panel";h.sheetSurface=container;h.dockSurface=container;var panel=container
        if(page.caption=="Setup"){SetupActionTray.mount(h,container);panel=h.vertical();container.addView(panel,LinearLayout.LayoutParams(-1,0,1f))}
        panel.setPadding(dp(10),dp(8),dp(10),dp(10));panel.background=h.bg(SURFACE,0,14f);panel.isClickable=true;val bar=h.row();val label=h.title(page.caption,19f);h.fitMeasuredHeading(label,19f);label.setHorizontallyScrolling(false);label.gravity=Gravity.CENTER_VERTICAL;bar.addView(label,LinearLayout.LayoutParams(0,dp(48),1f));if(h.sheetHistory.isNotEmpty())h.appendControl(bar,h.vectorButton("chevron-left","Back to previous panel",::dismissUserSheet),48,48,4);h.appendControl(bar,h.vectorButton("x","Hide ${page.caption}",{if(h.sheetHistory.isNotEmpty())restoreParentSheet()else closeGrimTool()}),48,48,4);h.add(panel,bar,-1,48,6)
        val body=h.vertical();h.sheetBody=body;panel.addView(body,LinearLayout.LayoutParams(-1,0,1f));page.fill.accept(body);if(!ownsScroll(body)){panel.removeView(body);val safe=h.scroll(body);safe.isFillViewport=false;panel.addView(safe,LinearLayout.LayoutParams(-1,0,1f))}
        PanelScrollbars.applyTree(container);requireNotNull(h.grimInspectorBody).addView(container,FrameLayout.LayoutParams(-1,-1));container.elevation=dp(2+h.sheetHistory.size).toFloat();page.fitHeight=h.grimInspectorHeight();if(!h.data.reduceMotion){container.alpha=1f;container.translationY=dp(8).toFloat();container.animate().translationY(0f).setDuration(140).start()};h.refreshFolders();h.updateBackRegistration()
    }
    fun dismissOnly(){h.clearBackLayers();val old=h.sheet;h.sheet=null;h.sheetBody=null;h.sheetBack=null;h.sheetSurface=null;if(old?.isShowing==true)old.dismiss();val v=h.dockSurface;if(v!=null){h.dockSurface=null;v.animate().cancel();(v.parent as? ViewGroup)?.removeView(v)}}
    fun closeSheet(){val old=h.sheetHeightAnimator;h.sheetHeightAnimator=null;old?.cancel();h.characterFitGeneration++;h.dismissAddStrip();h.clearBackLayers();dismissOnly();h.activePage=null;while(h.sheetHistory.isNotEmpty())discardRetained(h.sheetHistory.pop());h.dockTool=null;h.pendingPullKey=null;positionDock(0,false);h.refreshFolders();h.updateBackRegistration();ContextHints.refresh(h)}
    fun dismissUserSheet(){
        if(h.adaptiveGrim()&&h.dockSurface!=null&&h.dockSurface?.parent===h.grimInspectorBody){if(h.sheetHistory.isNotEmpty())restoreParentSheet()else{val back=h.sheetBack;closeGrimTool();back?.run()};return}
        if(h.sheetHistory.isNotEmpty()){val leaving=h.sheetSurface;if(leaving==null||h.data.reduceMotion){restoreParentSheet();return};leaving.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;leaving.animate().cancel();leaving.animate().translationY(maxOf(dp(80),leaving.height).toFloat()).setDuration(150).withEndAction{if(h.sheetSurface===leaving)restoreParentSheet()}.start();return}
        val back=h.sheetBack;if(back!=null){closeSheet();back.run();return};val leaving=h.sheetSurface
        if(leaving!=null&&!h.data.reduceMotion){leaving.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;leaving.animate().cancel();val key=h.activePage?.edgePullKey;val x=if(key!=null&&h.edgeVertical(key))h.edgeSign(key)*h.folderTravel(key,leaving)else 0f;val y=if(key!=null){if(h.edgeVertical(key))0f else h.edgeSign(key)*h.folderTravel(key,leaving)}else maxOf(dp(80),leaving.height).toFloat();leaving.animate().translationX(x).translationY(y).setDuration(165).withEndAction{if(h.sheetSurface===leaving)closeSheet()}.start()}else closeSheet()
    }
    fun chooseSheet(title:String,choices:Array<String>,select:Consumer<Int>,back:Runnable?){openBottom(title,minOf(650,108+choices.size*54),Consumer{l->val rows=h.vertical();rows.background=h.bg(SURFACE,LINE,13f);rows.clipToOutline=true;for(i in choices.indices){if(i>0)h.actionDivider(rows);val choice=h.actionRow("chevron-right",choices[i]){select.accept(i)};choice.background=h.actionSurface(Color.TRANSPARENT,0,0f,TEXT);h.add(rows,choice,-1,52,0)};l.addView(h.scroll(rows),LinearLayout.LayoutParams(-1,0,1f))});h.sheetBack=back}
}
