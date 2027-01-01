package com.pocketgrimoire.v2.nativeapp;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Window fitting, resize while retaining user data/nav, and representative
 * native large-screen smoke matrix, not screenshots synthesized outside Android. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AdaptiveViewport12Spec {
  void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
  MainActivity start(boolean largeFont){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);
    c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.data.homebrewDiscovery=false;a.data.townsEnabled=true;a.data.resetGame();
    a.data.uiScale=largeFont?125:100;
    if(largeFont){a.data.theme="light";a.data.backgroundPalette="sepia";a.applyTheme();}
    for(String id:Arrays.asList("chef","imp","empath","washerwoman","monk","spy","mayor"))a.data.players.add(new GrimoireData.Player(id,id,id,false));
    a.data.save();a.currentHomeTab=0;a.showHome();layout(a);return a;
  }
  View layout(MainActivity a){return layout(a,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);}
  View layout(MainActivity a,int w,int h){
    View v=a.getWindow().getDecorView();
    for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();}
    return v;
  }
  void shot(View v,String name)throws Exception{
    String output=System.getProperty("probe.output");if(output==null)return;
    File dir=new File(output);dir.mkdirs();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
  }
  Rect bounds(View v){int[] loc=new int[2];v.getLocationOnScreen(loc);return new Rect(loc[0],loc[1],loc[0]+v.getWidth(),loc[1]+v.getHeight());}
  View edit(View v){if(v instanceof EditText)return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View x=edit(g.getChildAt(i));if(x!=null)return x;}return null;}
  @Test public void geometrySafeRegionsAndChrome(){
    int cases=0;
    for(float density:new float[]{1f,1.5f,2f,2.625f})for(int w:new int[]{320,411,600,720,840,960,1280,1366})for(int h:new int[]{360,600,720,768,820,1200})for(boolean home:new boolean[]{true,false}) {
      int W=Math.round(w*density),H=Math.round(h*density),gap=Math.max(1,Math.round(18*density));
      for(Rect hinge:new Rect[]{null,new Rect(W/2-gap/2,0,W/2+gap/2,H),new Rect(0,H/2-gap/2,W,H/2+gap/2)})for(boolean span:new boolean[]{true,false}){
        AdaptiveWindow a=AdaptiveWindow.geometry(W,H,density,hinge,span,home);
        Rect safe=a.safeBounds();Assert.assertTrue(safe.width()>0&&safe.height()>0&&new Rect(0,0,W,H).contains(safe));
        Assert.assertEquals(Math.round(48*density),a.touchTargetPx());
        if(a.rail())Assert.assertEquals(Math.round(76*density),a.railWidthPx());
        if(hinge!=null&&a.separatingHinge()==null)Assert.assertFalse("Single pane never crosses separating hinge",Rect.intersects(hinge,safe));
        if(a.separatingHinge()!=null)Assert.assertTrue(span);
        cases++;
      }
    }
    System.out.println("Adaptive geometry matrix "+cases+" cases");
  }
  @Test public void actualMeasuredResizeNavigationAndGameData()throws Exception{
    MainActivity a=start(false);a.navigateHomeTab(6);layout(a);
    Assert.assertEquals(6,a.currentHomeTab);Assert.assertEquals(7,a.data.players.size());
    // Simulate configuration reporting 720dp while fitted content host is
    // 658dp: cutout/system inset/multi-window width must not be rejected.
    Configuration cfg=new Configuration(a.getResources().getConfiguration());cfg.screenWidthDp=720;cfg.screenHeightDp=600;
    a.onConfigurationChanged(cfg);int w=Math.round(658*a.getResources().getDisplayMetrics().density),h=Math.round(540*a.getResources().getDisplayMetrics().density);
    View v=layout(a,w,h);
    // Robolectric decor remeasurement does not emit the fitted-host callback.
    // Drive the same production observer with the fitted content dimensions.
    a.observeAdaptiveWindow(w,h,0,0);
    Assert.assertTrue("content width adopted",AdaptiveWindow.of(a).widthDp<=660);idle();
    Assert.assertEquals(6,a.currentHomeTab);Assert.assertEquals(7,a.data.players.size());
    shot(v,"viewport-resized-glossary");
    v=layout(a);Assert.assertEquals(6,a.currentHomeTab);Assert.assertEquals(7,a.data.players.size());
    a.navigateHomeTab(0);v=layout(a);shot(v,"viewport-expanded-home");a.finish();
  }
  void smoke(MainActivity a,String name)throws Exception{
    for(int tab:new int[]{0,1,6,5,4,8}){
      if(tab==1)a.scriptsSaved=true;
      a.navigateHomeTab(tab);View v=layout(a);Assert.assertTrue(a.root.getWidth()>0&&a.root.getHeight()>0);
      Assert.assertTrue("root contained in fitted decor",bounds(v).contains(bounds(a.root)));
      if(tab==8)Assert.assertNotNull(a.board);
      else Assert.assertEquals(tab,a.currentHomeTab);
      shot(v,name+"-"+tab);
    }
    Assert.assertEquals(7,a.data.players.size());a.finish();
  }
  @Test public void screenshotDeviceLandscapeFullSmoke()throws Exception{smoke(start(false),"960x600");}
  @Test @Config(qualifiers="w800dp-h1200dp-port-mdpi") public void largePortraitLightAndLargeText()throws Exception{smoke(start(true),"800x1200-light-125");}
  @Test @Config(qualifiers="w411dp-h820dp-port-hdpi") public void phoneRegressionSmoke()throws Exception{smoke(start(false),"411x820");}
  @Test @Config(qualifiers="w1280dp-h720dp-land-mdpi") public void largeSixteenByNineTablet()throws Exception{smoke(start(false),"1280x720");}
  @Test @Config(qualifiers="w720dp-h1280dp-port-mdpi") public void largeSixteenByNinePortraitTablet()throws Exception{smoke(start(true),"720x1280-light-125");}
  @Test @Config(qualifiers="w1366dp-h768dp-land-mdpi") public void extraLargeTabletAndLargeText()throws Exception{smoke(start(true),"1366x768-light-125");}
}
