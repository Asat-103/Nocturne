package com.nocturne.towns.transport;
import com.nocturne.towns.*;
import static com.nocturne.towns.TownProtocol.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Actual localhost TLS transport and remote client; no external relay or device radio. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class RemoteClient18Spec {
 static <T>T get(CompletableFuture<T> f)throws Exception{return f.get(65,TimeUnit.SECONDS);}
 static void waitFor(Callable<Boolean> c,String label)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(65);while(System.nanoTime()<end){try{if(c.call())return;}catch(Failure|IllegalStateException ignored){}Thread.sleep(80);}throw new AssertionError(label);}
 static class Identity implements NearbyLink.TlsIdentity{
  final SSLContext context;final byte[] pin;
  Identity(File folder)throws Exception{
   File p=new File(folder,"test.p12");String executable=System.getProperty("java.home")+File.separator+"bin"+File.separator+"keytool"+(System.getProperty("os.name").startsWith("Windows")?".exe":"");
   Process process=new ProcessBuilder(executable,"-genkeypair","-alias","fixture","-keyalg","EC","-groupname","secp256r1","-dname","CN=Fixture","-storetype","PKCS12","-keystore",p.getAbsolutePath(),"-storepass","testpass","-keypass","testpass","-validity","1").redirectErrorStream(true).start();process.getInputStream().readAllBytes();if(process.waitFor()!=0)throw new IOException("Fixture TLS identity generation failed");
   KeyStore store=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(p.toPath())){store.load(in,"testpass".toCharArray());}
   KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(store,"testpass".toCharArray());context=SSLContext.getInstance("TLS");context.init(km.getKeyManagers(),null,new SecureRandom());pin=NearbyLink.pinCertificate((X509Certificate)store.getCertificate("fixture"));Files.deleteIfExists(p.toPath());
  }
  public SSLContext context(){return context;}public byte[] pin(){return pin.clone();}public void close(){}
 }
 @Test public void fiveGuestsPrivateDrawCompleteAndArchive()throws Exception{
  File dir=Files.createTempDirectory("remote-client-fixture").toFile();InetAddress address=InetAddress.getByName("127.0.0.1");var hp=NearbyTownPort.host(NearbyLink.Endpoint.of(address,8),new ServerSocket(0,50,address),new Identity(dir),NearbyLink.RadioHint.lan());
  var host=RemoteTownClient.open(new File(dir,"host"),"ST",hp);List<RemoteTownClient> guests=new ArrayList<>();List<UUID> towns=new ArrayList<>();
  try{
   get(host.connectAsync(true));UUID ht=get(host.createTownAsync("Fixture")).townId();
   for(int i=0;i<5;i++){var guest=RemoteTownClient.open(new File(dir,"guest"+i),"Guest "+i,NearbyTownPort.guest(Socket::new));guests.add(guest);get(guest.connectAsync(true));get(guest.joinInviteAsync(get(host.inviteAsync(ht))));waitFor(()->!guest.listTowns().isEmpty(),"guest town");towns.add(guest.listTowns().get(0).townId());}
   waitFor(()->host.snapshot(ht).members().size()==6,"all five members");
   var roles=List.of(new RoleSpec("PRIVATE-A","Secret A",Team.TOWNSFOLK),new RoleSpec("PRIVATE-B","Secret B",Team.TOWNSFOLK),new RoleSpec("PRIVATE-C","Secret C",Team.TOWNSFOLK),new RoleSpec("PRIVATE-D","Secret D",Team.MINION),new RoleSpec("PRIVATE-E","Secret E",Team.DEMON));
   ScriptRef script=new ScriptRef("fixture","Fixture Script",ScriptKind.FULL,List.of());get(host.submitAsync(ht,new CreateGame("Fixture",script)));UUID game=host.snapshot(ht).pinnedGame().orElseThrow().gameId();
   for(int i=0;i<5;i++){var guest=guests.get(i);UUID town=towns.get(i);waitFor(()->guest.game(town,game).isPresent(),"guest game synced");guest.selectGame(town,game);get(guest.submitAsync(town,new JoinGame(game)));}
   waitFor(()->host.snapshot(ht).pinnedGame().orElseThrow().seats().size()==5,"seats joined");long rev=host.snapshot(ht).pinnedGame().orElseThrow().revision();get(host.submitAsync(ht,new LockGame(game,rev,5)));get(host.submitAsync(ht,new SetBag(game,host.snapshot(ht).pinnedGame().orElseThrow().revision(),roles,null)));get(host.submitAsync(ht,new PublishBag(game,host.snapshot(ht).pinnedGame().orElseThrow().revision())));
   for(int i=0;i<5;i++){var guest=guests.get(i);UUID town=towns.get(i);waitFor(()->guest.game(town,game).map(g->g.stage()==Stage.DRAWING).orElse(false)&&guest.digitalRevealAvailable(town,game),"draw visible and private route");guest.prepareVolatileReveal();}
   for(var guest:guests)waitFor(guest::isVolatileRevealPrepared,"warm role key");
   Set<String> shown=new HashSet<>();for(int i=0;i<5;i++){var guest=guests.get(i);UUID town=towns.get(i);UUID token=host.snapshot(ht).pinnedGame().orElseThrow().availableTokens().get(0);ClaimOutcome outcome=get(guest.claimAsync(town,game,token));Assert.assertTrue(outcome.reveal().isPresent());try(EphemeralReveal role=outcome.reveal().orElseThrow()){shown.add(new String(role.copyRoleId()));Assert.assertTrue(role.remainingMillis()<=7000);}guest.clearVolatileReveal();Assert.assertFalse(guest.snapshot(town).toString().contains("PRIVATE-"));}
   Assert.assertEquals(5,shown.size());get(host.submitAsync(ht,new StartGame(game,host.snapshot(ht).pinnedGame().orElseThrow().revision())));get(host.submitAsync(ht,new AdvancePhase(game,host.snapshot(ht).pinnedGame().orElseThrow().revision())));
   get(host.submitAsync(ht,new FinishGame(game,host.snapshot(ht).pinnedGame().orElseThrow().revision(),Winner.GOOD,false)));for(int i=0;i<5;i++){var guest=guests.get(i);UUID town=towns.get(i);waitFor(()->guest.gameHistory(town).stream().anyMatch(a->a.gameId().equals(game)),"archive synced");Assert.assertTrue(guest.gameHistory(town).stream().allMatch(a->a.publishedGrim().isEmpty()));}
  }finally{for(var g:guests)g.close();host.close();}
 }
}
