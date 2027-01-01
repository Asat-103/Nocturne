package com.pocketgrimoire.v2.nativeapp;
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

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class LocalDrawReveal16Spec {
 MainActivity launch(){android.content.Context c=RuntimeEnvironment.getApplication();for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"))c.getSharedPreferences(key,0).edit().clear().commit();new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout(a);return a;}
 void layout(MainActivity a){View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
 View findDescription(View v,String label){if(label.equals(v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=findDescription(g.getChildAt(i),label);if(found!=null)return found;}return null;}
 View findText(View v,String label){if(v instanceof TextView t&&label.equals(t.getText().toString()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=findText(g.getChildAt(i),label);if(found!=null)return found;}return null;}
 void verifyDraw(String name)throws Exception{
  MainActivity a=launch();GrimoireData d=a.data;d.count=5;d.bag=new ArrayList<>(List.of("chef","empath","washerwoman","poisoner","imp"));d.beginDraw(true);d.drawOrder.clear();d.drawOrder.addAll(d.bag);d.drawSlots.clear();d.drawSlots.addAll(List.of(1,2,3,4,5));
  a.showDrawHandover();layout(a);Assert.assertTrue(d.chooseDrawSlot(1));a.showDrawReveal();layout(a);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700));layout(a);
  Assert.assertNotNull("draw stage",a.drawStage);Assert.assertTrue("reveal complete",d.drawRevealed);String shown=d.disguises.getOrDefault(d.drawOrder.get(0),d.drawOrder.get(0));String reveal="Revealed token "+d.role(shown).name;Assert.assertNotNull(reveal,findDescription(a.drawStage,reveal));View confirm=findText(a.drawStage,"Confirm & Hide");if(confirm==null)confirm=findDescription(a.drawStage,"Confirm & Hide");Assert.assertNotNull("confirm action",confirm);Assert.assertEquals(View.VISIBLE,confirm.getVisibility());
  View stage=a.drawStage;
  DrawFlipSurface face=(DrawFlipSurface)stage.findViewWithTag("local-draw-token");
  View details=stage.findViewWithTag("local-draw-details"),nameField=stage.findViewWithTag("local-draw-name");
  Assert.assertNotNull(face);Assert.assertNotNull(details);Assert.assertNotNull(nameField);
  boolean landscape=stage.getWidth()>stage.getHeight()*1.25;
  checkRevealGeometry(a,stage,face,details,nameField,confirm,landscape);
  // Exercise the bounded reveal scene at a keyboard-sized height. The token
  // target moves without reallocating token artwork or exposing another role.
  int oldWidth=stage.getWidth(),oldHeight=stage.getHeight(),shortHeight=Math.max(a.dp(220),oldHeight/2);
  nameField.requestFocus();stage.measure(View.MeasureSpec.makeMeasureSpec(oldWidth,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(shortHeight,View.MeasureSpec.EXACTLY));stage.layout(0,0,oldWidth,shortHeight);
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));checkRevealGeometry(a,stage,face,details,nameField,confirm,landscape);
  stage.measure(View.MeasureSpec.makeMeasureSpec(oldWidth,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(oldHeight,View.MeasureSpec.EXACTLY));stage.layout(0,0,oldWidth,oldHeight);
  Bitmap bitmap=Bitmap.createBitmap(stage.getWidth(),stage.getHeight(),Bitmap.Config.ARGB_8888);stage.draw(new Canvas(bitmap));try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("probe.output"),"local-draw-"+name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
  Assert.assertTrue(confirm.performClick());layout(a);Assert.assertEquals(1,d.drawIndex);Assert.assertFalse(d.drawRevealed);Assert.assertFalse(d.drawChosen);Assert.assertNull(a.drawStage);Assert.assertNull(findDescription(a.root,reveal));
 }
 private void checkRevealGeometry(MainActivity a,View stage,DrawFlipSurface face,View details,View name,View confirm,boolean landscape){
  RectF token=face.tokenBounds();Assert.assertTrue(token.width()>0);Assert.assertTrue(token.height()>0);
  Assert.assertTrue("Token cannot overlap role details as IME opens",token.bottom<=details.getTop()+1);
  Assert.assertTrue("Title sits directly below token",details.getTop()-token.bottom<=a.dp(8));
  View actions=stage.findViewWithTag("local-draw-actions");Assert.assertNotNull(actions);
  if(landscape)Assert.assertTrue("Actions in separate pane",token.right<=actions.getLeft()+1);else Assert.assertTrue("Details and actions separate",details.getBottom()<=actions.getTop()+1);
  int[] n=new int[2],c=new int[2];name.getLocationOnScreen(n);confirm.getLocationOnScreen(c);
  Assert.assertTrue("Name and confirm have only a compact gap",c[1]-(n[1]+name.getHeight())<=a.dp(12));
  Assert.assertTrue("Actions leave breathing room above bottom of scene",stage.getHeight()-actions.getBottom()>=a.dp(8));
 }
 @Test public void localDrawPhone()throws Exception{verifyDraw("phone");}
 @Test @Config(qualifiers="w960dp-h600dp-land-xhdpi") public void localDrawTablet()throws Exception{verifyDraw("tablet");}
}
