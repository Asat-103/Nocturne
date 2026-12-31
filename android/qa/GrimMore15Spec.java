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
  for(String pref:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))RuntimeEnvironment.getApplication().getSharedPreferences(pref,0).edit().clear().commit();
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
}
