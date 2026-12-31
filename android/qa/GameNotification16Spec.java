package com.pocketgrimoire.v2.nativeapp;
import android.Manifest;
import android.app.*;
import android.content.Context;
import android.service.notification.StatusBarNotification;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GameNotification16Spec {
 @Test public void lockScreenNotificationHasNoRoleOrSeatData(){
  Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.data.resetGame();a.data.reduceMotion=true;
  GrimoireData.Player p=new GrimoireData.Player("Private test seat","imp","imp",true);
  p.notes="Secret test note";a.data.players.add(p);
  Assert.assertTrue(GameNotifier.permitted(a));
  GameNotifier.update(a,a.data);
  NotificationManager manager=a.getSystemService(NotificationManager.class);
  Notification n=null;
  for(StatusBarNotification entry:manager.getActiveNotifications())if(entry.getId()==GameNotifier.ID)n=entry.getNotification();
  Assert.assertNotNull(n);Assert.assertEquals(Notification.VISIBILITY_PRIVATE,n.visibility);
  Assert.assertNotNull(n.publicVersion);
  Assert.assertEquals("Nocturne",n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
  Assert.assertEquals("Game in progress",n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString());
  String all=n.extras.toString()+n.publicVersion.extras.toString();
  Assert.assertFalse(all.contains("Private test seat"));Assert.assertFalse(all.contains("Secret test note"));Assert.assertFalse(all.contains("Imp"));
  Assert.assertEquals(2,n.actions.length);
  GameNotifier.cancel(a);
  for(StatusBarNotification entry:manager.getActiveNotifications())Assert.assertNotEquals(GameNotifier.ID,entry.getId());
  a.finish();
 }
}
