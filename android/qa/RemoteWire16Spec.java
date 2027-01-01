package com.nocturne.towns;
import static com.nocturne.towns.TownProtocol.*;
import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class RemoteWire16Spec {
 static UUID id(long n){return new UUID(0x4e4f435455524e45L,n);}
 static void fails(Throwing work)throws Exception{try{work.run();Assert.fail("invalid message accepted");}catch(IOException|IllegalArgumentException expected){}}
 interface Throwing{void run()throws Exception;}
 @Test public void exactTypedWireAndPublicBoundary()throws Exception{
  UUID req=id(1),town=id(2),game=id(3),token=id(4),peer=id(5);
  List<byte[]> records=new ArrayList<>();
  for(Command command:List.of(new JoinGame(game),new LeaveGame(game))){Request request=new Request(req,town,8,command);byte[] bytes=RemoteWire.command(request);records.add(bytes);Assert.assertEquals(request,RemoteWire.command(bytes));}
  fails(()->RemoteWire.command(new Request(req,town,8,new SetBag(game,9,List.of(new RoleSpec("imp","Imp",Team.DEMON)),"private"))));
  ClaimRequest claim=new ClaimRequest(req,town,8,game,token);byte[] key=new byte[60];new Random(42).nextBytes(key);byte[] claimBytes=RemoteWire.claim(claim,key);records.add(claimBytes);Assert.assertEquals(claim,RemoteWire.claim(claimBytes).request());Assert.assertArrayEquals(key,RemoteWire.claim(claimBytes).recipientKey());
  EventFrame update=new EventFrame(town,9,8,new ChatPosted(peer,"ordinary fixture"));byte[] event=RemoteWire.event(update);records.add(event);Assert.assertEquals(update,RemoteWire.event(event));
  byte[] sealed={1,2,3,4,5};Claimed receipt=new Claimed(game,token,9,8,15);byte[] reply=RemoteWire.reply(req,receipt,null,sealed,update);records.add(reply);RemoteWire.Response response=RemoteWire.reply(reply);Assert.assertEquals(receipt,response.receipt());Assert.assertArrayEquals(sealed,response.sealed());Assert.assertEquals(update,response.update());
  byte[] denied=RemoteWire.reply(req,null,Code.NOT_AUTHORIZED,null);records.add(denied);Assert.assertEquals(Code.NOT_AUTHORIZED,RemoteWire.reply(denied).error());
  fails(()->RemoteWire.reply(req,new Invitation(town,id(6),peer),null,null));
  fails(()->RemoteWire.reply(RemoteWire.reply(req,new Receipt(9,8,game,5),null,sealed)));
  TownView view=new TownView(town,"Fixture",8,9,List.of(new MemberView(peer,"Player",true)),Optional.empty(),List.of());CatchUp sync=new CatchUp(1,9,9,8,List.of(update));byte[] snap=RemoteWire.snapshot(view,sync);records.add(snap);RemoteWire.Snapshot decoded=RemoteWire.snapshot(snap);Assert.assertEquals(view,decoded.view());Assert.assertEquals(sync.events(),decoded.events());
  byte[] cursor=RemoteWire.sync(9);records.add(cursor);Assert.assertEquals(9,RemoteWire.sync(cursor));fails(()->RemoteWire.sync(Arrays.copyOf(cursor,cursor.length+1)));
  records.add(RemoteWire.hostNotice((GameView)null));
  MessageDigest md=MessageDigest.getInstance("SHA-256");for(byte[] record:records)md.update(record);try(PrintWriter p=new PrintWriter(new File(System.getProperty("probe.output"),"remote-wire-sha256.txt"),StandardCharsets.UTF_8)){p.println(HexFormat.of().formatHex(md.digest()));}
 }
 @Test public void reassemblyNeverCrossesAuthenticatedRoutesAndRejectsTampering()throws Exception{
  byte[] bytes=new byte[9000];new Random(229).nextBytes(bytes);
  RemoteWire.Message m=new RemoteWire.Message(RemoteWire.Kind.EVENT,id(1),id(2),new AuthorityStamp(id(3),1,id(4)),"receiver",bytes);
  List<String> packets=RemoteWire.packets(m);Assert.assertTrue(packets.size()>1);for(String p:packets)Assert.assertTrue(p.getBytes(StandardCharsets.UTF_8).length<=4096);
  RemoteWire.Assembler a=new RemoteWire.Assembler();Assert.assertTrue(a.accept("route-a",packets.get(0)).isEmpty());for(int i=1;i<packets.size();i++)Assert.assertTrue(a.accept("route-b",packets.get(i)).isEmpty());
  Assert.assertArrayEquals(bytes,a.accept("route-b",packets.get(0)).orElseThrow().body());Optional<RemoteWire.Message> complete=Optional.empty();for(int i=1;i<packets.size();i++)complete=a.accept("route-a",packets.get(i));Assert.assertArrayEquals(bytes,complete.orElseThrow().body());
  RemoteWire.Assembler duplicate=new RemoteWire.Assembler();Assert.assertTrue(duplicate.accept("route",packets.get(0)).isEmpty());Assert.assertTrue(duplicate.accept("route",packets.get(0)).isEmpty());JSONObject bad=new JSONObject(packets.get(0).substring(RemoteWire.PREFIX.length()));bad.put("target","mismatched");fails(()->duplicate.accept("route",RemoteWire.PREFIX+bad));
  RemoteWire.Assembler tamper=new RemoteWire.Assembler();JSONObject chunk=new JSONObject(packets.get(0).substring(RemoteWire.PREFIX.length()));byte[] content=Base64.getUrlDecoder().decode(chunk.getString("data"));content[0]^=1;chunk.put("data",Base64.getUrlEncoder().withoutPadding().encodeToString(content));tamper.accept("route",RemoteWire.PREFIX+chunk);for(int i=1;i<packets.size()-1;i++)tamper.accept("route",packets.get(i));fails(()->tamper.accept("route",packets.get(packets.size()-1)));
  fails(()->new RemoteWire.Assembler().accept(null,packets.get(0)));
  fails(()->RemoteWire.packets(new RemoteWire.Message(RemoteWire.Kind.EVENT,id(7),id(2),null,null,new byte[RemoteWire.MAX_PLAIN+1])));
 }
}
