package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h700dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ArrangementInteraction11Spec {
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
    private MainActivity start(){
        for(String p:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_interactions"))
            RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();
        new GrimoireData(RuntimeEnvironment.getApplication());
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.resetGame();a.data.reduceMotion=true;
        for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor","undertaker","slayer","ravenkeeper","baron"))
            a.data.players.add(new GrimoireData.Player(id,id,id,false));
        a.showBoard();surface(a);return a;
    }
    private View surface(MainActivity a){
        Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle();return v;
    }
    private View desc(View v,String key){
        if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(key))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=desc(g.getChildAt(i),key);if(child!=null)return child;}return null;
    }
    private void tap(View v){Assert.assertNotNull(v);Assert.assertTrue(v.performClick());idle();}
    private void draw(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));b.recycle();}
    private void gesture(View v,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(10,20,action,x,y,0);
        try{Assert.assertTrue(v.dispatchTouchEvent(e));}finally{e.recycle();}
    }
    @Test public void rotateStretchAndReset(){
        MainActivity a=start();a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor"));root=surface(a);
        View preview=desc(root,"Visual arrangement editor");Assert.assertNotNull(preview);Assert.assertTrue(preview.getHeight()>=a.dp(280));draw(preview);
        View back=desc(root,"Move first seat back");Assert.assertNotNull(back);Assert.assertTrue(((TextView)back).getText().toString().contains("\uFFFC"));tap(back);root=surface(a);Assert.assertEquals(10,a.data.arrangeFirst);
        tap(desc(root,"Move first seat forward"));root=surface(a);Assert.assertEquals(0,a.data.arrangeFirst);
        preview=desc(root,"Visual arrangement editor");draw(preview);
        float x=preview.getWidth()/2f,y=preview.getHeight()/2f;
        MotionEvent scrollStart=MotionEvent.obtain(10,20,MotionEvent.ACTION_DOWN,x,y,0);
        try{Assert.assertFalse("Normal scroll touch does not own arrangement gesture",preview.dispatchTouchEvent(scrollStart));}finally{scrollStart.recycle();}
        Assert.assertEquals(0,a.data.arrangeFirst);
        float pad=a.dp(21),factor=Math.min((preview.getWidth()-2*pad)/a.board.getWidth(),(preview.getHeight()-2*pad)/a.board.getHeight());
        float rx=x-(a.board.getWidth()*factor/2f-a.dp(9))*a.data.arrangeStretchX/100f;
        float ry=y-(a.board.getHeight()*factor/2f-a.dp(9))*a.data.arrangeStretchY/100f;
        gesture(preview,MotionEvent.ACTION_DOWN,rx,ry);
        gesture(preview,MotionEvent.ACTION_MOVE,x+preview.getWidth()/3f,y);
        gesture(preview,MotionEvent.ACTION_UP,x+preview.getWidth()/3f,y);surface(a);
        Assert.assertTrue(a.data.arrangeFirst>0);
        Assert.assertTrue(a.data.canUndoBoard());
    }
    private View text(View v,String label){
        if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(label))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=text(g.getChildAt(i),label);if(child!=null)return child;}return null;
    }
    @Test public void repeatedEditsAndSheetClosingNeverCrash(){
        MainActivity a=start();a.data.uiScale=125;
        for(int round=0;round<3;round++){
            a.moreMenu();View root=surface(a);
            tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor")); root=surface(a);
            for(String method:List.of("Arrange horseshoe","Arrange columns","Arrange circle")){
                tap(desc(root,method));root=surface(a);
                View preview=desc(root,"Visual arrangement editor");
                Assert.assertNotNull(preview);Assert.assertTrue(preview.getHeight()>=a.dp(280));draw(preview);
                tap(desc(root,"Move first seat back"));
                tap(desc(root,"Move first seat forward"));
                root=surface(a);preview=desc(root,"Visual arrangement editor");draw(preview);
                // Hit the bottom-right grip on this specific mounted board, then
                // drag both axes repeatedly before releasing or leaving the sheet.
                float pad=a.dp(21),pw=preview.getWidth(),ph=preview.getHeight();
                float factor=Math.min((pw-2*pad)/a.board.getWidth(),(ph-2*pad)/a.board.getHeight());
                float gripX=pw/2f+(a.board.getWidth()*factor/2f-a.dp(9))*a.data.arrangeStretchX/100f;
                float gripY=ph/2f+(a.board.getHeight()*factor/2f-a.dp(9))*a.data.arrangeStretchY/100f;
                gesture(preview,MotionEvent.ACTION_DOWN,gripX,gripY);
                gesture(preview,MotionEvent.ACTION_MOVE,gripX-a.dp(12),gripY-a.dp(18));
                gesture(preview,MotionEvent.ACTION_MOVE,gripX-a.dp(21),gripY-a.dp(27));
                gesture(preview,MotionEvent.ACTION_UP,gripX-a.dp(21),gripY-a.dp(27));
                Assert.assertTrue("Grip changes width",a.data.arrangeStretchX<100);Assert.assertTrue("Grip changes height",a.data.arrangeStretchY<100);
                root=surface(a);
                SeekBar spacing=(SeekBar)desc(root,"Seat spacing, 70");
                Assert.assertNotNull(spacing);
                gesture(spacing,MotionEvent.ACTION_DOWN,spacing.getWidth()*.75f,spacing.getHeight()/2f);
                gesture(spacing,MotionEvent.ACTION_MOVE,spacing.getWidth()*.25f,spacing.getHeight()/2f);
                gesture(spacing,MotionEvent.ACTION_UP,spacing.getWidth()*.25f,spacing.getHeight()/2f);
                root=surface(a);tap(text(root,"Reset"));root=surface(a);
                Assert.assertEquals(100,a.data.arrangeStretchX);Assert.assertEquals(100,a.data.arrangeStretchY);
                Assert.assertEquals(100,a.data.arrangeSpacing);Assert.assertEquals(0,a.data.arrangeFirst);
            }
            a.closeSheet();surface(a);
        }
        Assert.assertTrue(a.data.canUndoBoard());
    }
    @Test public void scalePeekRestoresOnReleaseAndCancel(){
        MainActivity a=start();a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);
        SeekBar slider=(SeekBar)root.findViewWithTag("grim-token-scale");Assert.assertNotNull(slider);
        View target=a.sheet!=null&&a.sheet.isShowing()?a.sheet.getWindow().getDecorView():a.dockSurface;
        Assert.assertNotNull(target);float before=target.getAlpha(); View label=root.findViewWithTag("grim-token-scale-label");Assert.assertNotNull(label);float labelBefore=label.getAlpha();
        float x=slider.getWidth()*.5f,y=slider.getHeight()*.5f;
        gesture(slider,MotionEvent.ACTION_DOWN,x,y);
        Assert.assertEquals("Slider stays opaque",1f,slider.getAlpha(),.01f); Assert.assertEquals("Parent remains opaque",before,target.getAlpha(),.01f);
        Assert.assertEquals("Non-slider header fades",0f,((View)label.getParent()).getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_MOVE,x+slider.getWidth()*.2f,y);
        gesture(slider,MotionEvent.ACTION_UP,x+slider.getWidth()*.2f,y);
        Assert.assertEquals(before,target.getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_DOWN,x,y);Assert.assertEquals(0f,((View)label.getParent()).getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_CANCEL,x,y);Assert.assertEquals(before,target.getAlpha(),.01f);Assert.assertEquals(1f,((View)label.getParent()).getAlpha(),.01f);Assert.assertEquals(labelBefore,label.getAlpha(),.01f);
        a.closeSheet();
    }
    @Test public void interactionDefaultsAndRotationSlider(){
        MainActivity a=start();
        Assert.assertFalse(InteractionPreferences.arrangeExpanded(a));
        Assert.assertEquals(ViewConfiguration.getDoubleTapTimeout(),InteractionPreferences.doubleTapTimeout(a));
        InteractionPreferences.setDoubleTapOverride(a,900);Assert.assertEquals(900,InteractionPreferences.doubleTapTimeout(a));
        InteractionPreferences.setDoubleTapOverride(a,0);Assert.assertEquals(ViewConfiguration.getDoubleTapTimeout(),InteractionPreferences.doubleTapTimeout(a));
        a.moreMenu();View root=surface(a);
        View detail=root.findViewWithTag("grim-more-arrangement-content");Assert.assertNotNull(detail);Assert.assertEquals(View.GONE,detail.getVisibility());
        tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor"));root=surface(a);
        SeekBar rotation=root.findViewWithTag("grim-seat-rotation");Assert.assertNotNull(rotation);Assert.assertEquals(10,rotation.getMax());
        SeekBar.OnSeekBarChangeListener listener=Shadows.shadowOf(rotation).getOnSeekBarChangeListener();
        listener.onStartTrackingTouch(rotation);listener.onProgressChanged(rotation,4,true);listener.onStopTrackingTouch(rotation);
        Assert.assertEquals(4,a.data.arrangeFirst);Assert.assertFalse(a.isFinishing());
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"chef",List.of(),false));
        Assert.assertTrue(BluffScopeChooser.eligible(a.data,"chef",List.of(),true));
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"imp",List.of(),true));
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"chef",List.of("chef"),true));
        a.closeSheet();InteractionPreferences.setArrangeExpanded(a,true);a.moreMenu();root=surface(a);
        Assert.assertEquals(View.VISIBLE,root.findViewWithTag("grim-more-arrangement-content").getVisibility());
        a.closeSheet();
    }
}
