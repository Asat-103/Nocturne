package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AdaptiveHome12Spec {
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
        v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return v;
    }
    void snap(MainActivity a,String name)throws Exception{
        View v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File folder=new File(System.getProperty("probe.output"));folder.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(folder,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }
    Rect bounds(View v){int[] xy=new int[2];v.getLocationOnScreen(xy);return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());}
    View tagged(View root,String name){View v=root.findViewWithTag(name);Assert.assertNotNull(name,v);return v;}
    void checkTiles(MainActivity a,View root){
        HomeScriptGrid grid=(HomeScriptGrid)tagged(root,"home-script-grid");
        Assert.assertTrue(grid.columns>=2&&grid.columns<=5);
        for(int i=0;i<grid.getChildCount();i++){View child=grid.getChildAt(i);Rect rect=bounds(child);Assert.assertTrue("positive tile target",child.getWidth()>=a.dp(48)&&child.getHeight()>=a.dp(48));Assert.assertTrue("tile inside grid",bounds(grid).contains(rect));}
        Assert.assertTrue(grid.order.contains("@manage"));
    }
    @Test public void smallLandscapeGroupedStationAndLibrary()throws Exception{
        MainActivity a=launch();View v=layout(a);
        View brand=tagged(v,"adaptive-home-brand"),actions=tagged(v,"adaptive-home-game-actions"),station=tagged(v,"adaptive-home-station"),library=tagged(v,"adaptive-home-library");
        Assert.assertTrue("brand and game controls remain grouped",bounds(actions).top-bounds(brand).bottom<=a.dp(20));
        Assert.assertTrue("library is primary content",library.getWidth()>station.getWidth());
        Assert.assertTrue("no horizontal overlap",bounds(library).left>=bounds(station).right);
        checkTiles(a,v);Assert.assertEquals(4,((HomeScriptGrid)tagged(v,"home-script-grid")).columns);snap(a,"alpha12-home-landscape");
        View rail=tagged(v,"home-nav-tabs"),home=tagged(rail,"route-0"),grim=tagged(rail,"route-8");
        Assert.assertTrue(home.getWidth()>=a.dp(48)&&home.getHeight()>=a.dp(48));Assert.assertTrue(grim.getHeight()>=a.dp(48));
        Assert.assertTrue(bounds(home).top<bounds(grim).top);
    }
    @Test @Config(qualifiers="w800dp-h1200dp-port-xhdpi") public void tabletPortraitUsesOneCenteredLibrary()throws Exception{
        MainActivity a=launch();View v=layout(a);tagged(v,"portrait-home-workspace");View lib=tagged(v,"portrait-home-script-library");
        Assert.assertTrue(lib.getWidth()>=a.dp(550));checkTiles(a,v);HomeScriptGrid grid=(HomeScriptGrid)tagged(v,"home-script-grid");Assert.assertEquals(2,grid.columns);Assert.assertTrue(Math.abs(grid.getChildAt(0).getWidth()-grid.getChildAt(0).getHeight())<=a.dp(20));snap(a,"alpha12-home-tablet-portrait");
    }
    @Test @Config(qualifiers="w411dp-h820dp-port-hdpi") public void compactPhoneKeepsThreeColumns()throws Exception{
        MainActivity a=launch();View v=layout(a);Assert.assertNull(v.findViewWithTag("adaptive-home-workspace"));Assert.assertNull(v.findViewWithTag("portrait-home-workspace"));
        HomeScriptGrid grid=(HomeScriptGrid)tagged(v,"home-script-grid");Assert.assertEquals(3,grid.columns);checkTiles(a,v);snap(a,"alpha12-home-phone");
    }
    @Test @Config(qualifiers="w840dp-h720dp-land-xhdpi") public void bookFoldKeepsTwoIndependentRegions()throws Exception{
        MainActivity a=launch();int x=Math.round(410*a.getResources().getDisplayMetrics().density),gap=Math.round(20*a.getResources().getDisplayMetrics().density);
        a.adaptiveSeparatingHinge=new Rect(x,0,x+gap,Math.round(720*a.getResources().getDisplayMetrics().density));a.showHome();View v=layout(a);
        View station=tagged(v,"adaptive-home-station"),lib=tagged(v,"adaptive-home-library");Assert.assertTrue(bounds(station).right<=bounds(lib).left);checkTiles(a,v);Assert.assertEquals(2,((HomeScriptGrid)tagged(v,"home-script-grid")).columns);snap(a,"alpha12-home-book-fold");
    }
}
