package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ConcentricCornerSpec {
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));}
 private MainActivity launch(String theme,int scale,String shape){
  Context c=RuntimeEnvironment.getApplication();for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
  new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme=theme;a.data.uiScale=scale;a.data.reduceMotion=true;a.data.cornerStyle=shape;a.applyTheme();return a;
 }
 private void draw(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));b.recycle();}
 private View layout(MainActivity a){View v=a.getWindow().getDecorView();draw(v,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;}
 private void snap(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File out=new File(System.getProperty("probe.output","out/ui-shots"));out.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(out,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
 private float[] radii(GradientDrawable d){return d.getCornerRadii()!=null?d.getCornerRadii():CornerMath.uniformRadii(d.getCornerRadius());}
 private GradientDrawable content(View v){return (GradientDrawable)((RippleDrawable)v.getBackground()).getDrawable(0);}
 private void equal(float[] got,float... want){Assert.assertArrayEquals(want,got,.02f);}
 private FrameLayout frame(MainActivity a,GradientDrawable d){FrameLayout f=new FrameLayout(a);f.setBackground(d);return f;}
 private void inset(FrameLayout f,View v,int x,int y,int right,int bottom){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-1);p.setMargins(x,y,right,bottom);f.addView(v,p);}
 @Test public void exactMeasuredNestAndResize()throws Exception{
  MainActivity a=launch("dark",100,"pill");
  CornerSurface outer=new CornerSurface();outer.setColor(MainActivity.PANEL);outer.setCornerRadius(500);
  FrameLayout f=frame(a,outer);TextView child=a.pill("Standalone action",true,()->{});CornerSurface.concentric(child.getBackground());inset(f,child,8,8,8,8);
  draw(f,120,60);equal(radii(outer),30,30,30,30,30,30,30,30);equal(radii(content(child)),22,22,22,22,22,22,22,22);
  draw(f,180,100);equal(radii(outer),50,50,50,50,50,50,50,50);equal(radii(content(child)),42,42,42,42,42,42,42,42);
  snap(f,"nested-pill");
  TextView standalone=a.pill("Standalone",true,()->{});draw(standalone,120,60);equal(radii(content(standalone)),30,30,30,30,30,30,30,30);
 }
 @Test public void allStylesAndStandaloneMask(){
  MainActivity a=launch("dark",100,"rounded");
  for(String style:CornerStyles.KEYS){a.data.cornerStyle=style;GradientDrawable outer=a.bg(MainActivity.PANEL,MainActivity.LINE,16);FrameLayout f=frame(a,outer);
   TextView child=a.pill("Action",false,()->{});inset(f,child,5,7,9,11);draw(f,180,80);
   float[] oa=radii(outer),requested=CornerMath.uniformRadii(a.dp(CornerStyles.cardRadius(style,CornerStyles.nominalButtonRadius(style,10))));
   float[] expected=CornerMath.limitRadii(requested,166,62);equal(radii(content(child)),expected);
   RippleDrawable ripple=(RippleDrawable)child.getBackground();GradientDrawable mask=(GradientDrawable)ripple.findDrawableByLayerId(android.R.id.mask);Assert.assertNotNull(mask);
   // Force native ripple mask to resolve its measured rounded shape, including nonpressed state.
   Bitmap bmp=Bitmap.createBitmap(166,62,Bitmap.Config.ARGB_8888);mask.draw(new Canvas(bmp));bmp.recycle();equal(radii(mask),expected);
  }
  a.data.cornerStyle="pill";CornerSurface mixed=new CornerSurface();mixed.setColor(MainActivity.PANEL);mixed.setCornerRadii(new float[]{24,22,32,25,16,10,0,0});
  FrameLayout f=frame(a,mixed);TextView child=a.pill("Action",true,()->{});inset(f,child,4,6,8,10);draw(f,160,70);
  equal(radii(content(child)),27,27,27,27,27,27,27,27);
  CornerSurface joined=new CornerSurface();joined.setCornerRadii(new float[]{8,8,8,8,0,0,0,0});child.setBackground(joined);draw(f,160,70);equal(radii(joined),8,8,8,8,0,0,0,0);
 }
 @Test public void alignedOnlyAndDeepIndependent(){
  MainActivity a=launch("dark",100,"pill");CornerSurface outer=new CornerSurface();outer.setColor(MainActivity.PANEL);outer.setCornerRadius(30);FrameLayout f=frame(a,outer);
  TextView left=a.pill("Left",true,()->{}),center=a.pill("Center",true,()->{});FrameLayout.LayoutParams l=new FrameLayout.LayoutParams(100,48);l.leftMargin=8;l.topMargin=8;f.addView(left,l);FrameLayout.LayoutParams c=new FrameLayout.LayoutParams(100,48,Gravity.CENTER);f.addView(center,c);draw(f,300,220);
  equal(radii(content(left)),24,24,24,24,24,24,24,24);
  equal(radii(content(center)),24,24,24,24,24,24,24,24);
 }
 private void settings(String theme,int scale,String shape,String name)throws Exception{
  MainActivity a=launch(theme,scale,shape);a.currentHomeTab=4;a.settingsRoute="appearance/surface";a.showHome();View root=layout(a);
  SeekBar slider=root.findViewWithTag("corner-style-slider");AppearanceSettings.CornerStops labels=root.findViewWithTag("corner-style-stops");View preview=root.findViewWithTag("corner-shape-preview");
  Assert.assertNotNull(slider);Assert.assertNotNull(labels);Assert.assertNotNull(preview);Assert.assertFalse(preview.isClickable());Assert.assertFalse(preview.isFocusable());Assert.assertNull(preview.getBackground());
  for(int i=0;i<=slider.getMax();i++){slider.setProgress(i);float actual=slider.getThumb().getBounds().exactCenterX()+slider.getPaddingLeft()-slider.getThumbOffset();Assert.assertEquals("exact thumb center",actual,labels.position(i),.51f);float width=labels.p.measureText(CornerStyles.LABELS[i]);Assert.assertTrue(labels.position(i)-width/2>=0);Assert.assertTrue(labels.position(i)+width/2<=labels.getWidth());}
  slider.setProgress(3);snap(preview,name+"-corner-preview");snap(labels,name+"-stop-labels");snap(root,name+"-settings");
 }
 @Test public void phoneSettings()throws Exception{settings("dark",100,"pill","phone");}
 @Test @Config(qualifiers="w320dp-h640dp-mdpi") public void narrowSettings()throws Exception{settings("light",130,"pill","narrow");}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tabletSettings()throws Exception{settings("dark",100,"pill","tablet");}
}
