package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TownsAdaptiveAlpha12Spec {
  private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
  private MainActivity launch(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"}) c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=TownUi.TAB;a.showHome();idle();return a;
  }
  private View layout(MainActivity a){
    View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,ht=a.getResources().getDisplayMetrics().heightPixels;
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(ht,View.MeasureSpec.EXACTLY));v.layout(0,0,w,ht);idle();return v;
  }
  private void check(boolean adaptive,boolean sideBySide){
    MainActivity a=launch();View root=layout(a);
    View landing=root.findViewWithTag("adaptive-towns-landing");
    if(adaptive){Assert.assertNotNull(landing);Assert.assertTrue(landing.getWidth()>0 && landing.getWidth()<=root.getWidth());Assert.assertEquals(sideBySide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL,((LinearLayout)landing).getOrientation());}
    View features=root.findViewWithTag("towns-features");Assert.assertNotNull(features);Assert.assertTrue(features.getWidth()>0);
    for(int i=0;i<4;i++){View row=features.findViewWithTag("town-feature-"+i);Assert.assertNotNull(row);Assert.assertTrue(row.getHeight()>0);}
    // Existing fake client: local isolated public seat only; no connection made.
    TownGameDrawControllerSpec.FakeClient f=new TownGameDrawControllerSpec.FakeClient();
    f.stage=com.nocturne.towns.TownProtocol.Stage.PLAYING;
    TownUi c=a.townUi;c.client=f;c.townId=TownGameDrawControllerSpec.T;c.selectedGame=TownGameDrawControllerSpec.G;c.showSquare();layout(a);
    View hero=root.findViewWithTag("town-stage-hero"),seats=root.findViewWithTag("town-participants");
    Assert.assertNotNull(hero);Assert.assertNotNull(seats);
    Assert.assertTrue(hero.getWidth()>0 && seats.getWidth()>0);
    Assert.assertTrue(hero.getWidth()<=root.getWidth() && seats.getWidth()<=root.getWidth());
    if(sideBySide){Assert.assertNotEquals(hero.getParent(),seats.getParent());Assert.assertTrue(seats.getWidth()<hero.getWidth());}
    Assert.assertEquals(0,f.claims);
  }
  @Test public void phone(){check(false,false);}
  @Test @Config(qualifiers="w960dp-h600dp-land-xhdpi") public void smallTablet(){check(true,true);}
  @Test @Config(qualifiers="w800dp-h1200dp-port-mdpi") public void portraitTablet(){check(true,false);}
  @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi") public void largeTablet(){check(true,true);}
}
