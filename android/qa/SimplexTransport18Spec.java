package com.nocturne.towns.transport;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class SimplexTransport18Spec {
 @Test public void invitationAndMetadataStayBound()throws Exception{
  String url="simplex:/invitation#/?smp="+SimplexTransport.SMP+"/queue";
  Assert.assertTrue(SimplexTransport.allowedInvite(url));Assert.assertEquals("nocturne-town:"+url,SimplexTransport.extractInvite("<"+url+">"));
  Assert.assertFalse(SimplexTransport.allowedInvite(url+" "));Assert.assertFalse(SimplexTransport.allowedInvite(url+"/"+SimplexTransport.SMP+"/other"));
  Assert.assertFalse(SimplexTransport.allowedInvite(url.replace("taurix.net","example.com")));Assert.assertEquals("",SimplexTransport.extractInvite(url+" "+url+"2"));
  JSONObject member=new JSONObject().put("groupId",10).put("groupMemberId",2).put("memberId","authenticated").put("memberContactId",31).put("localDisplayName","Fixture").put("memberRole","member").put("memberStatus","connected");
  JSONObject info=new JSONObject().put("type","group").put("groupInfo",new JSONObject().put("groupId",10).put("membership",member));
  JSONObject msg=new JSONObject().put("chatDir",new JSONObject().put("type","groupRcv").put("groupMember",member)).put("meta",new JSONObject().put("itemId",9).put("itemTs","2026-01-01T00:00:00Z")).put("content",new JSONObject().put("type","rcvMsgContent").put("msgContent",new JSONObject().put("type","text").put("text","hello")));
  SimplexTransport.Inbound item=SimplexTransport.parseItem(info,msg);Assert.assertNotNull(item);Assert.assertEquals("authenticated",item.memberId());Assert.assertEquals(31,item.localContactId());Assert.assertTrue(item.incoming());Assert.assertEquals("received",item.deliveryState());
  msg.getJSONObject("chatDir").getJSONObject("groupMember").put("groupId",99);Assert.assertNull(SimplexTransport.parseItem(info,msg));
  member.put("blockedByAdmin",true);Assert.assertEquals("blocked",SimplexTransport.parseMember(member).status());
 }
 @Test public void orderedQueueNeverCrossesBarrier()throws Exception{
  ScheduledExecutorService pool=Executors.newSingleThreadScheduledExecutor();try{
   SimplexTransport.OrderedIo work=new SimplexTransport.OrderedIo(pool);List<String> order=Collections.synchronizedList(new ArrayList<>());CountDownLatch gate=new CountDownLatch(1);
   pool.execute(()->{try{gate.await();}catch(InterruptedException ex){Thread.currentThread().interrupt();}});
   work.publicWork(()->order.add("public"));work.direct(()->order.add("direct"));gate.countDown();pool.submit(()->{}).get(5,TimeUnit.SECONDS);Assert.assertEquals(List.of("direct","public"),order);
   order.clear();CountDownLatch second=new CountDownLatch(1);pool.execute(()->{try{second.await();}catch(InterruptedException ex){Thread.currentThread().interrupt();}});
   work.publicWork(()->order.add("public"));work.barrier(()->order.add("barrier"));work.direct(()->order.add("direct"));second.countDown();pool.submit(()->{}).get(5,TimeUnit.SECONDS);Assert.assertEquals(List.of("public","barrier","direct"),order);
  }finally{pool.shutdownNow();}
 }
}
