package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.content.SharedPreferences;
import com.nocturne.towns.TownClient;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TownChatStoreMigration16Spec {
 @Test public void encryptedDraftReconciliationAndRestart(){
  Context c=RuntimeEnvironment.getApplication();
  SharedPreferences prefs=c.getSharedPreferences("towns-chat-ui-v1",Context.MODE_PRIVATE);
  prefs.edit().clear().commit();
  TownChatStore.KeyFactory old=TownChatStore.keyFactory;
  try{
   TownChatStore.keyFactory=ctx->new SecretKeySpec(new byte[32],"AES");
   UUID town=UUID.randomUUID(), other=UUID.randomUUID(), peer=UUID.randomUUID(), game=UUID.randomUUID();
   TownChatStore store=new TownChatStore(c);Assert.assertTrue(store.encryptedPersistenceAvailable());
   store.draft(town,"confidential message");
   Assert.assertEquals("confidential message", store.draft(town));
   Assert.assertNotNull(prefs.getString("draft."+town,null));
   Assert.assertTrue(prefs.getString("draft."+town,"").startsWith("gcm1:"));
   Assert.assertFalse(prefs.getAll().toString().contains("confidential message"));
   prefs.edit().putString("draft."+other,prefs.getString("draft."+town,"")).commit();
   Assert.assertEquals("",new TownChatStore(c).draft(other));
   TownChatStore.Outgoing row=store.begin(town,"pending secret",3);
   Assert.assertFalse(prefs.getAll().toString().contains("pending secret"));
   Assert.assertEquals(TownChatStore.SendState.SENDING,row.state());
   List<TownClient.ChatLine> history=List.of(new TownClient.ChatLine(3,peer,"They","old",false),new TownClient.ChatLine(4,peer,"You","pending secret",true));
   Assert.assertTrue(store.reconcile(town,history).isEmpty());
   Assert.assertEquals(1,store.outgoing(town).size());
   TownChatStore restarted=new TownChatStore(c);
   Assert.assertEquals("confidential message",restarted.draft(town));
   Assert.assertEquals(TownChatStore.SendState.UNCERTAIN,restarted.outgoing(town).get(0).state());
   Assert.assertEquals(1,restarted.reconcile(town,history).size());
   restarted.update(town,row.localId(),TownChatStore.SendState.ACCEPTED,4);
   Assert.assertTrue(restarted.reconcile(town,history).isEmpty());
   Assert.assertTrue(new TownChatStore(c).outgoing(town).isEmpty());
   Assert.assertEquals(3,restarted.seen(town,history));
   List<TownClient.ChatLine> newer=new ArrayList<>(history);newer.add(new TownClient.ChatLine(5,peer,"They","new",false));
   Assert.assertEquals(1,restarted.unread(town,newer));restarted.markSeen(town,newer);Assert.assertEquals(0,restarted.unread(town,newer));
   restarted.selection(town,game);Assert.assertEquals(game,new TownChatStore(c).selection(town));
   restarted.draft(town,"");Assert.assertFalse(prefs.contains("draft."+town));
  }finally{TownChatStore.keyFactory=old;prefs.edit().clear().commit();}
 }
}
