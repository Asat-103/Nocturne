package com.nocturne.towns;
import static com.nocturne.towns.TownProtocol.*;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.security.MessageDigest;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class Replica18Spec {
 static UUID id(long n){return new UUID(1,n);}static final UUID TOWN=id(1),OWNER=id(2),LOCAL=id(3);
 static final PublicTownReplica.AuthenticatedHost HOST=new PublicTownReplica.AuthenticatedHost(OWNER,new AuthorityStamp(id(4),1,id(5)));
 static TownView view(){return new TownView(TOWN,"Fixture",2,2,List.of(new MemberView(OWNER,"Owner",true),new MemberView(LOCAL,"Local",false)),Optional.empty(),List.of());}
 static EventFrame frame(long seq,DurableEvent payload){return new EventFrame(TOWN,seq,2,payload);}
 interface Action{void run()throws Exception;}
 static void rejected(Code code,Action work)throws Exception{try{work.run();Assert.fail("Expected "+code);}catch(Failure f){Assert.assertEquals(code,f.code());}}
 @Test public void publicReplicaDurableParity()throws Exception{
  File dir=Files.createTempDirectory("replica-fixture").toFile();
  PublicTownReplica.HostVerifier verify=(t,p,h)->t.equals(TOWN)&&p.equals(LOCAL)&&h.peerId().equals(OWNER);
  try(PublicTownReplica r=PublicTownReplica.open(dir,TOWN,LOCAL,verify)){
   rejected(Code.NOT_AUTHORIZED,()->r.bind(new PublicTownReplica.AuthenticatedHost(id(99),HOST.stamp()),view(),2));
   r.bind(HOST,view(),2);Assert.assertEquals(1,r.cursor());
   EventFrame two=frame(2,new MemberJoined(new MemberView(LOCAL,"Local",false)));
   Assert.assertEquals(PublicTownReplica.Ingest.APPLIED,r.ingest(HOST,two));
   EventFrame four=frame(4,new ChatPosted(OWNER,"four"));Assert.assertEquals(PublicTownReplica.Ingest.BUFFERED_GAP,r.ingest(HOST,four));
   EventFrame three=frame(3,new ChatPosted(LOCAL,"three"));Assert.assertEquals(PublicTownReplica.Ingest.APPLIED,r.ingest(HOST,three));Assert.assertEquals(4,r.cursor());
   Assert.assertEquals(PublicTownReplica.Ingest.DUPLICATE,r.ingest(HOST,four));rejected(Code.REPLICA_CONFLICT,()->r.ingest(HOST,frame(4,new ChatPosted(OWNER,"conflict"))));
   Request q=r.queueChat(id(6),"  hello  ");Assert.assertEquals(new SendChat("hello"),q.command());Assert.assertEquals(q,r.queueChat(id(6),"hello"));rejected(Code.REQUEST_CONFLICT,()->r.queueChat(id(6),"different"));
   Assert.assertEquals(List.of(q),r.queuedChat());
  }
  byte[] fixture=Files.readAllBytes(new File(dir,"public-replica.bin").toPath());
  try(PrintWriter out=new PrintWriter(new File(System.getProperty("probe.output"),"replica-sha.txt"))){out.println(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fixture)));}
  try(PublicTownReplica r=PublicTownReplica.open(dir,TOWN,LOCAL,verify)){
   Assert.assertEquals(4,r.cursor());Assert.assertEquals(3,r.history().size());Assert.assertEquals(1,r.queuedChat().size());Assert.assertTrue(r.acknowledgeChat(HOST,id(6),new Receipt(5,2,null,0)));
   r.revokeByAuthenticatedHost(HOST);Assert.assertTrue(r.snapshot().isEmpty());Assert.assertTrue(r.history().isEmpty());Assert.assertTrue(r.queuedChat().isEmpty());rejected(Code.REPLICA_REVOKED,()->r.queueChat(id(7),"after revoke"));
  }
  try(PublicTownReplica r=PublicTownReplica.open(dir,TOWN,LOCAL,verify)){Assert.assertTrue(r.revoked());Assert.assertTrue(r.snapshot().isEmpty());}
 }
}
