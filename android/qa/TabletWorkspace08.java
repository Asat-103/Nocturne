package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TabletWorkspace08 {
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
    private void layout(MainActivity a){
        View v=a.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        for(int i=0;i<2;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();}
    }
    private void snap(MainActivity a,String name)throws Exception{String out=System.getProperty("probe.output");if(out==null)return;File folder=new File(out);folder.mkdirs();View v=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(folder,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
    private Rect onScreen(View v){int[] p=new int[2];v.getLocationOnScreen(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
    private MainActivity start(){
        for(String prefs:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))RuntimeEnvironment.getApplication().getSharedPreferences(prefs,0).edit().clear().commit();
        new GrimoireData(RuntimeEnvironment.getApplication());
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
        for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))a.data.players.add(new GrimoireData.Player(id,id,id,false));
        a.data.save();a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    private void roundTrip(MainActivity a){
        View launch=a.root.findViewWithTag("route-8");Assert.assertNotNull(launch);
        Rect before=onScreen(launch);launch.performClick();layout(a);
        View exit=a.root.findViewWithTag("dock-home");Assert.assertNotNull(exit);Rect after=onScreen(exit);
        Assert.assertTrue("same location before="+before+" after="+after,after.contains(before.centerX(),before.centerY()));
        exit.performClick();layout(a);Assert.assertEquals("home",a.screen);
        launch=a.root.findViewWithTag("route-8");Assert.assertNotNull(launch);launch.performClick();layout(a);
    }
    private void coverAndPanels(MainActivity a){
        // This is the actual visible pull-tab action while a private panel is open.
        a.openPlayer(0);layout(a);View details=a.root.findViewWithTag("grim-context-panel");Assert.assertNotNull(details);Assert.assertTrue(details.isShown());
        a.launchPullFolder("Cover");layout(a);
        Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        Assert.assertTrue("manual panel remains visible",details.isShown());
        Assert.assertNull(a.root.findViewWithTag("grim-tablet-privacy-cover"));
        a.closeSheet();layout(a);Assert.assertNotNull(a.root.findViewWithTag("grim-panel-Night"));
        a.root.findViewWithTag("grim-panel-Night").performClick();layout(a);
        View night=a.root.findViewWithTag("Night");Assert.assertNotNull(night);Assert.assertTrue(night.isShown());
        a.root.findViewWithTag("grim-panel-Night").performClick();layout(a);Assert.assertFalse(night.isShown());
        a.root.findViewWithTag("grim-panel-Notes").performClick();layout(a);
        View notes=a.root.findViewWithTag("storyteller-note-editor");Assert.assertNotNull(notes);Assert.assertTrue(notes.isShown());a.openNotes();
        a.toggleCoverDrawer(false);layout(a);Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
    }
    @Test @Config(qualifiers="w760dp-h1120dp-mdpi") public void portraitTabletUsesOneWideInspector()throws Exception{
        MainActivity a=start();roundTrip(a);
        View panel=a.root.findViewWithTag("grim-inspector-body");
        Assert.assertNotNull(panel);Assert.assertTrue(a.adaptiveGrim());Assert.assertNull(a.root.findViewWithTag("grim-inspector-aux"));
        Assert.assertTrue("narrow stable reading pane",panel.getWidth()>=290&&panel.getWidth()<=380);
        Assert.assertTrue("usable panel height "+panel.getHeight(),panel.getHeight()>=340);
        Assert.assertTrue("board precedes inspector",onScreen(a.board).right<onScreen(panel).left);
        GrimFocusWorkspace focus=(GrimFocusWorkspace)a.root.findViewWithTag("grim-expanded-workspace");int initial=panel.getWidth();focus.focusInspector(true,false);layout(a);Assert.assertTrue("sliding inspector",focus.getScrollX()>0);Assert.assertEquals(initial,panel.getWidth());focus.focusInspector(false,false);layout(a);
        a.openPlayer(0);layout(a);snap(a,"alpha08-tablet-portrait-player");a.closeSheet();a.root.findViewWithTag("grim-panel-Night").performClick();layout(a);snap(a,"alpha08-tablet-portrait-night");a.root.findViewWithTag("grim-panel-Night").performClick();
        coverAndPanels(a);a.finish();
    }
    @Test @Config(qualifiers="w1280dp-h800dp-mdpi") public void landscapeTabletFullHeightInspectorAndRailRoundTrip()throws Exception{
        MainActivity a=start();roundTrip(a);View panel=a.root.findViewWithTag("grim-inspector-body");
        Assert.assertNotNull(panel);Assert.assertTrue(panel.getHeight()>a.root.getHeight()*.73f);
        Assert.assertTrue(panel.getWidth()>=400);
        Assert.assertTrue(onScreen(a.board).right<onScreen(panel).left);
        a.openPlayer(0);layout(a);snap(a,"alpha08-tablet-landscape-player");a.launchPullFolder("Cover");layout(a);snap(a,"alpha08-tablet-landscape-covered");a.toggleCoverDrawer(false);a.closeSheet();
        coverAndPanels(a);a.finish();
    }
    @Test @Config(qualifiers="w600dp-h960dp-mdpi") public void smallPortraitTabletAlsoHasRealInspector(){
        MainActivity a=start();roundTrip(a);View panel=a.root.findViewWithTag("grim-inspector-body");
        Assert.assertNotNull(panel);Assert.assertTrue(panel.getWidth()>=280);Assert.assertTrue(panel.getHeight()>=300);a.finish();
    }
    @Test @Config(qualifiers="w720dp-h390dp-mdpi") public void compactLandscapeRailRoundTrip(){
        MainActivity a=start();roundTrip(a);Assert.assertFalse(a.adaptiveGrim());a.finish();
    }
}
