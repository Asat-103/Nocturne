package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.NOTIFICATION_PERMISSION

/** Android lifecycle and insets; the Java host retains only framework super calls. */
internal class ActivityLifecycle(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private val reflow=Runnable {
        h.adaptiveRefreshQueued=false
        if(!h.isFinishing && !h.isDestroyed && AdaptiveWindow.of(h).topology()!=h.adaptiveRenderedTopology) reflowScene()
    }
    fun create(state:Bundle?) {
        h.window.statusBarColor=BG;h.window.navigationBarColor=BG;h.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val priorSave=h.getSharedPreferences("pg_native_v2",Context.MODE_PRIVATE).contains("state")
        h.data=GrimoireData(h);h.applyPrivacyProtection();h.uiPersonalization=UiPersonalization.open(h)
        if(h.getSharedPreferences("towns-grim-link",Context.MODE_PRIVATE).contains("town")) {
            h.ensureTownUi();if(h.townUi?.linked()==true && !h.data.townsEnabled) { h.data.townsEnabled=true;h.data.save() }
        }
        h.applyTheme();h.titleFont=AppTypography.secondary(h,h.data.secondaryFont)
        if(state!=null) {
            val tab=state.getInt("nocturne-home-tab",0);h.currentHomeTab=if(h.data.homeTabVisible(tab)) tab else 0
            h.scriptsSaved=state.getBoolean("nocturne-saved-scripts",false);h.scriptsHomebrew=h.data.homebrewDiscovery && state.getBoolean("nocturne-homebrew-scripts",false)
            state.getIntArray("nocturne-tab-history")?.takeLast(24)?.filter{it in 0..8&&it!=2}?.forEach(h.tabHistory::addLast);h.settingsReturnTab=state.getInt("nocturne-settings-return",0);h.settingsReturnCovered=state.getBoolean("nocturne-settings-covered",false);h.gamesReturnTab=state.getInt("nocturne-games-return",4)
            h.restoreSettingsRouteState(state);AdaptiveCataloguePane.restoreState(h,state)
        }
        if(h.data.drawActive) { if(h.data.manualDraw) { h.showBoard();h.manualSheet() } else h.showDrawHandover() }
        else if(!h.restoreGrimWorkspaceState(state)) { if(h.data.covered && h.data.players.isNotEmpty()) h.showCover() else h.showInitialHome() }
        h.townUi?.receiveInvite(h.intent);h.handleNotificationIntent(h.intent);h.refreshGameNotification(false)
        if(state==null && !h.data.reduceMotion) launchWordmark()
        FirstRunHelp.onLaunch(h,priorSave)
        if(h.data.needsRecoveryNotice()) Handler(Looper.getMainLooper()).postDelayed({ if(!h.isFinishing && !h.isDestroyed && h.data.needsRecoveryNotice()) { h.toast("Couldn't restore the saved game. Open Settings > Saved Games & Archives.");h.data.markRecoveryNoticeSeen() } },750)
    }
    fun launchWordmark() {
        if(h.root==null || h.isFinishing) return
        val scene=h.root ?: return
        val launch=object:FrameLayout(h) {
            var started=false
            override fun dispatchDraw(c:Canvas) {
                super.dispatchDraw(c)
                if(!started && isAttachedToWindow) {
                    started=true;postDelayed({ if(parent===scene) animate().alpha(0f).setDuration(110).withEndAction { if(parent===scene) scene.removeView(this) }.start() },0)
                }
            }
        }
        launch.tag="nocturne-launch-wordmark";launch.setBackgroundColor(BG);launch.isClickable=false;launch.elevation=dp(48).toFloat()
        val mark=NocturneWordmark(h);mark.setLaunchMode(true);mark.tag="launch-wordmark"
        val p=FrameLayout.LayoutParams(-1,dp(if(h.resources.configuration.screenHeightDp<500) 112 else 156),Gravity.CENTER);p.leftMargin=dp(16);p.rightMargin=dp(16);launch.addView(mark,p);scene.addView(launch,FrameLayout.LayoutParams(-1,-1))
    }
    fun save(state:Bundle) {
        if(h.data==null) return
        state.putInt("nocturne-home-tab",h.currentHomeTab);state.putBoolean("nocturne-saved-scripts",h.scriptsSaved);state.putBoolean("nocturne-homebrew-scripts",h.scriptsHomebrew)
        state.putIntArray("nocturne-tab-history",h.tabHistory.toIntArray());state.putInt("nocturne-settings-return",h.settingsReturnTab);state.putBoolean("nocturne-settings-covered",h.settingsReturnCovered);state.putInt("nocturne-games-return",h.gamesReturnTab)
        h.saveSettingsRouteState(state);h.captureGrimWorkspaceState(state);AdaptiveCataloguePane.saveState(h,state)
    }
    fun newIntent(intent:Intent) { h.intent=intent;h.townUi?.receiveInvite(intent);h.handleNotificationIntent(intent) }
    fun start() { if(h.hingeTracker==null) h.hingeTracker=AdaptiveHingeTracker(h);h.hingeTracker?.start() }
    fun resume() { ContextHints.foreground(h,true);h.applyPrivacyProtection();h.townUi?.onResume();h.refreshGameNotification(false);OfficialContentUpdates.maybeCheck(h) }
    fun configuration(c:Configuration) {
        h.adaptiveMeasuredWidthPx=0;h.adaptiveMeasuredHeightPx=0;h.adaptiveAwaitingMetrics=true
        val density=h.resources.displayMetrics.density;h.adaptiveConfigWidthPx=Math.round(c.screenWidthDp*density);h.adaptiveConfigHeightPx=Math.round(c.screenHeightDp*density)
        h.clearPrivateOverlays()
        if(h.data!=null && (h.data.drawActive && !h.data.manualDraw || h.screen=="private")) { reflowScene();return }
        queueReflow()
    }
    fun observe(width:Int,height:Int,previousWidth:Int,previousHeight:Int) {
        if(width<=0 || height<=0) return
        var ime=Build.VERSION.SDK_INT>=30 && h.navigationHost?.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true
        if(!ime && Build.VERSION.SDK_INT<30 && h.currentFocus is EditText && width==previousWidth) {
            val stable=if(h.adaptiveMeasuredHeightPx>0) h.adaptiveMeasuredHeightPx else h.adaptiveConfigHeightPx;ime=stable>0 && height<stable-dp(80)
        }
        val widthChange=width!=h.adaptiveMeasuredWidthPx;val heightChange=!ime && height!=h.adaptiveMeasuredHeightPx
        if(!widthChange && !heightChange && !h.adaptiveAwaitingMetrics) return
        h.adaptiveAwaitingMetrics=false;h.adaptiveMeasuredWidthPx=width;if(!ime) h.adaptiveMeasuredHeightPx=height
        if(h.adaptiveWindowHinge!=null) refreshHinge()
        if(ime && !widthChange) return
        if(AdaptiveWindow.of(h).topology()!=h.adaptiveRenderedTopology) queueReflow()
    }
    fun updateHinge(bounds:Rect?) {
        val next=bounds?.let { Rect(it) };if(next==h.adaptiveSeparatingHinge) return
        h.adaptiveSeparatingHinge=next;queueReflow()
    }
    fun receiveHinge(bounds:Rect?) { h.adaptiveWindowHinge=bounds?.let { Rect(it) };refreshHinge() }
    fun refreshHinge() {
        val local=h.adaptiveWindowHinge?.let { Rect(it) }
        if(local!=null && h.navigationHost!=null) { val offset=IntArray(2);h.navigationHost?.getLocationInWindow(offset);local.offset(-offset[0],-offset[1]) }
        updateHinge(local)
    }
    fun queueReflow() { val host=h.navigationHost ?: return;h.adaptiveRefreshQueued=true;host.removeCallbacks(reflow);host.postDelayed(reflow,115) }
    fun reflowScene() {
        val d=h.data ?: return
        val onboarding=if(h.screen=="home" && h.activePage?.caption=="Make Nocturne yours") h.activePage else null
        if(h.screen=="home") { if(h.currentHomeTab==4) h.settingsHub?.remember();AdaptiveCataloguePane.beginReflow(h);ScriptTools.dismissWindowsForNavigation(h) }
        h.homeLayers.clear();h.clearBackLayers();h.clearPrivateOverlays()
        if(d.drawActive) { if(d.manualDraw) { h.showBoard();h.manualSheet() } else h.showDrawHandover() }
        else if(h.screen=="board") h.restoreBoardAfterConfiguration()
        else if(d.covered || h.screen=="private") h.showCover()
        else { h.showHome();if(onboarding!=null) h.openBottom(onboarding.caption,onboarding.height,onboarding.fill) }
    }
    fun pause() {
        ContextHints.foreground(h,false);h.clearPrivateOverlays();h.townUi?.onPause()
        val d=h.data
        if(d!=null && !h.externalPending) {
            if(d.drawActive && !d.manualDraw) { d.drawRevealed=false;d.covered=true;d.save();if(h.screen=="draw") h.showDrawHandover() }
            else if(h.screen=="private" || d.privacyProtection && h.screen=="board" && (d.players.isNotEmpty() || d.drawActive && d.manualDraw)) { d.covered=true;d.save();h.showCover() }
        };h.refreshGameNotification(false)
    }
    fun stop() { h.hingeTracker?.stop();h.townUi?.onPause() }
    fun destroy() { h.navigationHost?.removeCallbacks(reflow);h.hingeTracker?.stop();h.clearPrivateOverlays();h.townUi?.close() }
    fun permission(request:Int,results:IntArray) {
        if(request==NOTIFICATION_PERMISSION) { h.lastGameNotification=0;h.refreshGameNotification(false);return }
        h.townUi?.permissionResult(request,results)
    }
}
