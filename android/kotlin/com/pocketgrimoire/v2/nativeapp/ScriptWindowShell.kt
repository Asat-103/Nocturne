package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedDispatcher
import java.util.Collections
import java.util.WeakHashMap
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dp
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shortLandscape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.t
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.placeIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.column
import com.pocketgrimoire.v2.nativeapp.ScriptTools.row
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dragHandle
import com.pocketgrimoire.v2.nativeapp.ScriptTools.Window
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detail

/** Shared native full-screen/compact/inline catalogue window lifecycle.
 * Retains actual caller-owned body, sticky headers and contextual footer views.
 */
internal object ScriptWindows {
    private val windows=Collections.newSetFromMap(WeakHashMap<ScriptWindowShell,Boolean>())
    fun register(shell:ScriptWindowShell){windows.add(shell)}
    @JvmStatic fun dismissForNavigation(a:Activity){
        for(shell in ArrayList(windows))if(shell.activity===a&&shell.dialog?.isShowing==true)shell.dialog.dismiss()
    }
    @JvmStatic fun transparent(w:android.view.Window?){
        if(w==null)return
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));w.decorView.setBackgroundColor(Color.TRANSPARENT)
        w.setFormat(PixelFormat.TRANSLUCENT);w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(0f);w.setWindowAnimations(0)
    }
    @JvmStatic fun bindGesture(a:Activity,d:Dialog,panel:View,handle:View,registerBack:Boolean){
        if(registerBack&&a is MainActivity)d.window?.let{a.registerBack(it,{panel},{false},d::dismiss)}
        handle.contentDescription="Swipe down to dismiss";handle.isFocusable=true;handle.setOnClickListener{d.dismiss()}
        var y=0f
        handle.setOnTouchListener{v,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{y=e.rawY;v.parent.requestDisallowInterceptTouchEvent(true);panel.animate().cancel();panel.alpha=1f}
                MotionEvent.ACTION_MOVE->panel.translationY=Math.max(0f,e.rawY-y)
                MotionEvent.ACTION_UP->{
                    v.parent.requestDisallowInterceptTouchEvent(false)
                    if(e.rawY-y>dp(a,90f)){
                        if(a is MainActivity&&a.data.reduceMotion)d.dismiss()
                        else panel.animate().translationY(panel.height.toFloat()).setDuration(160).withEndAction(d::dismiss).start()
                    }else{
                        panel.animate().translationY(0f).setDuration(if(a is MainActivity&&a.data.reduceMotion)0 else 150).start()
                        if(Math.abs(e.rawY-y)<dp(a,6f))v.performClick()
                    }
                }
                MotionEvent.ACTION_CANCEL->{v.parent.requestDisallowInterceptTouchEvent(false);panel.animate().translationY(0f).alpha(1f).setDuration(if(a is MainActivity&&a.data.reduceMotion)0 else 150).start()}
            }
            true
        }
    }
}
internal class ScriptWindowShell(
    @JvmField val activity:Activity,
    heading:String,
    sheet:Boolean,
    maxSheetDp:Int,
    @JvmField val adaptivePane:AdaptiveCataloguePane?,
    paneKey:String?
){
    @JvmField val dialog:Dialog?
    @JvmField val rootLayout:LinearLayout
    @JvmField val headerLayout:LinearLayout
    @JvmField val bodyLayout:LinearLayout
    @JvmField val scrollView:ScrollView
    @JvmField val titleView:TextView
    private var inlineDismiss:Runnable?=null

    init{
        val a=activity;val pane=adaptivePane
        rootLayout=column(a);headerLayout=row(a);scrollView=PanelScrollbars.create(a);scrollView.isFillViewport=true;bodyLayout=column(a)
        if(pane!=null&&a is MainActivity){
            dialog=null
            rootLayout.background=a.bg(MainActivity.SURFACE,0,16f)
            headerLayout.setPadding(dp(a,12f),dp(a,3f),dp(a,8f),dp(a,3f));headerLayout.background=shape(a,MainActivity.SURFACE,0,0)
            titleView=t(a,heading,18,MainActivity.GOLD,true);titleView.typeface=AppTypography.secondary(a,a.data.secondaryFont);titleView.maxLines=2
            headerLayout.addView(titleView,LinearLayout.LayoutParams(0,-2,1f));placeIcon(headerLayout,iconAction(a,"x","Close detail",pane::clear));rootLayout.addView(headerLayout)
            bodyLayout.setPadding(dp(a,12f),dp(a,4f),dp(a,12f),dp(a,10f));scrollView.addView(bodyLayout);rootLayout.addView(scrollView,LinearLayout.LayoutParams(-1,0,1f))
            pane.attach(paneKey ?: "",rootLayout){inlineDismiss?.run()}
        }else{
            val d=Dialog(a,android.R.style.Theme_Material_NoActionBar);dialog=d
            rootLayout.background=if(a is MainActivity)a.gradFelt()else ColorDrawable(MainActivity.BG)
            val handle=dragHandle(a)
            if(sheet)rootLayout.addView(handle,LinearLayout.LayoutParams(dp(a,64f),if(shortLandscape(a))Math.round(12*a.resources.displayMetrics.density)else dp(a,24f)).apply{gravity=Gravity.CENTER_HORIZONTAL})
            headerLayout.setPadding(dp(a,14f),if(shortLandscape(a))0 else dp(a,3f),dp(a,14f),if(shortLandscape(a))0 else dp(a,9f));headerLayout.background=shape(a,MainActivity.SURFACE,0,0)
            val text=column(a)
            titleView=t(a,heading,24,MainActivity.GOLD,true);if(a is MainActivity)titleView.typeface=AppTypography.secondary(a,a.data.secondaryFont);titleView.setPadding(0,dp(a,3f),0,0);text.addView(titleView)
            headerLayout.addView(text,LinearLayout.LayoutParams(0,-2,1f));placeIcon(headerLayout,iconAction(a,"x","Close",d::dismiss));rootLayout.addView(headerLayout)
            bodyLayout.setPadding(dp(a,16f),if(shortLandscape(a))dp(a,3f)else dp(a,14f),dp(a,16f),dp(a,22f));scrollView.addView(bodyLayout);rootLayout.addView(scrollView,LinearLayout.LayoutParams(-1,0,1f))
            d.setContentView(rootLayout);ScriptWindows.transparent(d.window);d.show();ScriptWindows.register(this)
            val w=d.window
            if(w!=null){
                ScriptWindows.transparent(w)
                w.setLayout(-1,if(sheet)Math.min(dp(a,maxSheetDp.toFloat()),(a.resources.displayMetrics.heightPixels*.76f).toInt())else -1)
                if(sheet)w.setGravity(Gravity.BOTTOM)
                w.statusBarColor=MainActivity.BG;w.navigationBarColor=MainActivity.BG;w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                if(a is MainActivity&&AdaptiveWindow.of(a).widthDp>=600){
                    a.positionAdaptiveDialog(d,if(sheet)Math.min(dp(a,maxSheetDp.toFloat()),(AdaptiveWindow.of(a).heightPx*.76f).toInt())else AdaptiveWindow.of(a).heightPx)
                    AdaptiveCataloguePane.hint(bodyLayout,a.adaptiveDialogWidthPx()-dp(a,32f))
                }
            }
            if(sheet)ScriptWindows.bindGesture(a,d,rootLayout,handle,Build.VERSION.SDK_INT<34)
            else if(Build.VERSION.SDK_INT<34&&a is MainActivity&&w!=null)a.registerBack(w,{rootLayout},{false},d::dismiss)
            if(Build.VERSION.SDK_INT>=34&&w!=null){
                val cb=object:OnBackAnimationCallback{
                    private var direction=1
                    override fun onBackStarted(e:BackEvent){direction=if(e.swipeEdge==BackEvent.EDGE_RIGHT)-1 else 1;rootLayout.animate().cancel();rootLayout.translationX=0f;rootLayout.translationY=0f;rootLayout.alpha=1f;ScriptWindows.transparent(w)}
                    override fun onBackProgressed(e:BackEvent){
                        if(a !is MainActivity||!a.data.reduceMotion){if(sheet)rootLayout.translationY=rootLayout.height*e.progress;else rootLayout.translationX=direction*rootLayout.width*e.progress}
                    }
                    override fun onBackCancelled(){rootLayout.animate().translationX(0f).translationY(0f).setDuration(if(a is MainActivity&&a.data.reduceMotion)0 else 160).start()}
                    override fun onBackInvoked(){
                        if(a is MainActivity&&a.data.reduceMotion)d.dismiss()
                        else{val animator=rootLayout.animate();if(sheet)animator.translationY(rootLayout.height.toFloat())else animator.translationX((direction*rootLayout.width).toFloat());animator.setDuration(150).withEndAction(d::dismiss).start()}
                    }
                }
                rootLayout.tag=cb;w.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY,cb)
            }
            if(a is MainActivity&&!a.data.reduceMotion){
                if(sheet){rootLayout.translationY=Math.min(dp(a,maxSheetDp.toFloat()),(a.resources.displayMetrics.heightPixels*.76f).toInt()).toFloat();rootLayout.animate().translationY(0f).setDuration(230).setInterpolator(DecelerateInterpolator()).start()}
                else{rootLayout.translationX=a.resources.displayMetrics.widthPixels.toFloat();rootLayout.animate().translationX(0f).setDuration(190).setInterpolator(DecelerateInterpolator()).start()}
            }
        }
    }
    fun showing():Boolean=adaptivePane?.let{rootLayout.isAttachedToWindow&&it.contains(rootLayout)}?: (dialog?.isShowing==true)
    fun dismiss(){if(adaptivePane==null)dialog?.dismiss()else adaptivePane.clear()}
    fun onDismiss(action:Runnable){if(adaptivePane==null)dialog?.setOnDismissListener{action.run()}else inlineDismiss=action}
}
