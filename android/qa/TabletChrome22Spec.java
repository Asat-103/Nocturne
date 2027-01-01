package com.pocketgrimoire.v2.nativeapp;
import android.graphics.Rect;import android.graphics.drawable.GradientDrawable;import android.os.Looper;import android.view.*;import android.widget.*;
import java.time.Duration;import java.util.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TabletChrome22Spec {
  MainActivity start(){
    var c=RuntimeEnvironment.getApplication();for(String k:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.uiScale=100;return a;
  }
  View layout(MainActivity a){
    View v=a.getWindow().getDecorView();var m=a.getResources().getDisplayMetrics();v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(m.heightPixels,View.MeasureSpec.EXACTLY));v.layout(0,0,m.widthPixels,m.heightPixels);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return v;
  }
  Rect bounds(View v){int[] p=new int[2];v.getLocationOnScreen(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
  View get(View v,String tag){View x=v.findViewWithTag(tag);Assert.assertNotNull(tag,x);return x;}
  @Test public void flatLandscapeRailAndHeadersAreSeparate(){
    MainActivity a=start();a.scriptsSaved=true;a.data.homebrewDiscovery=false;
    for(int tab:new int[]{0,1,6,5}){
      a.currentHomeTab=tab;a.showHome();View root=layout(a);Rect rail=bounds(get(root,"home-nav-tabs"));
      Rect header=bounds(get(root,tab==0?"adaptive-home-header":tab==5?"adaptive-town-header":"adaptive-page-header"));
      Assert.assertTrue("Header avoids rail tab "+tab,header.left>rail.right);
      Assert.assertTrue("Header top below rail top "+tab,header.top>=rail.top);
      Assert.assertFalse(Rect.intersects(rail,header));
    }
    a.showBoard();View root=layout(a);Rect rail=bounds(a.dockTabs);View top=get(root,"grim-header");Rect box=bounds(top);
    Assert.assertTrue("Header content avoids rail",box.left+top.getPaddingLeft()-rail.right>=a.dp(6));
    Assert.assertFalse(Rect.intersects(rail,box));
    Assert.assertNull("Page header no longer has a separate framed background",top.getBackground());
    Rect gray=bounds(get(root,"grim-grayscale-action")),gear=bounds(get(root,"stationary-settings-action"));
    Assert.assertEquals(gear.top,gray.top);Assert.assertEquals(gear.height(),gray.height());
    a.finish();
  }
}
