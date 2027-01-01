package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ReminderGroups15Spec {
 @Test public void rosterAndScope(){
    Context c=RuntimeEnvironment.getApplication();
    c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
    GrimoireData d=new GrimoireData(c);d.resetGame();
    d.players.add(new GrimoireData.Player("Actual","imp","imp",true));
    d.players.add(new GrimoireData.Player("Believes","drunk","fortuneteller",false));
    d.fabled.add("sentinel");
    ReminderCatalog.Groups grouped=ReminderCatalog.groups(d,false,"");
    Assert.assertFalse(grouped.inPlay.isEmpty());
    Assert.assertFalse(grouped.notInPlay.isEmpty());
    Set<String> inPlay=ReminderCatalog.inPlayIds(d);
    Assert.assertTrue(inPlay.containsAll(Arrays.asList("imp","drunk","fortuneteller","sentinel")));
    for(GrimoireData.Reminder r:grouped.inPlay)Assert.assertTrue(inPlay.contains(r.roleId)||ReminderCatalog.generalKind(r)!=null);
    for(GrimoireData.Reminder r:grouped.notInPlay)Assert.assertFalse(inPlay.contains(r.roleId));
    ReminderCatalog.Groups all=ReminderCatalog.groups(d,true,"");
    Assert.assertTrue(all.notInPlay.size()>=grouped.notInPlay.size());
    Assert.assertEquals(grouped.inPlay.size(),all.inPlay.size());
    GrimoireData.Reminder marker=grouped.inPlay.get(0);
    ReminderCatalog.remember(d,marker);ReminderCatalog.remember(d,marker);
    Assert.assertEquals(1,ReminderCatalog.recents(d,ReminderCatalog.tokens(d,false,""),"").size());
    Assert.assertTrue(ReminderCatalog.groups(d,false,"no match lA3").inPlay.isEmpty());
    Assert.assertTrue(ReminderCatalog.recents(d,Collections.emptyList(),"no match lA3").isEmpty());
 }
 @Test public void generalMarkersAlwaysAvailableAndSchemaCompatible()throws Exception{
    Context c=RuntimeEnvironment.getApplication();
    c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
    GrimoireData d=new GrimoireData(c);d.resetGame();
    // Existing manually saved marker is not deleted but does not make a
    // duplicate tile, even with historical casing or whitespace.
    d.customReminders.put(new org.json.JSONObject().put("text"," IS GOOD "));
    d.customReminders.put(new org.json.JSONObject().put("text","House rule"));
    for(boolean all:new boolean[]{false,true}){
      var groups=ReminderCatalog.groups(d,all,"");
      Assert.assertEquals(2,groups.inPlay.size());
      Assert.assertEquals(List.of("Good Team","Evil Team"),groups.inPlay.stream().map(r->r.text).toList());
      Assert.assertEquals(1,groups.custom.size());Assert.assertEquals("House rule",groups.custom.get(0).text);
      Assert.assertEquals(2,ReminderCatalog.groups(d,all,"GENERAL").inPlay.size());
      Assert.assertEquals("Evil Team",ReminderCatalog.groups(d,all,"is EVIL").inPlay.get(0).text);
      Assert.assertEquals(1,ReminderCatalog.tokens(d,all,"is good").stream().filter(r->ReminderCatalog.generalKind(r)!=null).count());
    }
    GrimoireData.Reminder marker=ReminderCatalog.groups(d,false,"is good").inPlay.get(0);
    Assert.assertEquals("good",ReminderCatalog.generalKind(marker));Assert.assertEquals("",marker.roleId);
    ReminderCatalog.remember(d,marker);
    ReminderCatalog.remember(d,new GrimoireData.Reminder("IS GOOD","",marker.color));
    Assert.assertEquals(1,ReminderCatalog.recents(d,ReminderCatalog.tokens(d,true,"general"),"general").size());
    Assert.assertEquals("Good Team",ReminderCatalog.recents(d,ReminderCatalog.tokens(d,false,""),"").get(0).text);
    d.orphan.add(marker);Assert.assertTrue(d.save());d.validateBackup(d.fullJson());
    GrimoireData restored=new GrimoireData(c);
    Assert.assertEquals("Good Team",restored.orphan.get(0).text);Assert.assertEquals("",restored.orphan.get(0).roleId);
    Assert.assertEquals("good",ReminderCatalog.generalKind(restored.orphan.get(0)));
    GrimoireData.Reminder legacy=new GrimoireData.Reminder("Is evil","",marker.color);
    Assert.assertEquals("evil",ReminderCatalog.generalKind(legacy));Assert.assertEquals("Evil Team",ReminderCatalog.generalDisplay(legacy));
    Assert.assertEquals("Is evil",legacy.text);
    Assert.assertEquals(2,restored.customReminders.length());
 }
 @Test public void allGridModesDistinct(){
    for(int width:new int[]{260,300,411,480,620,840})for(float density:new float[]{1f,1.5f,2f})for(float ui:new float[]{.85f,1f,1.2f}){
      int px=Math.round(width*density);
      ReminderTrayStyle.Grid small=ReminderTrayStyle.grid(px,density,ui,0);
      ReminderTrayStyle.Grid medium=ReminderTrayStyle.grid(px,density,ui,1);
      ReminderTrayStyle.Grid large=ReminderTrayStyle.grid(px,density,ui,2);
      Assert.assertTrue(small.chipPx<medium.chipPx && medium.chipPx<large.chipPx);
      Assert.assertTrue(small.columns>=medium.columns && medium.columns>=large.columns);
      Assert.assertTrue(large.columns*large.chipPx<=px);
    }
 }
}
