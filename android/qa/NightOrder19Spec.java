package com.pocketgrimoire.v2.nativeapp;

import android.os.Looper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NightOrder19Spec {
    MainActivity a;
    @Before public void start(){
        var c=RuntimeEnvironment.getApplication();
        for(String p:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne-night-order")) c.getSharedPreferences(p,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
        a.data.resetGame();for(String role:List.of("washerwoman","chef","empath","imp","poisoner","monk","mayor"))
            a.data.players.add(new GrimoireData.Player("Seat "+role,role,role,false));
        a.data.players.get(1).dead=true;a.data.showDeadNight=true;a.data.save();a.showBoard();layout();
    }
    void layout(){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));}
    }
    View desc(View v,String value){
        if(value.equals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View q=desc(g.getChildAt(i),value);if(q!=null)return q;}
        return null;
    }
    void screenshot(String name)throws Exception{
        View v=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));try(var out=new FileOutputStream(new File(System.getProperty("probe.output"),name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }
    @Test public void deadAndSpecialStepsAreIndependentOfBadgeRanks()throws Exception{
        Assert.assertFalse(NightChecklist.badgeRanks(a.data,true).containsKey("chef"));
        Assert.assertTrue(NightChecklist.plan(a.data,true,false).getSteps().stream().anyMatch(s->s.getId().equals("chef")));
        a.data.showDeadNight=false;
        Assert.assertFalse(NightChecklist.plan(a.data,true,false).getSteps().stream().anyMatch(s->s.getId().equals("chef")));
        a.data.showDeadNight=true;a.openNight();layout();
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-dead-step"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-phase-toggle"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-order-settings"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-step-dusk"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-step-dawn"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-step-demoninfo"));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-step-minioninfo"));screenshot("alpha19-night-cards");
        a.getSharedPreferences("nocturne-night-order",0).edit().putBoolean("dusk",false).putBoolean("dawn",false).putBoolean("demon",false).putBoolean("minion",false).commit();
        a.renderNightDrawer(false);layout();for(String key:List.of("dusk","dawn","demoninfo","minioninfo"))Assert.assertNull(a.nightDrawer.findViewWithTag("night-step-"+key));
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-bottom-controls"));
    }
    @Test public void fitViewExpandsOnlySelectedInstructionAndKeepsSeatAction()throws Exception{
        a.getSharedPreferences("nocturne-night-order",0).edit().putInt("mode",NightOrderPreferences.FIT).commit();a.openNight();layout();
        Assert.assertEquals(NightOrderPreferences.FIT,NightOrderPreferences.read(a).getMode());
        View chef=a.nightDrawer.findViewWithTag("night-instruction-chef"),washer=a.nightDrawer.findViewWithTag("night-instruction-washerwoman");
        Assert.assertNotNull(chef);Assert.assertNotNull(washer);Assert.assertEquals(View.GONE,chef.getVisibility());
        View expand=desc(a.nightDrawer,"Chef, show night instruction");Assert.assertNotNull(expand);expand.performClick();layout();
        Assert.assertEquals(View.VISIBLE,chef.getVisibility());Assert.assertEquals(View.GONE,washer.getVisibility());
        View seat=desc(a.nightDrawer,"Chef \u2022 #2 Seat chef \u2022 Dead, open player");Assert.assertTrue(seat instanceof TextView);
        Assert.assertNotNull(((TextView)seat).getCompoundDrawables()[2]);
        Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-phase-toggle"));screenshot("alpha19-night-fit");
    }
    @Test public void tapTargetsKeepReferenceSeatAndCompletionSeparateInAllViews(){
        for(int mode:List.of(NightOrderPreferences.CARDS,NightOrderPreferences.NIGHT_SHEET,NightOrderPreferences.FIT)){
            a.getSharedPreferences("nocturne-night-order",0).edit().putInt("mode",mode).commit();
            if(a.nightDrawer==null)a.openNight();else a.renderNightDrawer(false);
            layout();
            View role=a.nightDrawer.findViewWithTag("night-role-washerwoman"), mark=a.nightDrawer.findViewWithTag("night-complete-washerwoman");
            Assert.assertNotNull(role);Assert.assertNotNull(mark);Assert.assertTrue(role.isClickable());Assert.assertTrue(mark.isClickable());
            View seat=desc(a.nightDrawer,"Washerwoman \u2022 #1 Seat washerwoman, open player");
            Assert.assertNotNull(seat);Assert.assertTrue(seat.isClickable());
            View step=a.nightDrawer.findViewWithTag("night-step-washerwoman");
            Assert.assertNotNull(step);Assert.assertFalse("Card background cannot accidentally mark a step",step.isClickable());
            Assert.assertTrue(mark.getHeight()>=a.touchSize());
            Assert.assertTrue(seat.getHeight()>=a.touchSize());
            boolean was=mark.isSelected();mark.performClick();layout();Assert.assertEquals(!was,mark.isSelected());
            if(mode==NightOrderPreferences.FIT)Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-instruction-disclosure-washerwoman"));
            else Assert.assertNull(a.nightDrawer.findViewWithTag("night-instruction-disclosure-washerwoman"));
        }
    }
    @Test public void looseWakeTokensHaveIndependentVisibleChecklistRows()throws Exception{
        var one=new GrimoireData.UnseatedToken("poisoner","evil");var two=new GrimoireData.UnseatedToken("poisoner","evil");a.data.unseatedTokens.add(one);a.data.unseatedTokens.add(two);a.data.save();a.showBoard();a.openNight();layout();
        String id1="unseated:"+one.uid+":poisoner",id2="unseated:"+two.uid+":poisoner";
        for(int mode:List.of(NightOrderPreferences.CARDS,NightOrderPreferences.NIGHT_SHEET,NightOrderPreferences.FIT)){
            a.getSharedPreferences("nocturne-night-order",0).edit().putInt("mode",mode).commit();a.renderNightDrawer(false);layout();
            View first=a.nightDrawer.findViewWithTag("night-step-"+id1),second=a.nightDrawer.findViewWithTag("night-step-"+id2);
            Assert.assertNotNull(first);Assert.assertNotNull(second);View mark=a.nightDrawer.findViewWithTag("night-complete-"+id1),other=a.nightDrawer.findViewWithTag("night-complete-"+id2);
            Assert.assertNotNull(mark);Assert.assertNotNull(other);boolean before=mark.isSelected(),otherBefore=other.isSelected();mark.performClick();layout();
            Assert.assertNotEquals(before,a.nightDrawer.findViewWithTag("night-complete-"+id1).isSelected());Assert.assertEquals(otherBefore,a.nightDrawer.findViewWithTag("night-complete-"+id2).isSelected());
        }
        TextView title=(TextView)a.nightDrawer.findViewWithTag("night-role-washerwoman");
        Assert.assertNotNull(title);Assert.assertEquals("Single-word role titles must not break mid-word",1,title.getLineCount());
        Assert.assertEquals("Washerwoman must remain readable",0,title.getLayout().getEllipsisCount(0));
        screenshot("alpha26-unseated-night");
    }
    @Test @Config(qualifiers="w720dp-h1280dp-port-mdpi") public void portraitInspectorCardsShareOneRoleSeatAndMarkRow()throws Exception{
        a.getSharedPreferences("nocturne-night-order",0).edit().putInt("mode",NightOrderPreferences.CARDS).commit();
        a.openNight();layout();
        View heading=a.nightDrawer.findViewWithTag("night-role-washerwoman");
        View mark=a.nightDrawer.findViewWithTag("night-complete-washerwoman");
        Assert.assertNotNull(heading);Assert.assertNotNull(mark);
        int[] hp=new int[2],mp=new int[2];heading.getLocationOnScreen(hp);mark.getLocationOnScreen(mp);
        Assert.assertTrue("Role and completion must be in the same compact row",Math.abs(hp[1]+heading.getHeight()/2-mp[1]-mark.getHeight()/2)<=a.dp(55));
        Assert.assertTrue(mark.getWidth()>=a.touchSize());Assert.assertTrue(mark.getHeight()>=a.touchSize());
        screenshot("alpha27-compact-portrait-cards");
    }
    @Test public void panelViewButtonChangesPersistedMode(){
        a.openNight();layout();View settings=a.nightDrawer.findViewWithTag("night-order-settings");Assert.assertNotNull(settings);settings.performClick();layout();
        Assert.assertNotNull(a.sheetBody);View picker=a.sheetBody.findViewWithTag("night-order-view");Assert.assertTrue(picker instanceof ViewGroup);
        ((ViewGroup)picker).getChildAt(NightOrderPreferences.NIGHT_SHEET).performClick();layout();
        Assert.assertEquals(NightOrderPreferences.NIGHT_SHEET,NightOrderPreferences.read(a).getMode());a.dismissUserSheet();layout();
        Assert.assertNotNull(a.nightDrawer);Assert.assertNotNull(a.nightDrawer.findViewWithTag("night-phase-toggle"));
    }
    @Test @Config(qualifiers="w640dp-h360dp-land-mdpi") public void shortLandscapeKeepsControlsPersistent()throws Exception{
        a.openNight();layout();View phase=a.nightDrawer.findViewWithTag("night-phase-toggle"),settings=a.nightDrawer.findViewWithTag("night-order-settings");
        Assert.assertNotNull(phase);Assert.assertTrue(phase.isShown());Assert.assertNotNull(settings);Assert.assertTrue(settings.isShown());
        Assert.assertTrue(phase.getHeight()>0);Assert.assertTrue(settings.getHeight()>0);screenshot("alpha19-night-short-landscape");
    }
    @Test public void reminderHintsUseExactSourcesAndDeliberatePlacement(){
        GrimoireData.Role po=a.data.role("po"),innkeeper=a.data.role("innkeeper"),lleech=a.data.role("lleech"),acrobat=a.data.role("acrobat");
        Assert.assertEquals(List.of("Dead","Dead","Dead","Dead"),NightReminderHints.resolve(po.other,po,false));
        String instruction=NightReminderHints.format(po.other,po,false);
        Assert.assertEquals(4,instruction.split("\\[Reminder: Dead\\]",-1).length-1);
        Assert.assertFalse(instruction.contains("3 Attacks]"));
        Assert.assertEquals(List.of("Safe","Safe","Drunk"),NightReminderHints.resolve(innkeeper.other,innkeeper,false));
        Assert.assertEquals(List.of("Poisoned"),NightReminderHints.resolve(lleech.first,lleech,true));
        Assert.assertEquals(List.of("Dead"),NightReminderHints.resolve(lleech.other,lleech,false));
        Assert.assertNull(NightReminderHints.resolve(acrobat.other,acrobat,false).get(0));
        Assert.assertTrue(NightReminderHints.format(acrobat.other,acrobat,false).contains("[Reminder]"));
        a.data.players.add(new GrimoireData.Player("Po seat","po","po",true));a.data.day=2;
        a.openNight();layout();
        for(int i=0;i<4;i++){
            View tile=a.nightDrawer.findViewWithTag("night-reminder-po-"+i);
            Assert.assertNotNull(tile);Assert.assertTrue(tile.isClickable());Assert.assertEquals("Place Po reminder Dead",tile.getContentDescription());
        }
        View chip=a.nightDrawer.findViewWithTag("night-reminder-po-0");
        int previous=a.data.orphan.size();Assert.assertTrue(chip.performClick());layout();
        Assert.assertEquals("Tapping a hint only opens the target chooser",previous,a.data.orphan.size());
        Assert.assertNotNull(a.sheetBody);
        View loose=desc(a.sheetBody,"Loose reminders");Assert.assertNotNull(loose);Assert.assertTrue(loose.performClick());layout();
        Assert.assertEquals(previous+1,a.data.orphan.size());
        GrimoireData.Reminder reminder=a.data.orphan.get(previous);
        Assert.assertEquals("Dead",reminder.text);Assert.assertEquals("po",reminder.roleId);
        Assert.assertFalse(a.data.nightDone.has("2"));
    }
    @After public void end(){if(a!=null)a.finish();}
}
