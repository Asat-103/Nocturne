package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Duration;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h700dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SetupDetail08 {
  void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);
    c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.data.resetGame();a.showBoard();idle(100);surface(a);return a;
  }
  View surface(MainActivity a){
    Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
    View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
    if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
    v.layout(0,0,w,h);idle(60);return v;
  }
  View tag(MainActivity a,String name){View v=surface(a).findViewWithTag(name);Assert.assertNotNull(name,v);return v;}
  @Test public void setupSplitCompactAndPublicTray(){
    MainActivity a=app();a.showSetup(1);idle(170);
    DistributionStrip strip=(DistributionStrip)tag(a,"setup-count-slider");Assert.assertTrue("Short phones still expanded by default",strip.expanded);
    View expand=tag(a,"setup-split-toggle");expand.performClick();idle(160);surface(a);
    Assert.assertFalse(strip.expanded);Assert.assertSame(expand.getParent(),strip.getParent());
    Assert.assertTrue(a.bagCount.getRight()<=strip.getLeft());Assert.assertTrue(strip.getRight()<=expand.getLeft());
    expand.performClick();idle(160);surface(a);Assert.assertTrue(strip.expanded);Assert.assertNotSame(expand.getParent(),strip.getParent());
    LinearLayout duplicate=(LinearLayout)tag(a,"setup-duplicates");
    Assert.assertTrue(duplicate.getChildAt(1).getLeft()-duplicate.getChildAt(0).getRight()<=a.dp(12));
    LinearLayout tray=(LinearLayout)tag(a,"setup-public-actions");
    Assert.assertEquals(3,tray.getChildCount());Assert.assertTrue(tray.getPaddingLeft()>0);
    for(int i=0;i<3;i++){
      TextView b=(TextView)tray.getChildAt(i);
      Assert.assertTrue("All actions padded",b.getPaddingTop()>0&&b.getPaddingBottom()>0);
      Assert.assertEquals(tray.getChildAt(0).getHeight(),b.getHeight());
      Assert.assertTrue(Math.abs(tray.getChildAt(0).getWidth()-b.getWidth())<=1);
    }
    a.closeSheet();a.finish();
  }
  void layout(View v,int w){
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
    v.layout(0,0,w,v.getMeasuredHeight());
  }
  @Test public void fitSupplementDoesNotShrinkCore(){
    MainActivity a=app();JSONArray script=ScriptTools.officialScript(a.data,"tb");
    List<ScriptTools.RoleLine> base=ScriptTools.roleLines(a.data,script);
    List<ScriptTools.RoleLine> with=new ArrayList<>(base);
    for(String id:Arrays.asList("bureaucrat","sentinel","gardener")){
      GrimoireData.Role role=a.data.role(id);Assert.assertNotNull(role);
      with.add(new ScriptTools.RoleLine(role.id,role.name,role.team,role.ability,role.raw));
    }
    NativeRosterOverview main=new NativeRosterOverview(a,base,a.dp(300),true);
    NativeRosterOverview extended=new NativeRosterOverview(a,with,a.dp(300),true);
    layout(main,a.dp(326));layout(extended,a.dp(326));
    Assert.assertTrue("No illegibly small scale",main.fittedScale>=.90f-0.0001f);
    Assert.assertEquals(main.fittedScale,extended.fittedScale,0.0001f);
    Assert.assertTrue(extended.supplemental.getChildCount()>=6);
    Assert.assertEquals(extended.supplemental.getScaleX(),1f,0f);
    Assert.assertTrue(extended.supplemental.getTop()>=Math.round(extended.childH*extended.fittedScale));
    Assert.assertTrue(extended.getHeight()>main.getHeight());
    a.finish();
  }
  @Test public void nativeDetailStableWithinChangingViewport()throws Exception{
    MainActivity a=app();a.closeSheet();
    JSONArray s=ScriptTools.officialScript(a.data,"tb");
    ScriptTools.detail(a,a.data,new JSONObject(),s,"tb",unused->{},unused->{},null,null);
    idle(130);View root=surface(a);View roster=root.findViewWithTag("script-fitted-main");
    Assert.assertNotNull(roster);NativeRosterOverview fit=(NativeRosterOverview)roster.getParent();
    float scale=fit.fittedScale;int cap=fit.capHeight;
    ViewGroup group=(ViewGroup)root;int w=root.getWidth();int h=root.getHeight();
    root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.max(a.dp(300),h-a.dp(180)),View.MeasureSpec.EXACTLY));
    root.layout(0,0,w,Math.max(a.dp(300),h-a.dp(180)));idle(80);
    Assert.assertEquals(cap,fit.capHeight);Assert.assertEquals(scale,fit.fittedScale,0.0001f);
    a.closeSheet();a.finish();
  }

  @Test public void compactImportAndAdjustedSummary(){
    MainActivity a=app();a.data.selectEdition("tb",false);a.data.count=10;a.data.ensureSeats();
    a.showSetup(0);idle(180);
    LinearLayout importTile=(LinearLayout)tag(a,"setup-edition-@import");
    Assert.assertEquals(1,importTile.getChildCount());
    Assert.assertTrue(importTile.getChildAt(0) instanceof android.widget.ImageView);
    Assert.assertFalse(importTile.getChildAt(0).isClickable());
    Assert.assertEquals("Import custom script",importTile.getContentDescription());
    a.data.pickerView=CharacterViewer.ICONS;
    a.getSharedPreferences("character-viewer",0).edit().putInt("picker.mode",CharacterViewer.ICONS).putBoolean("picker.info",true).commit();
    a.showSetup(1);idle(200);surface(a);
    TextView towns=(TextView)tag(a,"setup-split-count-0"),outsiders=(TextView)tag(a,"setup-split-count-1");
    Assert.assertEquals("Townsfolk\n0 / 7",towns.getText().toString());
    Assert.assertTrue(a.data.addBag("baron"));a.refreshBag();surface(a);
    Assert.assertEquals("Townsfolk *\n0 / 5",towns.getText().toString());
    Assert.assertEquals("Outsiders *\n0 / 2",outsiders.getText().toString());
    Assert.assertTrue(outsiders.getContentDescription().toString().contains("adjusted from base 0"));
    Assert.assertArrayEquals(new int[]{7,0,2,1,0},GrimoireData.split(10));
    LinearLayout washer=(LinearLayout)a.roleTiles.get("washerwoman");Assert.assertNotNull(washer);
    Assert.assertEquals("Icon cards have artwork and ability copy, no added info button",2,washer.getChildCount());
    LinearLayout copy=(LinearLayout)washer.getChildAt(1);
    Assert.assertTrue("Ability remains visible",copy.getChildAt(1).getVisibility()==View.VISIBLE);
    Assert.assertTrue("Ability text opens character reference",copy.getChildAt(1).isClickable());
    a.closeSheet();a.finish();
  }
  View described(View v,String label){
    if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=described(g.getChildAt(i),label);if(result!=null)return result;}
    return null;
  }
  @Test public void variableSetupChoiceAndPersistence()throws Exception{
    MainActivity a=app();a.data.selectEdition("bmr",false);a.data.count=11;a.data.ensureSeats();
    Assert.assertTrue(a.data.addBag("godfather"));
    a.showSetup(1);idle(170);
    TextView outsiders=(TextView)tag(a,"setup-split-count-1");
    Assert.assertEquals("Outsiders *\n0 / 0",outsiders.getText().toString());
    Assert.assertEquals(2,SetupDrawCommands.variants(a.data).size());
    int ruleCount=SetupWarnings.bracketLines(a.data.role("godfather")).size()+SetupDrawCommands.setupReview(a.data).size()+SetupWarnings.jinxWarnings(a.data).size();
    TextView warning=(TextView)tag(a,"setup-warning-chip");
    String expectedWarning=ruleCount==1?"Setup Rule":ruleCount+" Setup Rules";
    Assert.assertTrue("Split-choice guidance isn't counted as an additional rule: "+warning.getText(),warning.getText().toString().endsWith(expectedWarning));
    Assert.assertTrue("Open branch choice directly from adjusted count",outsiders.performClick());idle(160);
    View higher=described(surface(a),"Townsfolk 6, Outsiders 2, Minions 2, Demons 1, Travellers 0");
    Assert.assertNotNull("Both Godfather branches available",higher);
    String[] expected={"Townsfolk  6","Outsiders  2","Minions  2","Demons  1"};
    for(int i=0;i<expected.length;i++){
      TextView team=higher.findViewWithTag("setup-split-team-"+i);
      Assert.assertNotNull(team);Assert.assertEquals(expected[i],team.getText().toString());
      Assert.assertEquals(a.teamColor(i),team.getCurrentTextColor());
      Assert.assertNotNull(team.getLayout());Assert.assertEquals("Full team label",0,team.getLayout().getEllipsisCount(0));
    }
    Assert.assertTrue(higher.performClick());idle(170);
    Assert.assertArrayEquals(new int[]{6,2,2,1,0},a.data.target());
    Assert.assertEquals("Outsiders *\n0 / 2",((TextView)tag(a,"setup-split-count-1")).getText().toString());
    Assert.assertEquals("6,2,2,1,0",a.data.setupTargetChoice);
    Assert.assertTrue(a.data.save());
    a.data.validateBackup(a.data.fullJson());
    GrimoireData restored=new GrimoireData(RuntimeEnvironment.getApplication());
    Assert.assertEquals("6,2,2,1,0",restored.setupTargetChoice);
    Assert.assertArrayEquals(new int[]{6,2,2,1,0},restored.target());
    SetupDrawCommands.chooseTarget(restored,null);
    Assert.assertEquals("",restored.setupTargetChoice);
    a.closeSheet();a.finish();
  }
  @Test @Config(qualifiers="w320dp-h640dp-mdpi") public void narrowSetupSplitFullTeamLabels(){
    MainActivity a=app();a.data.uiScale=125;a.data.selectEdition("bmr",false);a.data.count=11;a.data.ensureSeats();
    Assert.assertTrue(a.data.addBag("godfather"));
    SetupWarnings.chooseSplit(a);idle(160);
    View option=described(surface(a),"Townsfolk 6, Outsiders 2, Minions 2, Demons 1, Travellers 0");Assert.assertNotNull(option);
    for(int i=0;i<4;i++){
      TextView team=option.findViewWithTag("setup-split-team-"+i);Assert.assertNotNull(team);
      Assert.assertTrue(team.getText().toString().startsWith(a.teamLabel(i)));
      Assert.assertEquals(a.teamColor(i),team.getCurrentTextColor());
      Assert.assertNotNull(team.getLayout());Assert.assertEquals("No ellipsized team on narrow device",0,team.getLayout().getEllipsisCount(0));
    }
    a.closeSheet();a.finish();
  }
  @Test public void rapidSetupTransitionRetainsPages(){
    MainActivity a=app();a.data.reduceMotion=false;
    a.showSetup(0);surface(a);idle(300);
    View tray=tag(a,"setup-public-actions"),pages=tag(a,"setup-pages"),grid=tag(a,"setup-editions-grid");
    a.showSetup(1);idle(42);a.showSetup(0);idle(350);surface(a);
    Assert.assertSame(pages,tag(a,"setup-pages"));Assert.assertSame(tray,tag(a,"setup-public-actions"));
    Assert.assertSame(grid,tag(a,"setup-editions-grid"));
    ViewGroup viewport=(ViewGroup)pages;int visible=0;
    for(int i=0;i<viewport.getChildCount();i++){View v=viewport.getChildAt(i);if(v.getVisibility()==View.VISIBLE){visible++;Assert.assertEquals(1f,v.getAlpha(),0.001f);Assert.assertEquals(0f,v.getTranslationY(),0.001f);}}
    Assert.assertEquals(1,visible);a.closeSheet();a.finish();
  }
  View textMatch(View v,String text){
    if(v instanceof TextView&&text.equals(((TextView)v).getText().toString().replace("\uFFFC","").replace("\u2009","").trim()))return v;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View result=textMatch(g.getChildAt(i),text);if(result!=null)return result;}}
    return null;
  }
  @Test @Config(qualifiers="w640dp-h360dp-land-hdpi") public void shortEndConfirmKeepsActionsVisible(){
    MainActivity a=app();a.data.uiScale=125;a.data.selectEdition("tb",false);Assert.assertTrue(a.data.addBag("washerwoman"));
    a.endGameMenu();idle(220);View root=surface(a);
    View discard=textMatch(root,"End Without Saving");Assert.assertNotNull(discard);
    discard.performClick();idle(220);root=surface(a);
    View cancel=textMatch(root,"Cancel"),proceed=textMatch(root,"Continue");Assert.assertNotNull(cancel);Assert.assertNotNull(proceed);
    android.graphics.Rect bounds=new android.graphics.Rect();Assert.assertTrue("Confirmation action visible",proceed.getGlobalVisibleRect(bounds));Assert.assertEquals(proceed.getHeight(),bounds.height());
    cancel.performClick();idle(200);Assert.assertTrue(a.data.hasActiveSession());
    a.closeSheet();a.finish();
  }
}
