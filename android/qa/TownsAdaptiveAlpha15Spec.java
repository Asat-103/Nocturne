package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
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

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TownsAdaptiveAlpha15Spec {
 private MainActivity launch(int scale){
  Context c=RuntimeEnvironment.getApplication();
  for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"})c.getSharedPreferences(k,0).edit().clear().commit();
  new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.uiScale=scale;a.data.reduceMotion=true;a.currentHomeTab=TownUi.TAB;a.showHome();idle();return a;
 }
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
 private View layout(MainActivity a){
  View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
 }
 private View desc(View v,String text){
  if(text.equals(v.getContentDescription()))return v;
  if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View x=desc(g.getChildAt(i),text);if(x!=null)return x;}
  return null;
 }
 private void snap(View v,String file)throws Exception{
  Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output","out/ui-shots"));dir.mkdirs();
  try(FileOutputStream f=new FileOutputStream(new File(dir,file+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}finally{b.recycle();}
 }
 private void landing(MainActivity a,View root,String name)throws Exception{
  for(String s:new String[]{"Start town","Start using hotspot"}){View control=desc(root,s);Assert.assertNotNull(s,control);Assert.assertTrue(s,control.getHeight()>=a.touchSize());}
  View engraving=root.findViewWithTag("town-engraving");Assert.assertNotNull(engraving);Assert.assertTrue("Engraving uses a meaningful visual area",engraving.getHeight()>=a.dp(125));
  ViewGroup outer=(ViewGroup)root.findViewWithTag("towns-features");Assert.assertNotNull(outer);ViewGroup features=(ViewGroup)outer.findViewWithTag("town-feature-grid");Assert.assertNotNull(features);Assert.assertEquals("Two compact rows and a divider",3,features.getChildCount());Assert.assertTrue("Centred feature grid",Math.abs(features.getLeft()+features.getRight()-outer.getWidth())<=a.dp(2));
  for(int row=0;row<2;row++){
   ViewGroup group=(ViewGroup)features.getChildAt(row*2);Assert.assertEquals("Two feature columns and a divider",3,group.getChildCount());
   View left=group.getChildAt(0),right=group.getChildAt(2);
   Assert.assertTrue("Feature gutter",right.getLeft()-left.getRight()>=Math.max(1,a.dp(1)));Assert.assertTrue("Equal column widths",Math.abs(left.getWidth()-right.getWidth())<=1);
   for(int col=0;col<2;col++){
    ViewGroup cell=(ViewGroup)group.getChildAt(col*2);View icon=cell.getChildAt(0);TextView label=(TextView)cell.getChildAt(1);
    Assert.assertTrue(icon instanceof ImageView);Assert.assertTrue("Centred icon and text",Math.abs(icon.getLeft()+icon.getRight()-cell.getWidth())<=a.dp(2)&&Math.abs(label.getLeft()+label.getRight()-cell.getWidth())<=a.dp(2));Assert.assertTrue("Icon sits directly above its label",label.getTop()>=icon.getBottom()&&label.getTop()-icon.getBottom()<=a.dp(3));Assert.assertEquals(Gravity.CENTER,label.getGravity());Assert.assertTrue("Text has remaining room",label.getWidth()>a.dp(24));Assert.assertEquals("Full visible text",label.getText().length(),label.getLayout().getLineEnd(label.getLineCount()-1));
   }
  }
  Bitmap art=a.data.image("historical-ink/town.webp");Assert.assertNotNull(art);Assert.assertTrue(art.hasAlpha());Assert.assertTrue(art.getWidth()>art.getHeight());
  snap(root,name);
 }
 @Test public void tabletHostActionsBesideBoardAt85Percent()throws Exception{
  MainActivity a=launch(85);View root=layout(a);landing(a,root,"alpha15-towns-tablet");
  TownGameDrawControllerSpec.FakeClient f=new TownGameDrawControllerSpec.FakeClient(){@Override public UUID peerId(){return TownGameDrawControllerSpec.ST;}};
  f.stage=com.nocturne.towns.TownProtocol.Stage.PLAYING;
  TownUi c=a.townUi;c.client=f;c.townId=TownGameDrawControllerSpec.T;c.selectedGame=TownGameDrawControllerSpec.G;c.showSquare();layout(a);
  View action=root.findViewWithTag("town-stage-actions"),seats=root.findViewWithTag("town-participants");
  Assert.assertNotNull(action);Assert.assertNotNull(seats);
  Assert.assertSame(action.getParent(),seats.getParent());
  Assert.assertTrue(action.getTop()<seats.getTop());
  View open=desc(action,"Open grimoire");Assert.assertNotNull(open);Assert.assertTrue(open.getHeight()>=a.touchSize());Assert.assertEquals(0,f.claims);
  snap(root,"alpha15-towns-host");
 }
 @Test @Config(qualifiers="w411dp-h820dp-hdpi") public void phoneArtworkAndTouch()throws Exception{
  MainActivity a=launch(100);View root=layout(a);landing(a,root,"alpha15-towns-phone");
 }
}
