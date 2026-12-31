package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import android.os.*;
import android.view.View;
import android.widget.FrameLayout;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.time.Duration;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class LogoShimmerSpec {
 @Test public void independentSlowTiming(){
   int visible=0, idle=0,distinct=0; int a="Trouble Brewing".hashCode(), b="Sects & Violets".hashCode();
   long seedA=Integer.toUnsignedLong(a),seedB=Integer.toUnsignedLong(b);
   for(long t=0;t<60_000;t+=42){
     ScriptLogoShimmer.Frame x=ScriptLogoShimmer.frameAt(seedA,t),y=ScriptLogoShimmer.frameAt(seedB,t);
     Assert.assertTrue(x.getPhase()>=-1&&x.getPhase()<=1);
     if(x.getPhase()<0) idle++; else {visible++;Assert.assertEquals(42,x.getDelay());}
     if(Math.abs(x.getPhase()-y.getPhase())>.05f)distinct++;
   }
   Assert.assertTrue("continuous shimmer, no idle frames",visible>1400&&idle==0&&distinct>650);
 }
 @Test public void nativeAlphaMaskAndMotionToggle(){
   MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
   a.data.scriptLogoShimmer=true;a.data.reduceMotion=false;
   FrameLayout root=new FrameLayout(a);View v=new View(a);root.addView(v,new FrameLayout.LayoutParams(160,120));a.setContentView(root);
   root.measure(View.MeasureSpec.makeMeasureSpec(411,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(820,View.MeasureSpec.EXACTLY));root.layout(0,0,411,820);v.layout(0,0,160,120);
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   ScriptLogoShimmer shimmer=new ScriptLogoShimmer(v,"Test ink");shimmer.attach();
   Assert.assertTrue("visible view",shimmer.enabled());
   Bitmap src=Bitmap.createBitmap(160,120,Bitmap.Config.ARGB_8888);Canvas sc=new Canvas(src);Paint fill=new Paint();fill.setColor(0xff6450a0);sc.drawRect(12,12,148,108,fill);
   long seed=Integer.toUnsignedLong("Test ink".hashCode()),now=SystemClock.uptimeMillis(),step=0;
   for(;step<17000;step+=42){float phase=ScriptLogoShimmer.frameAt(seed,now+step).getPhase();if(phase>.43f&&phase<.56f)break;}
   Assert.assertTrue(step<17000);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(step));
   Bitmap out=Bitmap.createBitmap(160,120,Bitmap.Config.ARGB_8888);shimmer.drawBitmap(new Canvas(out),src,new RectF(0,0,160,120),255);
   int altered=0,max=0;
   for(int y=0;y<120;y++)for(int x=0;x<160;x++){
     int before=src.getPixel(x,y),after=out.getPixel(x,y);Assert.assertEquals(Color.alpha(before),Color.alpha(after));
     if(before!=after){altered++;max=Math.max(max,Math.abs(Color.red(before)-Color.red(after)));max=Math.max(max,Math.abs(Color.green(before)-Color.green(after)));max=Math.max(max,Math.abs(Color.blue(before)-Color.blue(after)));}
   }
   Assert.assertTrue("visible sheen",altered>100);Assert.assertTrue("clearly visible but still restrained tint",max>=18&&max<=64);
   a.data.reduceMotion=true;Assert.assertFalse(shimmer.enabled());out.eraseColor(Color.TRANSPARENT);shimmer.drawBitmap(new Canvas(out),src,new RectF(0,0,160,120),255);Assert.assertTrue(src.sameAs(out));
   a.data.reduceMotion=false;a.data.scriptLogoShimmer=false;Assert.assertFalse(shimmer.enabled());shimmer.detach();
   a.data.save();Assert.assertFalse(new GrimoireData(a).scriptLogoShimmer);
 }
 @Test public void forcedThemeExportStatic(){
   MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.scriptLogoShimmer=true;a.data.reduceMotion=false;
   View v=ScriptIdentity.logoForTheme(a,"Trouble Brewing",true);
   v.measure(View.MeasureSpec.makeMeasureSpec(240,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(200,View.MeasureSpec.EXACTLY));v.layout(0,0,240,200);
   Bitmap first=Bitmap.createBitmap(240,200,Bitmap.Config.ARGB_8888);v.draw(new Canvas(first));
   Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(3500));
   Bitmap second=Bitmap.createBitmap(240,200,Bitmap.Config.ARGB_8888);v.draw(new Canvas(second));
   Assert.assertTrue(first.sameAs(second));
 }
}
