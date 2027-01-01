package com.pocketgrimoire.v2.nativeapp;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrimMore15Spec {
 MainActivity a;
 void layout(){
  View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
 }
 View label(View v,String s){
  if(v instanceof TextView&&(((TextView)v).getText().toString().contains(s)||s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())))return v;
  if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View q=label(((ViewGroup)v).getChildAt(i),s);if(q!=null)return q;}
  return null;
 }
 @Before public void begin(){
  for(String pref:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_interactions"))RuntimeEnvironment.getApplication().getSharedPreferences(pref,0).edit().clear().commit();
  RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
  a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
  for(String role:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))a.data.players.add(new GrimoireData.Player("Guest "+(a.data.players.size()+1),role,role,false));
  a.data.save();a.showBoard();layout();
 }
 @After public void finish(){a.finish();}
 @Test public void editMorePanelCanSaveAndCancel(){
  a.data.reduceMotion=false;label(a.root,"More").performClick();layout();
  View b=label(a.sheetBody,"Customize More panel");Assert.assertNotNull(b);b.performClick();layout();
  View first=label(a.sheetBody,"Undo and redo");Assert.assertNotNull(first);
  Assert.assertTrue(first.performAccessibilityAction(0x1021021,null));layout();
  View done=label(a.sheetBody,"Done");Assert.assertNotNull(done);done.performClick();layout();
  Assert.assertNotNull(label(a.sheetBody,"Customize More panel"));
  Assert.assertEquals("arrangement",a.uiPersonalization.moreOrder().get(0));
  label(a.sheetBody,"Customize More panel").performClick();layout();
  View reset=label(a.sheetBody,"Reset order");Assert.assertNotNull(reset);reset.performClick();layout();
  View discard=label(a.sheetBody,"Discard");Assert.assertNotNull(discard);discard.performClick();layout();
  Assert.assertNotNull(label(a.sheetBody,"Customize More panel"));
  Assert.assertEquals("arrangement",a.uiPersonalization.moreOrder().get(0));
 }
 View exact(View v,String s){
  if(v instanceof TextView&&s.contentEquals(((TextView)v).getText()))return v;
  if(s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
  if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=exact(g.getChildAt(i),s);if(hit!=null)return hit;}
  return null;
 }
 private void closeRoundTrips(){
  a.data.reduceMotion=false;
  for(int pass=0;pass<3;pass++){
   View more=exact(a.root,"More");Assert.assertNotNull("More tab",more);Assert.assertTrue(more.performClick());layout();
   Assert.assertTrue(a.hasActiveSheet());Assert.assertNotNull(label(a.sheetBody,"Customize More panel"));android.os.Bundle saved=new android.os.Bundle();a.captureGrimWorkspaceState(saved);Assert.assertEquals("More",saved.getString("nocturne-grim-pane"));
   if(pass==1){View disclosure=exact(a.root,"Expand Arrange & display");Assert.assertNotNull(disclosure);disclosure.performClick();layout();SeekBar scale=(SeekBar)a.sheetBody.findViewWithTag("grim-token-scale");Assert.assertNotNull(scale);Shadows.shadowOf(scale).getOnSeekBarChangeListener().onStartTrackingTouch(scale);}
   View close=exact(a.root,"Hide Grimoire tools");if(close==null)close=exact(a.root,"Close Grimoire tools");Assert.assertNotNull("Close More X",close);Assert.assertTrue(close.performClick());layout();
   Assert.assertFalse("X closes the sheet",a.hasActiveSheet());Assert.assertFalse("Closing More must not finish the Activity",a.isFinishing());
   more=exact(a.root,"More");Assert.assertNotNull(more);Assert.assertTrue(more.performClick());layout();
   Assert.assertTrue(a.hasActiveSheet());Assert.assertTrue(more.performClick());layout();
   Assert.assertFalse("same tab closes the sheet",a.hasActiveSheet());Assert.assertFalse("Closing More via its tab must not finish the Activity",a.isFinishing());
   Assert.assertEquals(7,a.data.players.size());Assert.assertNotNull(a.board);
  }
  View more=exact(a.root,"More");Assert.assertTrue(more.performClick());Assert.assertTrue(more.performClick());layout();
  Assert.assertFalse("rapid tap toggles cleanly",a.hasActiveSheet());Assert.assertFalse("Rapid toggling must not finish Activity",a.isFinishing());
 }
 @Test public void landscapeCloseMoreBothWays(){closeRoundTrips();}
 @Test @Config(qualifiers="w411dp-h891dp-port-mdpi") public void phoneCloseMoreBothWays(){closeRoundTrips();}
 @Test @Config(qualifiers="w411dp-h891dp-port-mdpi") public void arrangementGesturesDoNotFinishActivity(){
  exact(a.root,"More").performClick();layout();
  View disclosure=exact(a.root,"Expand Arrange & display");Assert.assertNotNull(disclosure);disclosure.performClick();layout();
  View expand=exact(a.root,"Expand arrangement editor");Assert.assertNotNull(expand);expand.performClick();layout();
  View reset=exact(a.root,"Reset");Assert.assertNotNull(reset);reset.performClick();layout();Assert.assertFalse("Reset must not finish Activity",a.isFinishing());
  View spacing=exact(a.root,"Seat spacing, 70 to 100 percent");Assert.assertTrue(spacing instanceof SeekBar);
  SeekBar slider=(SeekBar)spacing;SeekBar.OnSeekBarChangeListener listener=Shadows.shadowOf(slider).getOnSeekBarChangeListener();listener.onStartTrackingTouch(slider);listener.onProgressChanged(slider,4,true);listener.onStopTrackingTouch(slider);layout();
  Assert.assertEquals(90,a.data.arrangeSpacing);Assert.assertFalse("Slider release must not finish Activity",a.isFinishing());
  slider.setPressed(true);listener.onStartTrackingTouch(slider);listener.onProgressChanged(slider,5,true);a.closeGrimTool();layout();Assert.assertFalse("Closing mid-gesture must not finish Activity",a.isFinishing());Assert.assertEquals(95,a.data.arrangeSpacing);
 }
 @Test @Config(qualifiers="w840dp-h1200dp-port-mdpi") public void portraitCloseMoreBothWays(){closeRoundTrips();}
 @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi") public void expandedCloseMoreBothWays(){closeRoundTrips();}
}