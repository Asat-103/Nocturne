package com.nocturne.towns.transport;
import android.content.Context;
import com.nocturne.towns.*;
import static com.nocturne.towns.TownProtocol.*;
import static com.nocturne.towns.TownGrimProjection.*;
import org.json.*;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.security.*;import javax.crypto.Mac;import javax.crypto.spec.SecretKeySpec;
import java.util.*;import java.util.concurrent.*;
/** One actual official native core + production model per process. Test-only JSON pipe, never logs private role/QR contents. */
public final class NativeGameWorker {
 final RemoteTownClient client;final SimplexTownPort port;final File home;final String name;final JSONArray catalog;
 NativeGameWorker(File home,String name,String roles)throws Exception{this.home=home;this.name=name;catalog=new JSONArray(Files.readString(Path.of(roles)));Context ctx=new Context(new File(home,"core"));port=new SimplexTownPort(ctx);client=RemoteTownClient.open(new File(home,"model"),name,port);}
 static <T>T get(CompletableFuture<T> f)throws Exception{return f.get(120,TimeUnit.SECONDS);}
 static void ck(boolean x,String tag){if(!x)throw new AssertionError(tag);}
 UUID id(JSONObject q,String k){return UUID.fromString(q.getString(k));}
 JSONObject role(String id)throws Exception{for(int i=0;i<catalog.length();i++){JSONObject r=catalog.getJSONObject(i);if(id.equals(r.optString("id")))return r;}throw new IllegalArgumentException("fixture role absent");}
 RoleSpec spec(String id,String marker)throws Exception{JSONObject o=role(id);return new RoleSpec(id,o.getString("name")+marker,Team.valueOf(o.getString("team").toUpperCase(Locale.ROOT)));}
 ScriptRef script()throws Exception{List<PublicCharacter> roster=new ArrayList<>();for(int i=0;i<catalog.length();i++){JSONObject r=catalog.getJSONObject(i);if("tb".equals(r.optString("edition")))roster.add(new PublicCharacter(r.getString("id"),r.getString("name"),r.getString("team"),r.getString("ability")));}ck(roster.size()>=20,"official roster");return new ScriptRef("tb","Trouble Brewing",ScriptKind.FULL,roster);}
 GameView game(UUID t,UUID g){return client.game(t,g).orElseThrow();}
 Receipt cmd(UUID t,Command c)throws Exception{return (Receipt)get(client.submitAsync(t,c));}
 JSONObject state(UUID t,UUID gid)throws Exception{
  JSONObject out=new JSONObject();out.put("townAlias",t.toString()).put("ownPeer",client.peerId(t).toString()).put("synced",client.isSynchronized(t));
  JSONArray members=new JSONArray();for(MemberView m:client.snapshot(t).members())members.put(new JSONObject().put("peer",m.peerId().toString()).put("name",m.displayName()).put("owner",m.owner()));out.put("members",members);
  JSONArray archives=new JSONArray();for(ArchiveView a:client.gameHistory(t))archives.put(new JSONObject().put("game",a.gameId().toString()).put("winner",a.winner().name()).put("published",a.publishedGrim().isPresent()).put("publishedCount",a.publishedGrim().map(List::size).orElse(0)).put("count",a.playerCount()).put("cycle",a.finalCycle()));
  out.put("archives",archives);JSONArray live=new JSONArray();for(TownClient.GameSummary x:client.liveGames(t))live.put(new JSONObject().put("game",x.gameId().toString()).put("host",x.localHost()).put("title",x.title()).put("stage",x.stage().name()));out.put("live",live);
  if(gid!=null&&client.game(t,gid).isPresent()){
   GameView g=game(t,gid);JSONObject v=new JSONObject().put("id",g.gameId().toString()).put("st",g.storytellerId().toString()).put("revision",g.revision()).put("stage",g.stage().name()).put("phase",g.phase()==null?"":g.phase().name()).put("cycle",g.cycle()).put("locked",g.lockedCount()).put("script",g.script().title()).put("roster",g.script().roster().size()).put("host",client.canHost(t,gid)).put("ready",client.digitalRevealAvailable(t,gid)).put("current",client.isGameSynchronized(t,gid));JSONArray seats=new JSONArray(),slots=new JSONArray();
   for(SeatView s:g.seats())seats.put(new JSONObject().put("peer",s.peerId().toString()).put("name",s.displayName()).put("alive",s.alive()).put("vote",s.deadVoteAvailable()).put("claimed",s.claimed()));
   for(SlotView s:g.slots())slots.put(new JSONObject().put("number",s.number()).put("id",s.tokenId().toString()).put("claimed",s.claimed()));
   out.put("game",v.put("seats",seats).put("slots",slots));
  }
  return out;
 }
 static String digest(String data,String nonce)throws Exception{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(Base64.getDecoder().decode(nonce),"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));}
 static String digestRoles(Collection<String> ids,String nonce)throws Exception{List<String> sorted=new ArrayList<>(ids);Collections.sort(sorted);return digest(String.join("\n",sorted),nonce);}
 List<SeatState> grimSeats(UUID town,UUID gid,boolean privateRoles)throws Exception{GameView g=game(town,gid);Map<UUID,RoleSpec> roles=new HashMap<>();if(privateRoles)for(PrivateSeat s:client.storytellerSnapshot(town,gid).assigned())roles.put(s.peerId(),s.role());List<SeatState> result=new ArrayList<>();for(SeatView s:g.seats())result.add(new SeatState(s.peerId(),s.displayName(),!s.alive(),s.deadVoteAvailable(),roles.get(s.peerId())));return result;}
 int publicProjection(UUID t,UUID g,List<SeatState> desired,Phase phase,int cycle)throws Exception{int n=0;for(;;){Command next=TownGrimProjection.nextPublic(game(t,g),desired,phase,cycle);if(next==null)return n;ck(++n<=30,"projection bound");cmd(t,next);}}
 Object run(JSONObject q)throws Exception{
  String op=q.getString("op");UUID t=q.has("town")?id(q,"town"):null,g=q.has("game")?id(q,"game"):null;
  switch(op){
   case "connect":get(client.connectAsync(true));return new JSONObject().put("status","local core ready");
   case "refresh":get(client.refreshAsync());return true;
   case "towns":{JSONArray a=new JSONArray();for(TownSummary x:client.listTowns())a.put(new JSONObject().put("alias",x.townId().toString()).put("name",x.name()));return a;}
   case "createTown":return get(client.createTownAsync(q.getString("name"))).townId().toString();
   case "topology":{JSONArray a=new JSONArray();for(TownNetworkPort.Group group:get(port.groups())){JSONArray members=new JSONArray();for(TownNetworkPort.Member m:get(port.members(group.id())))members.put(new JSONObject().put("member",m.memberId()).put("name",m.name()).put("status",m.status()).put("active",m.active()).put("ready",m.contactId()>0));a.put(new JSONObject().put("group",group.id()).put("name",group.name()).put("own",group.ownMemberId()).put("owner",group.owner()).put("members",members));}return a;}
   case "invite":{String raw=get(client.inviteAsync(t));String wrapped=AdapterInviteWorker.wrapper(raw),decoded=AdapterInviteWorker.decodeActualQr(wrapped);ck(raw.equals(SimplexTransport.extractInvite(decoded)),"QR roundtrip");return Base64.getEncoder().encodeToString(decoded.getBytes(StandardCharsets.UTF_8));}
   case "join":{String link=new String(Base64.getDecoder().decode(q.getString("invite")),StandardCharsets.UTF_8);get(client.joinInviteAsync(link));return true;}
   case "chat":{long item=get(client.sendChatTrackedAsync(t,q.getString("text")));ck(item>0,"actual core chat item");return item;}
   case "hasChat":return client.chatHistory(t).stream().anyMatch(x->x.text().equals(q.getString("text")));
   case "state":return state(t,g);
   case "createGame":return cmd(t,new CreateGame(q.getString("title"),script())).gameId().toString();
   case "joinGame":client.selectGame(t,g);cmd(t,new JoinGame(g));return true;
   case "cancel":cmd(t,new CancelGame(g,game(t,g).revision()));return true;
   case "directAudit":{var transportField=SimplexTownPort.class.getDeclaredField("transport");transportField.setAccessible(true);Object transport=transportField.get(port);var ioField=transport.getClass().getDeclaredField("io");ioField.setAccessible(true);ScheduledExecutorService io=(ScheduledExecutorService)ioField.get(transport);var coreField=transport.getClass().getDeclaredField("core");coreField.setAccessible(true);SimplexCore core=(SimplexCore)coreField.get(transport);Set<Long> contactIds=new HashSet<>();for(TownNetworkPort.Group group:get(port.groups()))for(TownNetworkPort.Member m:get(port.members(group.id())))if(m.contactId()>0)contactIds.add(m.contactId());return io.submit(()->{JSONArray result=new JSONArray();for(long contact:contactIds){JSONObject chat=core.expect("/_get chat @"+contact+" count=500","apiChat").getJSONObject("chat");JSONArray audit=WirePrivacyAudit.directTiming(chat.getJSONArray("chatItems"));for(int k=0;k<audit.length();k++)result.put(audit.getJSONObject(k));}return result;}).get(90,TimeUnit.SECONDS);}
   case "lock":cmd(t,new LockGame(g,game(t,g).revision(),5));return true;
   case "bag":{String marker=q.getString("marker");List<BagEntry> bag=new ArrayList<>();for(String role:new String[]{"chef","empath","washerwoman","poisoner","imp"})bag.add(new BagEntry(spec(role,marker),spec(role,"")));cmd(t,new SetPrivateBag(g,game(t,g).revision(),bag,""));PrivateGrim p=client.storytellerSnapshot(t,g);ck(p.selectedBag().size()==5&&p.standardSplit().townsfolk()==3&&p.standardSplit().minions()==1&&p.standardSplit().demons()==1,"bag standard 5-player composition");cmd(t,new PublishBag(g,game(t,g).revision()));return true;}
   case "prewarm":{client.prepareVolatileReveal();long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(!client.isVolatileRevealPrepared()&&System.nanoTime()<end)Thread.sleep(50);ck(client.isVolatileRevealPrepared(),"prewarmed volatile key");return true;}
   case "claim":{UUID token=id(q,"token");long tap=System.nanoTime();ClaimOutcome outcome=get(client.claimAsync(t,g,token));long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-tap);if(outcome.reveal().isPresent()){
     try(EphemeralReveal r=outcome.reveal().get()){char[] role=r.copyRoleId();try{ck(elapsed<=7000&&r.remainingMillis()>0,"strict timed reveal");String d=digest(new String(role),q.getString("nonce"));return new JSONObject().put("roleDigest",d).put("elapsedMs",elapsed).put("receipt",outcome.receipt().tokenId().toString());}finally{Arrays.fill(role,'\0');}}
    }return new JSONObject().put("noReveal",true).put("elapsedMs",elapsed);}
   case "replay":{try{ClaimOutcome out=get(client.claimAsync(t,g,id(q,"token")));if(out.reveal().isPresent()){out.reveal().get().close();return false;}return true;}catch(Exception ex){Throwable c=ex;while(c.getCause()!=null)c=c.getCause();return c instanceof Failure&&((Failure)c).code()==Code.ALREADY_CLAIMED;}}
   case "privateCheck":{PrivateGrim p=client.storytellerSnapshot(t,g);ck(p.assigned().size()==5&&p.assigned().stream().allMatch(PrivateSeat::revealConsumed),"five consumed assignments");JSONObject byPeer=new JSONObject();for(PrivateSeat x:p.assigned())byPeer.put(x.peerId().toString(),digest(x.shownRole().id(),q.getString("nonce")));return new JSONObject().put("count",5).put("actualDigest",digestRoles(p.assigned().stream().map(x->x.role().id()).toList(),q.getString("nonce"))).put("shownByPeer",byPeer);}
   case "denyPrivate":{try{client.storytellerSnapshot(t,g);return false;}catch(Failure expected){return expected.code()==Code.NOT_AUTHORIZED;}}
   case "start":cmd(t,new StartGame(g,game(t,g).revision()));return true;
   case "grim":{String step=q.getString("step");List<SeatState> seats=grimSeats(t,g,false);int cycle=game(t,g).cycle();Phase phase=game(t,g).phase();
    if(step.equals("day1")){Collections.reverse(seats);for(int i=0;i<seats.size();i++){SeatState s=seats.get(i);seats.set(i,new SeatState(s.peerId(),"Seat "+(i+1),i==0,i==0,null));}phase=Phase.DAY;cycle=1;}
    else if(step.equals("night2")){SeatState s=seats.get(0);seats.set(0,new SeatState(s.peerId(),s.name(),true,false,null));phase=Phase.NIGHT;cycle=2;}
    else if(step.equals("day2")){SeatState s=seats.get(1);seats.set(1,new SeatState(s.peerId(),s.name(),true,true,null));phase=Phase.DAY;cycle=2;}
    else throw new IllegalArgumentException("fixture step");
    int updates=publicProjection(t,g,seats,phase,cycle);ck(updates>0,"normal Grim public projection");return updates;}
   case "swap":{List<SeatState> seats=grimSeats(t,g,true);SeatState a=seats.get(0),b=seats.get(1);seats.set(0,new SeatState(a.peerId(),a.name(),a.dead(),a.ghost(),b.role()));seats.set(1,new SeatState(b.peerId(),b.name(),b.dead(),b.ghost(),a.role()));long rev=game(t,g).revision(),seq=client.snapshot(t).sequence();int changes=0;for(;;){Command next=TownGrimProjection.nextPrivate(game(t,g),client.storytellerSnapshot(t,g),seats);if(next==null)break;ck(++changes<=2,"private swap bound");cmd(t,next);}ck(changes==2&&rev==game(t,g).revision()&&seq==client.snapshot(t).sequence(),"swap no public revision/event");return digestRoles(seats.stream().map(x->x.peerId()+":"+x.role().id()).toList(),q.getString("nonce"));}
   case "scan":{String marker=q.getString("marker");try(var paths=Files.walk(new File(home,"model").toPath())){for(Path file:paths.filter(Files::isRegularFile).toList())try{if(new String(Files.readAllBytes(file),StandardCharsets.ISO_8859_1).contains(marker))return false;}catch(NoSuchFileException atomicRename){}}return true;}
   case "historyAudit":{int total=0;for(TownNetworkPort.Group group:get(port.groups()))total+=WirePrivacyAudit.audit(get(port.history(group.id())),q.getString("marker"),g);return total;}
   case "finish":cmd(t,new FinishGame(g,game(t,g).revision(),Winner.valueOf(q.getString("winner")),q.getBoolean("publish")));return true;
   case "archiveDigest":{ArchiveView a=client.gameHistory(t).stream().filter(x->x.gameId().equals(g)).findFirst().orElseThrow();if(!a.publishedGrim().isPresent())return JSONObject.NULL;return digestRoles(a.publishedGrim().get().stream().map(x->x.peerId()+":"+x.roleId()).toList(),q.getString("nonce"));}
   case "close":return true;
  }
  throw new IllegalArgumentException("unknown fixture command");
 }
 public static void main(String[] args)throws Exception{
  NativeGameWorker w=new NativeGameWorker(new File(args[0]),args[1],args[2]);BufferedReader in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8));
  try{String line;while((line=in.readLine())!=null){JSONObject q=new JSONObject(line),result=new JSONObject().put("id",q.getInt("id"));boolean closing=q.getString("op").equals("close");try{Object r=w.run(q);result.put("ok",true).put("value",r==null?JSONObject.NULL:r);}catch(Throwable error){Throwable cause=error;while(cause.getCause()!=null)cause=cause.getCause();result.put("ok",false).put("category",cause.getClass().getSimpleName());if(cause instanceof Failure f)result.put("code",f.code().name());for(StackTraceElement frame:cause.getStackTrace())if(frame.getClassName().startsWith("com.nocturne")&&frame.getLineNumber()>0){result.put("at",frame.getClassName()+"."+frame.getMethodName()+":"+frame.getLineNumber());break;}result.put("diagnostics",w.port.diagnostics());}
   System.out.println("RPC:"+result);System.out.flush();if(closing)break;}}
  finally{w.client.close();Thread.sleep(1800);}
 }
}
