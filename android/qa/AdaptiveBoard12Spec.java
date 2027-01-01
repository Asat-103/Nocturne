package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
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
public class AdaptiveBoard12Spec {
    private void layout(MainActivity a){
        View v=a.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        for(int n=0;n<3;n++){
            v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            v.layout(0,0,w,h);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        }
    }
    private Rect bounds(View v){
        int[] p=new int[2];v.getLocationOnScreen(p);
        return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());
    }
    private void snap(MainActivity a,String name)throws Exception{
        String out=System.getProperty("probe.output");if(out==null)return;
        File folder=new File(out);folder.mkdirs();View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(folder,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    private MainActivity start(){
        for(String prefs:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            RuntimeEnvironment.getApplication().getSharedPreferences(prefs,0).edit().clear().commit();
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
        List<String> roles=List.of("chef","imp","empath","washerwoman","monk","spy","mayor");
        for(int i=0;i<roles.size();i++)a.data.players.add(new GrimoireData.Player("Guest "+(i+1),roles.get(i),roles.get(i),false));
        a.data.save();a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    private void enter(MainActivity a){
        View launch=a.root.findViewWithTag("route-8");Assert.assertNotNull(launch);Rect before=bounds(launch);
        launch.performClick();layout(a);View exit=a.root.findViewWithTag("dock-home");Assert.assertNotNull(exit);
        Assert.assertTrue("round trip: "+before+" -> "+bounds(exit),bounds(exit).contains(before.centerX(),before.centerY()));
    }
    @Test @Config(qualifiers="w960dp-h600dp-mdpi") public void landscapeSmallTablet()throws Exception{
        MainActivity a=start();enter(a);snap(a,"adaptive-board12-960x600");
        View pane=a.root.findViewWithTag("grim-inspector-body");Assert.assertNotNull(pane);
        Assert.assertTrue("board primary",a.board.getWidth()>pane.getWidth()*1.55);
        Assert.assertTrue(bounds(a.board).right<=bounds(pane).left);
        View publicSeat=a.root.findViewWithTag("grim-roster-1");Assert.assertNotNull(publicSeat);
        Assert.assertFalse(publicSeat.getContentDescription().toString().toLowerCase().contains("imp"));
        View eye=a.root.findViewWithTag("grim-roster-toggle");Assert.assertNotNull(eye);eye.performClick();layout(a);
        Assert.assertTrue(a.root.findViewWithTag("grim-roster-1").getContentDescription().toString().toLowerCase().contains("imp"));
        eye.performClick();layout(a);Assert.assertFalse(a.root.findViewWithTag("grim-roster-1").getContentDescription().toString().toLowerCase().contains("imp"));
        a.root.findViewWithTag("grim-roster-1").performClick();layout(a);Assert.assertNotNull(a.root.findViewWithTag("grim-context-panel"));snap(a,"adaptive-board12-960x600-player");
        a.launchPullFolder("Cover");layout(a);Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        Assert.assertNotNull(a.root.findViewWithTag("grim-context-panel"));a.closeSheet();layout(a);
        a.toggleCoverDrawer(false);layout(a);Assert.assertEquals(View.VISIBLE,a.board.getVisibility());a.finish();
    }
    @Test @Config(qualifiers="w840dp-h1200dp-mdpi") public void portraitTablet()throws Exception{
        MainActivity a=start();enter(a);snap(a,"adaptive-board12-840x1200");
        View pane=a.root.findViewWithTag("grim-inspector-body");Assert.assertNotNull(pane);
        Assert.assertTrue(bounds(a.board).right<bounds(pane).left);
        Assert.assertTrue("portrait fixed-width adjacent board",a.board.getWidth()>=a.root.getWidth()*.84f);
        Assert.assertTrue("portrait inspector needs useful reading width",pane.getWidth()>=290&&pane.getWidth()<=380);
        a.root.findViewWithTag("grim-panel-Night").performClick();layout(a);snap(a,"adaptive-board12-840x1200-night");a.finish();
    }
    @Test @Config(qualifiers="w1280dp-h800dp-mdpi") public void landscapeLargeTablet()throws Exception{
        MainActivity a=start();enter(a);snap(a,"adaptive-board12-1280x800");
        View pane=a.root.findViewWithTag("grim-inspector-body");Assert.assertNotNull(pane);
        Assert.assertTrue("primary board",a.board.getWidth()>pane.getWidth()*1.65);
        Assert.assertTrue("inspector legible width",pane.getWidth()>=370);
        a.finish();
    }
    @Test @Config(qualifiers="w411dp-h820dp-mdpi") public void compactPhone()throws Exception{
        MainActivity a=start();enter(a);snap(a,"adaptive-board12-411x820");
        Assert.assertFalse(a.adaptiveGrim());a.openPlayer(0);layout(a);snap(a,"adaptive-board12-411x820-player");a.finish();
    }
    @Test @Config(qualifiers="w1000dp-h800dp-mdpi") public void verticalSeparatingHinge()throws Exception{
        MainActivity a=start();a.adaptiveSeparatingHinge=new Rect(490,0,510,800);a.showHome();layout(a);enter(a);
        View pane=a.root.findViewWithTag("grim-inspector-body");Assert.assertNotNull(pane);
        Assert.assertTrue("separating fold: "+bounds(a.board)+" "+bounds(pane),bounds(a.board).right<=490&&bounds(pane).left>=510);
        snap(a,"adaptive-board12-book-fold");a.finish();
    }
    @Test @Config(qualifiers="w840dp-h1200dp-mdpi") public void horizontalSeparatingHinge()throws Exception{
        MainActivity a=start();a.adaptiveSeparatingHinge=new Rect(0,600,840,620);a.showHome();layout(a);a.showBoard();layout(a);
        View pane=a.root.findViewWithTag("grim-inspector-body");Assert.assertNotNull(pane);
        Assert.assertTrue("separating horizontal fold: "+bounds(a.board)+" "+bounds(pane),bounds(a.board).bottom<=600&&bounds(pane).top>=620);
        snap(a,"adaptive-board12-tabletop-fold");a.finish();
    }
}
