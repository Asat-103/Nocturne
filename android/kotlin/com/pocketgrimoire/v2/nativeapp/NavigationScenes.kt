package com.pocketgrimoire.v2.nativeapp

import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.*
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import java.util.function.BiConsumer

/** Secure private surfaces and retained navigation scenes. Never previews player-facing secrets. */
internal class NavigationScenes(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private var settingsPlate:FrameLayout?=null
    private fun finishSettingsMotion(){
        settingsPlate?.let{plate->plate.animate().cancel();plate.removeAllViews();detach(plate)};settingsPlate=null
        h.root?.let{it.animate().cancel();it.translationY=0f;it.alpha=1f}
    }
    private fun preferInteractiveRefresh(view:View) {
        if(Build.VERSION.SDK_INT>=35) try {
            view.setRequestedFrameRate(if(h.data.reduceMotion) View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT else View.REQUESTED_FRAME_RATE_CATEGORY_HIGH)
        } catch(_:LinkageError) { /* Older vendor frameworks keep the system default. */ }
    }
    fun applyWindowPrivacy(window:Window?) {
        if(window==null) return
        if(h.data!=null)preferInteractiveRefresh(window.decorView)
        if(h.data!=null && h.data.privacyProtection) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    fun applyPrivacyProtection() {
        applyWindowPrivacy(h.window)
        if(Build.VERSION.SDK_INT>=33) h.setRecentsScreenshotEnabled(h.data==null || !h.data.privacyProtection)
        h.sheet?.let { applyWindowPrivacy(it.window) }
        h.privateLayers.forEach { applyWindowPrivacy(it.dialog.window) }
    }
    fun showPrivate(content:BiConsumer<FrameLayout,Runnable>) {
        if(h.isFinishing || h.root==null) return
        val activity=h.window;val parent=h.privateLayers.peek()
        val ownerWindow=if(parent!=null) parent.dialog.window else h.sheet?.takeIf{it.isShowing}?.window ?: activity
        val owner=if(parent!=null) parent.frame else if(h.sheet?.isShowing==true) h.sheetSurface else h.root
        val access=owner?.importantForAccessibility ?: View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        val activitySecure=activity.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE!=0
        val ownerSecure=ownerWindow!=null && ownerWindow.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE!=0
        applyWindowPrivacy(activity);applyWindowPrivacy(ownerWindow);owner?.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val dialog=object:Dialog(h) { override fun onBackPressed() { closePrivate() } }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setCanceledOnTouchOutside(false)
        val frame=FrameLayout(h);frame.background=h.gradFelt();frame.isClickable=true;dialog.setContentView(frame)
        val win=dialog.window
        if(win!=null) { win.setBackgroundDrawable(ColorDrawable(BG));applyWindowPrivacy(win);win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);win.setWindowAnimations(0);win.statusBarColor=BG;win.navigationBarColor=BG }
        val layer=MainActivity.PrivateLayer(dialog,frame,owner,access,ownerWindow,ownerSecure,activitySecure)
        h.privateLayers.push(layer);h.privateOverlayView=frame;h.privateOverlayBack=Runnable { closePrivate() }
        try {
            content.accept(frame,Runnable { if(h.privateLayers.peek()===layer) closePrivate() });dialog.show()
            if(win!=null) {
                win.setLayout(-1,-1)
                if(Build.VERSION.SDK_INT>=33) win.onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { if(h.privateLayers.peek()===layer) closePrivate() }
            }
            dialog.setOnDismissListener { if(h.privateLayers.peek()===layer) closePrivate() }
        } catch(failure:RuntimeException) { closePrivate();throw failure }
    }
    fun closePrivate() {
        val layer=h.privateLayers.poll() ?: return
        layer.frame.removeAllViews();layer.dialog.setOnDismissListener(null);if(layer.dialog.isShowing) layer.dialog.dismiss()
        layer.owner?.importantForAccessibility=layer.access;applyWindowPrivacy(layer.ownerWindow);applyPrivacyProtection()
        val parent=h.privateLayers.peek();h.privateOverlayView=parent?.frame;h.privateOverlayBack=if(parent==null) null else Runnable { closePrivate() }
    }
    fun clearPrivate() { while(!h.privateLayers.isEmpty()) closePrivate() }
    private fun trimHomeLayers() {
        while(h.homeLayers.size>3) {
            val discard=h.homeLayers.keys.firstOrNull { it!=h.currentHomeTab && it!=h.homeBackTab() && it!=h.settingsReturnTab } ?: break
            h.homeLayers.remove(discard)
        }
    }
    fun resetRoot(which:String) {
        clearPrivate();finishSettingsMotion();val previous=h.screen;var old=h.root;h.townUi?.beforeRootReset();clearBackLayers();h.closeSheet()
        if(previous=="home" && old!=null && h.renderedHomeTab>=0) {
            val style=h.homeLayerStyle()
            if(h.layerStyle!=style) { h.homeLayers.clear();h.layerStyle=style }
            else { h.homeLayers.remove(h.renderedHomeTab);h.homeLayers[h.renderedHomeTab]=old }
            trimHomeLayers()
        }
        if(which=="private" && previous=="board" && old!=null) {
            val continuation=h.returnFromShow;h.showCover();h.returnFromShow=continuation;h.safePrivateLayer=h.root;old=h.root
        } else if(which=="private" && previous=="home") h.safePrivateLayer=old else if(which!="private") h.safePrivateLayer=null
        if(h.navigationHost==null) {
            val host=FrameLayout(h);h.navigationHost=host;host.setBackgroundColor(BG)
            host.addOnLayoutChangeListener { _,l,t,r,b,ol,ot,or,ob->h.observeAdaptiveWindow(r-l,b-t,or-ol,ob-ot) }
            h.setContentView(host)
            ImeMotion.install(host,h) { arrayOf(liveHomeNav(h.root),if(!h.landscape() && !h.adaptiveGrim()) h.dockTabs else null,if(!h.landscape() && !h.adaptiveGrim() && h.activePage?.let{it.edgePullKey==null}==true) h.dockSurface else null,if(!h.adaptiveGrim() && h.edgeFor("Notes")==FourEdgePacking.BOTTOM) h.notesDrawer else null) }
        }
        val host=h.navigationHost ?: return;host.removeAllViews();host.setBackgroundColor(BG)
        h.closingFolders.clear();h.privateOverlayView=null;h.privateOverlayBack=null;h.drawStage=null;h.nightDrawer=null;h.coverDrawer=null;h.notesDrawer=null;h.emptyBoardAction=null;h.boardStatus=null;h.folderRail=null;h.townControls=null;h.townPhaseState=null;h.townPhaseAction=null;h.townPromptAction=null;h.screen=which
        applyPrivacyProtection();val freshRoot=FrameLayout(h).apply{background=h.gradient(BG,PANEL,0f,0);preferInteractiveRefresh(this)};h.root=freshRoot;h.dockTabs=null;h.dockSurface=null;h.dockTool=null
        if(which=="home") { h.renderedHomeTab=h.currentHomeTab;h.layerStyle=h.homeLayerStyle() }
        val window=AdaptiveWindow.forScene(h,which);h.adaptiveRenderedTopology=window.topology();val safe=window.safeBounds();val whole=window.fullBounds();val params=FrameLayout.LayoutParams(-1,-1)
        params.setMargins(safe.left,safe.top,whole.right-safe.right,whole.bottom-safe.bottom);host.addView(freshRoot,params);h.updateBackRegistration()
    }
    private fun currentRoute():Int = if(h.screen=="board") 8 else h.currentHomeTab
    private fun valid(route:Int)=route in 0..8 && route!=2 && h.data.homeTabVisible(route)
    private fun pushOrigin(route:Int) {
        if(h.tabHistory.peekLast()!=route) h.tabHistory.addLast(route)
        while(h.tabHistory.size>24) h.tabHistory.removeFirst()
    }
    fun hasPreviousRoute():Boolean=h.tabHistory.any{it!=currentRoute()&&valid(it)}
    fun previousRoute():Int {
        val current=currentRoute()
        val reverse=h.tabHistory.descendingIterator()
        while(reverse.hasNext()) { val candidate=reverse.next();if(candidate!=current&&valid(candidate))return candidate }
        val fallback=when(current){4->h.settingsReturnTab;3->h.gamesReturnTab;8->h.currentHomeTab;else->0}
        return if(fallback!=current&&valid(fallback))fallback else 0
    }
    private fun takePrevious():Int {
        val current=currentRoute()
        while(h.tabHistory.isNotEmpty()){val next=h.tabHistory.removeLast();if(next!=current&&valid(next))return next}
        return previousRoute()
    }
    fun backRoute(animate:Boolean) {
        val target=takePrevious()
        switchRoute(target,false,animate)
    }
    fun closeSettings(animate:Boolean) {
        if(h.screen!="home" || h.currentHomeTab!=4) return
        backRoute(animate)
    }
    fun makeSafeHomeLayer(tab:Int):FrameLayout {
        val savedRoot=h.root;val oldSettingsHub=h.settingsHub;val savedTab=h.currentHomeTab;val savedSubtab=h.scriptsSaved;val savedHomebrew=h.scriptsHomebrew;val savedScripts=h.scriptsHome.snapshot();val savedEdit=h.homeEditDiscard
        val view=FrameLayout(h);h.root=view;h.currentHomeTab=tab
        try { h.renderHomeFrame() } finally { h.root=savedRoot;h.settingsHub=oldSettingsHub;h.currentHomeTab=savedTab;h.scriptsSaved=savedSubtab;h.scriptsHomebrew=savedHomebrew;h.homeEditDiscard=savedEdit;h.scriptsHome.restore(savedScripts) }
        return view
    }
    fun liveHomeNav(layer:FrameLayout?):View? {
        if(layer==null) return null
        for(i in 0 until layer.childCount) { val child=layer.getChildAt(i);if(child.tag=="home-nav-tabs") return child }
        return null
    }
    private fun detach(view:View) { (view.parent as? ViewGroup)?.removeView(view) }
    private fun previewFrame():FrameLayout=object:FrameLayout(h) { override fun onInterceptTouchEvent(event:MotionEvent)=true }.also { it.isClickable=true;it.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    private fun preparePreview(view:View) { detach(view);view.animate().cancel();view.translationX=0f;view.translationY=0f;view.alpha=1f;view.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
    fun prepareRootBackLayer() {
        val host=h.navigationHost ?: return;val scene=h.root ?: return;if(h.rootBackPreview!=null) return
        var prior=when { h.screen=="board"->h.homeLayers[h.homeBackTab()];h.screen=="home" && (h.currentHomeTab!=0||h.hasTabHistory())->h.homeLayers[h.homeBackTab()];h.screen=="private"->h.safePrivateLayer;else->null }
        if(prior==null && h.homeBackTab()==8) return
        if(prior==null && (h.screen=="board" || h.screen=="home")) prior=makeSafeHomeLayer(h.homeBackTab())
        if(prior==null) return
        preparePreview(prior);val preview=previewFrame();h.rootBackPreview=preview;preview.addView(prior,FrameLayout.LayoutParams(-1,-1))
        if(h.screen=="home" && h.currentHomeTab!=4 && (h.currentHomeTab!=0||h.hasTabHistory())) {
            val live=liveHomeNav(h.root);h.slideNavHidden=liveHomeNav(prior);h.slideNavHidden?.visibility=View.INVISIBLE;h.slideContent=mainContent(h.root)
            scene.addView(preview,0,FrameLayout.LayoutParams(-1,-1));h.layoutBackLayer(preview,scene)
            val indicator=live?.findViewWithTag<View>("home-nav-indicator");h.slideIndicator=indicator;val target=live?.findViewWithTag<View>("route-"+h.homeBackTab())
            if(indicator!=null) { h.slideIndicatorX=indicator.x;h.slideIndicatorTarget=target?.left?.toFloat() ?: h.slideIndicatorX }
        } else { host.addView(preview,0,FrameLayout.LayoutParams(-1,-1));h.layoutBackLayer(preview,host) }
    }
    fun prepareSheetBackLayer() {
        if(h.sheetBackPreview!=null || h.sheetHistory.isEmpty()) return
        val previous=h.sheetHistory.peek();val retained=previous.retainedSurface ?: return
        if(retained.parent!=null) return
        val host=if(h.docked()) h.boardFrame else h.root
        if(host==null) return
        preparePreview(retained);val preview=previewFrame();h.sheetBackPreview=preview
        preview.addView(retained,FrameLayout.LayoutParams(-1,maxOf(dp(150),previous.retainedHeight),Gravity.BOTTOM))
        val index=if(h.docked()) maxOf(0,host.indexOfChild(h.dockSurface)) else host.childCount
        host.addView(preview,index,FrameLayout.LayoutParams(-1,-1));h.layoutBackLayer(preview,host);if(h.docked()) h.dockTabs?.bringToFront()
    }
    fun mainContent(layer:FrameLayout?):View? {
        if(layer==null) return null
        for(i in 0 until layer.childCount) { val v=layer.getChildAt(i);if(v.tag!="home-nav-tabs" && v.tag!="home-edit-floating" && v!==h.rootBackPreview && v is LinearLayout) return v }
        return null
    }
    fun navigateHomeTab(target:Int) {
        val route=if(target==2) { h.scriptsSaved=true;h.scriptsHomebrew=false;1 } else target
        if(route==currentRoute()) return
        if(h.homeEditDiscard!=null) { h.confirm("Discard unsaved Home layout changes?") { h.homeEditDiscard?.run();navigateHomeTab(route) };return }
        if(route==3&&currentRoute()==4){h.settingsHub?.gotoPage("archives",1);return}
        switchRoute(route,true,true)
    }
    private fun settingsMotion(prior:FrameLayout?, entering:Boolean, animate:Boolean) {
        val scene=h.root ?: return
        val host=h.navigationHost ?: return
        if(!animate||h.data.reduceMotion||prior==null||prior===scene)return
        val shift=maxOf(dp(100),host.height/5).toFloat()
        detach(prior);prior.animate().cancel();prior.translationX=0f;prior.translationY=0f;prior.alpha=1f
        val plate=previewFrame();settingsPlate=plate;plate.addView(prior,FrameLayout.LayoutParams(-1,-1))
        val bounds=FrameLayout.LayoutParams(scene.layoutParams as FrameLayout.LayoutParams)
        val done=Runnable{plate.removeAllViews();detach(plate);if(settingsPlate===plate)settingsPlate=null}
        if(entering){
            host.addView(plate,0,bounds)
            scene.translationY=-shift;scene.alpha=0f
            scene.animate().translationY(0f).alpha(1f).setDuration(230).withEndAction(done).start()
        }else{
            host.addView(plate,bounds)
            plate.animate().translationY(-shift).alpha(0f).setDuration(210).withEndAction(done).start()
        }
    }
    private fun switchRoute(route:Int,record:Boolean,animate:Boolean) {
        val old=currentRoute()
        if(route==old)return
        val prior=h.root
        if(record)pushOrigin(old)
        if(route==4){h.settingsReturnTab=old;h.settingsReturnCovered=old==8&&h.data.covered;if(record)h.resetSettingsRoute()}
        if(route==3)h.gamesReturnTab=old
        if(old==4)h.settingsHub?.remember()
        if(route==8){
            val covered=old==4&&h.settingsReturnCovered
            h.settingsReturnCovered=false
            if(h.currentHomeTab==4)h.currentHomeTab=h.tabHistory.toList().lastOrNull{it!=4&&it!=8&&valid(it)}?:0
            if(h.data.hasActiveSession())h.resumeExistingGame()else h.showBoard()
            if(covered&&h.screen=="board"&&!h.data.drawActive)h.showCoverDrawer(false)
            if(old==4)settingsMotion(prior,false,animate)
            return
        }
        if(route==1&&old!=1&&ScriptTools.definitelyOffline(h)){h.scriptsSaved=true;h.scriptsHomebrew=false}
        h.currentHomeTab=route;h.showHome()
        if(route==4||old==4){settingsMotion(prior,route==4,animate);return}
        if(!animate||h.data.reduceMotion||prior==null||h.root==null||h.screen!="home"||prior===h.root||old==8)return
        val incoming=mainContent(h.root) ?: return
        val scene=h.root ?: return;val nav=liveHomeNav(prior);val live=liveHomeNav(scene);nav?.visibility=View.INVISIBLE;detach(prior)
        val leaving=FrameLayout(h);leaving.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;leaving.addView(prior,FrameLayout.LayoutParams(-1,-1));scene.addView(leaving,0,FrameLayout.LayoutParams(-1,-1))
        val w=maxOf(dp(220),AdaptiveWindow.of(h).contentWidthPx()).toFloat();val dir=h.homeSlideDirection(old,route).toFloat()
        incoming.translationX=dir*w;leaving.animate().translationX(-dir*w).setDuration(220).start()
        incoming.animate().translationX(0f).setDuration(220).withEndAction { nav?.visibility=View.VISIBLE;leaving.removeAllViews();if(leaving.parent===scene) scene.removeView(leaving) }.start()
        val marker=live?.findViewWithTag<View>("home-nav-indicator");val from=live?.findViewWithTag<View>("route-"+old);val to=live?.findViewWithTag<View>("route-"+route)
        if(marker!=null && from!=null && to!=null) marker.post { marker.x=from.left.toFloat();marker.animate().x(to.left.toFloat()).setDuration(220).start() }
    }
    fun clearBackLayers() {
        h.slideNavHidden?.visibility=View.VISIBLE;h.slideNavHidden=null;h.slideContent?.let { it.animate().cancel();it.translationX=0f };h.slideContent=null
        h.slideIndicator?.let { it.animate().cancel();it.x=h.slideIndicatorX };h.slideIndicator=null
        for(layer in arrayOf(h.rootBackPreview,h.sheetBackPreview)) if(layer!=null) { layer.removeAllViews();detach(layer) }
        h.rootBackPreview=null;h.sheetBackPreview=null
    }
}
