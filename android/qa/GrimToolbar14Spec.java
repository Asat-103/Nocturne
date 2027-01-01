package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrimToolbar14Spec {
 MainActivity a;
 @Before public void begin(){
  for(String pref:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
   RuntimeEnvironment.getApplication().getSharedPreferences(pref,0).edit().clear().commit();
  RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
  for(String role:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))
   a.data.players.add(new GrimoireData.Player("Guest "+(a.data.players.size()+1),role,role,false));
  a.data.save();a.showBoard();layout();
 }
 @After public void finish(){a.finish();}
 void layout(){View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(180));}}
 List<View> controls(View root,String text){ArrayList<View> hits=new ArrayList<>();collect(root,text,hits);return hits;}
 void collect(View root,String text,List<View> hits){if(root.isClickable()&&root.getVisibility()==View.VISIBLE&&text.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))hits.add(root);if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(root.getVisibility()==View.VISIBLE)collect(g.getChildAt(i),text,hits);}
 View unique(View root,String text){List<View> found=controls(root,text);Assert.assertEquals(text,1,found.size());return found.get(0);}
 void snap(String name)throws Exception{View v=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(System.getProperty("probe.output"),name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
 @Test public void defaultRailIsUnifiedAndHighlightTruthful()throws Exception{
  View info=unique(a.dockTabs,"Info"),night=unique(a.dockTabs,"Night Order"),notes=unique(a.dockTabs,"Notes");
  View panel=a.root.findViewWithTag("grim-inspector");
  Assert.assertTrue(controls(panel,"Open Info").isEmpty());Assert.assertTrue(controls(panel,"Open Night order").isEmpty());Assert.assertTrue(controls(panel,"Open Storyteller notes").isEmpty());
  Assert.assertFalse(info.isSelected());Assert.assertFalse(night.isSelected());snap("alpha14-unified-rail");
  night.performClick();layout();Assert.assertTrue(night.isSelected());Assert.assertFalse(info.isSelected());Assert.assertTrue(a.nightDrawer.isShown());snap("alpha14-night-rail");
  info.performClick();layout();Assert.assertTrue(info.isSelected());Assert.assertFalse(night.isSelected());snap("alpha14-info-rail");
  info.performClick();layout();Assert.assertFalse(info.isSelected());
  notes.performClick();layout();Assert.assertTrue(notes.isSelected());Assert.assertNotNull(a.notesDrawer);
  View home=a.root.findViewWithTag("dock-home");Assert.assertNotNull(home);
 }
 @Test @Config(qualifiers="w840dp-h1200dp-port-mdpi") public void portraitNoDuplicateInfo()throws Exception{
  unique(a.dockTabs,"Info");View panel=a.root.findViewWithTag("grim-inspector");
  Assert.assertTrue(controls(panel,"Open Info").isEmpty());
  Assert.assertTrue(controls(panel,"Open Night order").isEmpty());Assert.assertTrue(controls(panel,"Open Storyteller notes").isEmpty());
  Assert.assertTrue(a.visiblePullOrder().containsAll(List.of("Night","Notes")));Assert.assertNotNull(a.tabFor("Night"));Assert.assertNotNull(a.tabFor("Notes"));snap("alpha15-portrait-pull-tabs");
 }
 @Test public void customExplicitPullsAndPinnedOrderPreserved(){
  a.data.quickTools=GrimoireData.normalizeQuickTools(new ArrayList<>(List.of("More","Night","Show","Add")));
  a.uiPersonalization.applyPullLayout(List.of("Cover","Notes"),Map.of("Notes",FourEdgePacking.pack(FourEdgePacking.LEFT,500)),true);a.data.save();a.showBoard();layout();
  unique(a.dockTabs,"Night Order");unique(a.dockTabs,"Info");Assert.assertTrue(controls(a.dockTabs,"Notes").isEmpty());
  Assert.assertTrue(a.visiblePullOrder().contains("Notes"));Assert.assertEquals(List.of("Night","Show","Add","More"),a.data.quickTools);
 }
 @Test public void layoutPolicyNeverInventsRemovedControls(){
  Assert.assertEquals(List.of("Night","Notes"),AdaptiveGrimNavigation.relocated(List.of("Cover","Night","Notes"),List.of("Cover"),List.of("Show","Add","More")));
  Assert.assertEquals(List.of("Notes"),AdaptiveGrimNavigation.relocated(List.of("Cover","Night","Notes"),List.of("Cover"),List.of("Night","Show")));
  Assert.assertEquals(List.of(),AdaptiveGrimNavigation.relocated(List.of("Cover"),List.of("Cover"),List.of("Show")));
  Assert.assertEquals(List.of("Night","Notes","Show","Add","More","Home"),AdaptiveGrimNavigation.dock(List.of("Show","Add","More"),List.of("Night","Notes"),true));
 }
}
