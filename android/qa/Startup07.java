package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class Startup07 {
 @Test public void launchHasNoFixedBlockingHoldAndHomeArtIsAsync() {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.data.reduceMotion=false;
  View root=a.getWindow().getDecorView();
  root.measure(View.MeasureSpec.makeMeasureSpec(617,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1230,View.MeasureSpec.EXACTLY));root.layout(0,0,617,1230);
  View launch=root.findViewWithTag("nocturne-launch-wordmark");
  if(launch!=null)Assert.assertFalse("startup art cannot intercept navigation",launch.isClickable());
  Bitmap raster=Bitmap.createBitmap(617,1230,Bitmap.Config.ARGB_8888);root.draw(new Canvas(raster));
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(140));
  Assert.assertNull("no fixed 260ms hold",root.findViewWithTag("nocturne-launch-wordmark"));
  ArrayList<AsyncCatalogueLogo> logos=new ArrayList<>();scan(a.root,logos);
  Assert.assertTrue("Home uses shared async artwork",logos.size()>=3);
 }
 private static void scan(View v,List<AsyncCatalogueLogo> out){if(v instanceof AsyncCatalogueLogo)out.add((AsyncCatalogueLogo)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)scan(g.getChildAt(i),out);}}
 @Test public void continuousMotionIsIndependentAtEverySample() {
  long[] seeds={0L,13742L,0xffffffffL,827364L};
  for(long seed:seeds)for(long t=0;t<100000;t+=107){ScriptLogoShimmer.Frame f=ScriptLogoShimmer.frameAt(seed,t);Assert.assertTrue(f.getPhase()>=0&&f.getPhase()<1);Assert.assertEquals(42,f.getDelay());}
  int distinct=0;for(long t=0;t<30000;t+=137)if(Math.abs(ScriptLogoShimmer.frameAt(seeds[1],t).getPhase()-ScriptLogoShimmer.frameAt(seeds[2],t).getPhase())>.08)distinct++;
  Assert.assertTrue(distinct>160);
 }
}
