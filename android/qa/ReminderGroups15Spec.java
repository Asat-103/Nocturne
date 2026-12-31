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
    for(GrimoireData.Reminder r:grouped.inPlay)Assert.assertTrue(inPlay.contains(r.roleId));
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
