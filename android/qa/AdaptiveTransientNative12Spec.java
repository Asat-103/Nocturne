package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.os.Looper;
import android.graphics.Rect;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AdaptiveTransientNative12Spec {
  private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(180));}
  private View layout(MainActivity a){
    Dialog d=a.sheet;
    View v=d!=null&&d.isShowing()?d.getWindow().getDecorView():a.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels, h=a.getResources().getDisplayMetrics().heightPixels;
    if(d!=null&&d.isShowing()){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
  }
  @Test public void landscapeSetupUsesBoundedModalAndSeparatePicker(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);
    c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.showHome();idle();layout(a);
    a.showSetup(1);idle();View surface=layout(a);
    Assert.assertNotNull("Tablet modal",a.sheet);
    Assert.assertNotNull("Picker receives its own viewport",surface.findViewWithTag("setup-split-picker"));
    View split=surface.findViewWithTag("setup-count-slider");
    View picker=surface.findViewWithTag("setup-split-picker");
    Rect sr=new Rect(),pr=new Rect();
    Assert.assertTrue(split.getGlobalVisibleRect(sr));
    Assert.assertTrue(picker.getGlobalVisibleRect(pr));
    Assert.assertTrue("Independent columns",sr.right<pr.left);
    Assert.assertNotNull(surface.findViewWithTag("setup-bag"));
    Assert.assertTrue("Modal width is narrower than available window",a.sheet.getWindow().getAttributes().width<a.getResources().getDisplayMetrics().widthPixels);
    a.closeSheet();a.finish();
  }
}
