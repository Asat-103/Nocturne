package com.nocturne.towns;
import static com.nocturne.towns.TownProtocol.*;
import java.nio.file.Files;
import java.io.File;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class LocalTownMigration16Spec {
 @Test public void localIdentityAndGameResume()throws Exception{
  File root=Files.createTempDirectory("local-town-test").toFile();UUID identity,town;
  try(LocalTownClient c=LocalTownClient.open(new File(root,"real"),"Test host")){
   identity=c.peerId();Assert.assertFalse(c.isDemo());Assert.assertEquals("Test host",c.displayName());town=c.createTownAsync("My town").get().townId();Assert.assertEquals(1,c.listTowns().size());
   Assert.assertEquals("My town",c.snapshot(town).name());Assert.assertTrue(c.demoActors().isEmpty());try{c.switchDemoActor(identity);Assert.fail();}catch(Failure expected){Assert.assertEquals(Code.NOT_AUTHORIZED,expected.code());}
  }
  try(LocalTownClient c=LocalTownClient.open(new File(root,"real"),"Ignored name")){Assert.assertEquals(identity,c.peerId());Assert.assertEquals(town,c.listTowns().get(0).townId());}
  try{LocalTownClient.openDemo(new File(root,"real"),"Demo");Assert.fail("mode mismatch accepted");}catch(java.io.IOException expected){}
  UUID demoId,demoTown;
  try(LocalTownClient c=LocalTownClient.openDemo(new File(root,"demo"),"Demo host")){
   Assert.assertTrue(c.isDemo());Assert.assertEquals(8,c.demoActors().size());demoId=c.peerId();demoTown=c.createDemoTown("Demo town").townId();Assert.assertEquals(8,c.snapshot(demoTown).members().size());
   UUID second=c.demoActors().get(1).id();c.switchDemoActor(second);Assert.assertEquals(second,c.peerId());c.switchDemoActor(demoId);
  }
  try(LocalTownClient c=LocalTownClient.openDemo(new File(root,"demo"),"Ignored")){Assert.assertEquals(demoId,c.peerId());Assert.assertEquals(demoTown,c.listTowns().get(0).townId());}
 }
 @Test public void actorHandlesAndRoleFreePublicProjection(){
  InMemoryAuth auth=new InMemoryAuth();InMemoryAuth.Device d=auth.newDevice(" User ");Session s=auth.connect(d);Assert.assertEquals(d.peerId(),auth.require(s).id());auth.disconnect(s);try{auth.require(s);Assert.fail();}catch(Failure expected){Assert.assertEquals(Code.NOT_AUTHENTICATED,expected.code());}
  UUID game=UUID.randomUUID(),host=UUID.randomUUID(),peer=UUID.randomUUID();ScriptRef script=new ScriptRef("tb","TB",ScriptKind.FULL);
  GameView view=new GameView(game,host,"Game",script,Stage.PLAYING,1,9,Phase.DAY,1,List.of(new SeatView(peer,"Test player",true,false,true)),List.of(),List.of());
  RoleSpec role=new RoleSpec("imp","Imp",Team.DEMON);
  Assert.assertNull(TownGrimProjection.nextPublic(view,List.of(new TownGrimProjection.SeatState(peer,"Test player",false,false,role)),Phase.DAY,1));
  Assert.assertEquals(new SetSeatStatus(game,9,peer,false,true),TownGrimProjection.nextPublic(view,List.of(new TownGrimProjection.SeatState(peer,"Test player",true,true,null)),Phase.DAY,1));
  Assert.assertEquals(new SetPublicSeatName(game,9,peer,"Renamed"),TownGrimProjection.nextPublic(view,List.of(new TownGrimProjection.SeatState(peer,"Renamed",false,false,null)),Phase.DAY,1));
  Assert.assertEquals(new SetPublicPhase(game,9,Phase.NIGHT,2),TownGrimProjection.nextPublic(view,List.of(new TownGrimProjection.SeatState(peer,"Test player",false,false,null)),Phase.NIGHT,2));
 }
}
