package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.view.*;
import android.widget.*;
import android.os.Looper;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrimLayout07 {
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
 private View layout(MainActivity a,boolean modal){
  Dialog d=modal&&a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
  int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  if(d!=null){WindowManager.LayoutParams z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
 }
 private View desc(View v,String key){if(key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View q=desc(g.getChildAt(i),key);if(q!=null)return q;}return null;}
 private View text(View v,String key){if(v instanceof TextView t&&key.equals(t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim()))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View q=text(g.getChildAt(i),key);if(q!=null)return q;}return null;}
 private MainActivity start(){
  for(String p:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();
  new GrimoireData(RuntimeEnvironment.getApplication());RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
  for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))a.data.players.add(new GrimoireData.Player(id,id,id,false));
  a.showBoard();layout(a,false);layout(a,false);return a;
 }
 @Test public void editPlacementAndPullRemoval(){
  MainActivity a=start();a.openPlayer(0);View page=layout(a,true);page=layout(a,true);
  View plus=desc(page,"Add reminder");Assert.assertNotNull(plus);Assert.assertEquals(0,((ViewGroup)plus.getParent()).indexOfChild(plus));
  View header=desc(page,"Read Chef character");Assert.assertTrue(header instanceof TextView);Assert.assertTrue(header.getMeasuredWidth()<=((View)header.getParent()).getMeasuredWidth());Assert.assertNotNull(((TextView)header).getCompoundDrawables()[2]);
  View edit=text(page,"Edit panel");Assert.assertNotNull(edit);Assert.assertEquals(Gravity.CENTER,((LinearLayout)edit.getParent()).getGravity());
  edit.performClick();View editor=layout(a,true);editor=layout(a,true);View side=desc(editor,"Move add reminder button to opposite side");Assert.assertNotNull(side);side.performClick();
  View done=desc(editor,"Save layout");Assert.assertNotNull(done);done.performClick();page=layout(a,true);page=layout(a,true);plus=desc(page,"Add reminder");Assert.assertNotNull(plus);Assert.assertEquals(1,((ViewGroup)plus.getParent()).indexOfChild(plus));Assert.assertTrue(a.uiPersonalization.reminderAddRight());
  a.closeSheet();layout(a,false);
  int[] rail=new int[2];a.folderRail.getLocationOnScreen(rail);
  a.showPullHint("Night",rail[0]+a.folderRail.getWidth()-4,rail[1]+a.folderRail.getHeight()/2f);
  layout(a,false);float x=rail[0]+a.folderRail.getWidth()/2f,y=rail[1]+a.folderRail.getHeight()/2f;
  Assert.assertNotNull(a.folderRail.findViewWithTag("pull-remove-target"));a.previewPullTab("Night",x,y);a.movePullTab("Night",x,y);layout(a,false);
  Assert.assertFalse(a.uiPersonalization.pullOrder().contains("Night"));Assert.assertNull(a.folderRail.findViewWithTag("pull-remove-target"));a.finish();
 }
 @Test public void moreReferenceAndAbsoluteSlider(){
  MainActivity a=start();a.moreMenu();View panel=layout(a,true);panel=layout(a,true);
  Assert.assertNotNull(text(panel,"Alive"));Assert.assertNotNull(text(panel,"Vote threshold"));Assert.assertNotNull(text(panel,"Base role split · 7 players"));
  Assert.assertEquals(4,GrimToolsController.voteThreshold(7));Assert.assertEquals(3,GrimToolsController.voteThreshold(6));
  View archive=desc(panel,"Archive & start new"),export=desc(panel,"Export game (The Grim)"),end=desc(panel,"End game");
  Assert.assertEquals(0,((ViewGroup)export.getParent()).indexOfChild(export));Assert.assertEquals(1,((ViewGroup)archive.getParent()).indexOfChild(archive));Assert.assertEquals(2,((ViewGroup)end.getParent()).indexOfChild(end));
  View disclosure=panel.findViewWithTag("grim-more-arrangement-disclosure");Assert.assertNotNull(disclosure);if(!disclosure.isSelected())disclosure.performClick();panel=layout(a,true);
  SeekBar slider=panel.findViewWithTag("grim-token-scale");Assert.assertNotNull(slider);Assert.assertEquals(14,slider.getMax());
  slider.setProgress(7);slider.setProgress(8);Assert.assertFalse(a.uiPersonalization.automaticTokenScale());Assert.assertEquals(100,a.data.tokenSize);layout(a,false);
  int before=a.board.actualTokenDiameterPx();a.data.arrangeMode="columns";a.board.reload();layout(a,false);Assert.assertEquals(before,a.board.actualTokenDiameterPx());
  View auto=panel.findViewWithTag("grim-token-auto");auto.performClick();layout(a,false);Assert.assertTrue(a.uiPersonalization.automaticTokenScale());Assert.assertEquals(a.board.suggestedTokenScale(),a.data.tokenSize);a.finish();
 }
}
