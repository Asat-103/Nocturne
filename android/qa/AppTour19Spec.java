package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Alpha20 contextual hints replace the Alpha19 scripted walkthrough. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AppTour19Spec {
    MainActivity a;
    org.robolectric.android.controller.ActivityController<MainActivity> controller;
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3600));}
    MainActivity launch(boolean prior){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
        if(prior)c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("known_install",true).putBoolean("intro_seen",true).commit();
        new GrimoireData(c); controller=Robolectric.buildActivity(MainActivity.class).setup();a=controller.get();
        a.data.reduceMotion=true;a.getWindow().getDecorView().dispatchWindowFocusChanged(true);layout(a.getWindow().getDecorView());return a;
    }
    View layout(View v){
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(a.sheet!=null&&v==a.sheet.getWindow().getDecorView()){
            WindowManager.LayoutParams p=a.sheet.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;
        }
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();if(v.findViewWithTag("nocturne-launch-wordmark")!=null){android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);v.draw(new android.graphics.Canvas(bitmap));bitmap.recycle();}idle();
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);return v;
    }
    View text(View v,String s){if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(s))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=text(g.getChildAt(i),s);if(result!=null)return result;}return null;}
    void click(View root,String label){View b=text(root,label);Assert.assertNotNull(label,b);Assert.assertTrue(b.performClick());idle();}
    View sheet(){Assert.assertNotNull(a.sheet);return layout(a.sheet.getWindow().getDecorView());}
    View home(){return layout(a.getWindow().getDecorView());}
    @Test public void noMandatoryTourAfterOnboarding(){
        launch(false);a.getSharedPreferences("nocturne_first_game_help",0).edit().clear().commit();FirstRunHelp.onLaunch(a,false);idle();
        Assert.assertNotNull(sheet().findViewWithTag("onboarding-step-0"));click(sheet(),"Next");click(sheet(),"Next");click(sheet(),"Done");
        Assert.assertNull("No forced walkthrough",a.sheet);Assert.assertTrue(a.data.players.isEmpty());
    }
    @Test public void anchorOnceAndReset(){
        launch(true);a.currentHomeTab=0;a.showHome();View root=home();
        // Some renderer builds leave the home deck below the fold. In that case use the actual card when it appears naturally after scroll.
        View card=root.findViewWithTag("context-hint-home_tiles");
        if(card==null){View edit=text(root,"Edit Tiles");Assert.assertNotNull("Home edit affordance exists",edit);edit.requestRectangleOnScreen(new Rect(0,0,edit.getWidth(),edit.getHeight()));root=home();card=root.findViewWithTag("context-hint-home_tiles");}
        Assert.assertNotNull("Anchored hint",card);Assert.assertEquals(1f,card.getAlpha(),.01f);
        View anchor=text(root,"Edit Tiles");Rect aRect=new Rect(),cRect=new Rect();anchor.getGlobalVisibleRect(aRect);card.getGlobalVisibleRect(cRect);Assert.assertFalse("Card must not cover its anchor",Rect.intersects(aRect,cRect));
        click(card,"Got It");Assert.assertNull(home().findViewWithTag("context-hint-home_tiles"));
        Assert.assertTrue(FirstRunHelp.prefs(a).getBoolean("context_seen_home_tiles",false));
        FirstRunHelp.setHintsEnabled(a,false);Assert.assertFalse(FirstRunHelp.hintsEnabled(a));FirstRunHelp.reset(a);Assert.assertTrue(FirstRunHelp.hintsEnabled(a));
        Assert.assertNotNull(home().findViewWithTag("context-hint-home_tiles"));
    }
    @Test public void backgroundAndPrivateNeverConsumeAnEncounter(){
        launch(true);a.currentHomeTab=0;a.showHome();home();
        controller.pause();FirstRunHelp.reset(a);Assert.assertNull(home().findViewWithTag("context-hint-home_tiles"));Assert.assertFalse(FirstRunHelp.prefs(a).getBoolean("context_seen_home_tiles",false));
        a.screen="private";controller.resume();home();Assert.assertFalse(FirstRunHelp.prefs(a).getBoolean("context_seen_home_tiles",false));
        a.screen="home";a.showHome();Assert.assertNotNull(home().findViewWithTag("context-hint-home_tiles"));
    }
    @Test public void characterHintMentionsAndAnchorsAlmanac(){
        launch(true);FirstRunHelp.reset(a);CharacterPanel.show(a,a.data.official.get("imp"));
        View root=sheet();View hint=root.findViewWithTag("context-hint-character_almanac");
        Assert.assertNotNull("Character reference cue",hint);Assert.assertNotNull(text(hint,"Read The Almanac"));
        View anchor=text(root,"Almanac");Assert.assertNotNull(anchor);Rect anchorRect=new Rect(),hintRect=new Rect();
        Assert.assertTrue(anchor.getGlobalVisibleRect(anchorRect));Assert.assertTrue(hint.getGlobalVisibleRect(hintRect));
        Assert.assertFalse(Rect.intersects(anchorRect,hintRect));
    }
    @Test public void pacingRequiresStableEncounterAndGlobalQuietPeriod(){
        Assert.assertFalse(ContextHints.ready(1000L,0L,1399L));
        Assert.assertTrue(ContextHints.ready(1000L,0L,1400L));
        Assert.assertFalse(ContextHints.ready(179999L,1000L,1600L));
        Assert.assertTrue(ContextHints.ready(181000L,1000L,1600L));
        Assert.assertTrue(ContextHints.ready(100L,1000L,1600L));
    }
    @Test public void labelCaseDoesNotMutateContent(){
        Assert.assertEquals("Confirm & Hide",UiLabels.display("Confirm & hide"));
        Assert.assertEquals("Open JSON File",UiLabels.display("Open JSON file"));
        Assert.assertEquals("find a new story",UiLabels.display("find a new story"));
        Assert.assertEquals("https://botcscripts.com",UiLabels.display("https://botcscripts.com"));
        launch(true);
        Assert.assertEquals("Edit Tiles",a.pill("Edit tiles",false,()->{}).getText().toString().replace("\uFFFC", "").replace("\u2009", "").trim());
        Assert.assertEquals("edit tiles",a.pillRaw("edit tiles",false,()->{}).getText().toString().replace("\uFFFC", "").replace("\u2009", "").trim());
    }
    @Test public void placementNeverCrossesAnchorOrSafePane(){
        Rect area=new Rect(12,12,400,760),anchor=new Rect(60,690,130,735);
        var p=ContextHints.position(anchor,area,300,160,4);Assert.assertNotNull(p);Rect b=p.getBounds();Assert.assertTrue(area.contains(b));Assert.assertFalse(Rect.intersects(anchor,b));
        Rect pane=new Rect(420,12,950,580),anchor2=new Rect(430,250,500,300);var p2=ContextHints.position(anchor2,pane,330,170,4);Assert.assertNotNull(p2);Assert.assertTrue(pane.contains(p2.getBounds()));Assert.assertFalse(Rect.intersects(anchor2,p2.getBounds()));
        Assert.assertNull(ContextHints.position(anchor,new Rect(0,0,180,120),300,160,4));
    }
    @After public void finish(){if(a!=null)a.finish();}
}
