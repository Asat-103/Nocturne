package com.nocturne.towns;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static com.nocturne.towns.TownProtocol.*;

/** Trusted in-person HTTP only. Unencrypted local transport is not protection against a hostile
 * nearby network or browser. Existing durable authority is the single source of game state. */
public final class BrowserGameHost implements TownClient {
 public interface Assets { byte[] read(String path)throws IOException; }
 public record GuestRequest(UUID id,String name,String pair){}
 private enum Admission { PENDING, APPROVED, DENIED }
 private static final SecureRandom RANDOM=new SecureRandom();
 private static final int MAX_BODY=4096,MAX_HEADER=8192,MAX_GUESTS=40;
 private static final String COOKIE="nocturne_guest";
 private static final class Auth implements AuthVerifier {
  final Map<UUID,Peer> peers=new HashMap<>();
  synchronized Session add(Peer p){Session s=new Session(UUID.randomUUID());peers.put(s.handle(),p);return s;}
  synchronized void remove(Session s){peers.remove(s.handle());}
  public synchronized Peer require(Session s){Peer p=s==null?null:peers.get(s.handle());if(p==null)throw new Failure(Code.NOT_AUTHENTICATED);return p;}
 }
 private static final class Guest {final UUID id=UUID.randomUUID();final String name;final String token; final String pair; final Peer peer; final UUID joinAttempt;final long created=System.nanoTime();long deniedAt;Session session;Admission state=Admission.PENDING;
  Guest(String n,UUID attempt){name=n;joinAttempt=attempt;token=credential();pair=String.format(Locale.ROOT,"%06d",RANDOM.nextInt(1_000_000));peer=new Peer(id,n);} }
 private final Auth auth=new Auth(); private final Peer storyteller;private final Session st;private final DurableTownService service;
 private final ServerSocket listener;private final InetAddress local;private final int prefix;private final String origin;private final Assets assets;private String invitation=credential();private long invitationStart=System.nanoTime();
 private final Map<String,Guest> guests=new LinkedHashMap<>();private final Map<UUID,Guest> requests=new LinkedHashMap<>();private UUID town;private long roundNumber;private UUID publishedTravellerGame;private Map<UUID,Boolean> publishedTravellerAlignment=Collections.emptyMap();private volatile boolean closed,listenerFailed;
 private ScriptRef pendingArtScript;private Map<String,byte[]> pendingPublicArt=Collections.emptyMap(),publicRoleArt=Collections.emptyMap();private UUID publicArtGame;
 /** Only host-selected, public script artwork. No private assignment or remote URL is accepted. */
 public synchronized void preparePublicRoleArt(ScriptRef script,Map<String,byte[]> images){if(closed||script==null||images==null||images.size()>120)throw new IllegalArgumentException("Invalid public role art");Set<String> allowed=new HashSet<>();for(PublicCharacter c:script.roster())allowed.add(c.id());Map<String,byte[]> validated=new LinkedHashMap<>();long total=0;for(Map.Entry<String,byte[]> entry:images.entrySet()){String id=entry.getKey();byte[] image=entry.getValue();if(id==null||!id.matches("[A-Za-z0-9_:-]{1,120}")||!allowed.contains(id)||!validRoleWebp(image))throw new IllegalArgumentException("Invalid public role art");total+=image.length;if(total>8L*1024*1024)throw new IllegalArgumentException("Public role art exceeds budget");validated.put(id,image.clone());}pendingArtScript=script;pendingPublicArt=Collections.unmodifiableMap(validated);}
 private static long little(byte[] raw,int start,int length){long x=0;for(int i=0;i<length;i++)x|=(long)(raw[start+i]&255)<<(8*i);return x;}
 private static boolean four(byte[] b,int at,String tag){if(at+4>b.length)return false;for(int i=0;i<4;i++)if(b[at+i]!=(byte)tag.charAt(i))return false;return true;}
 private static boolean iconDimensions(long w,long h){return w>0&&h>0&&w<=320&&h<=320;}
 private static boolean validRoleWebp(byte[] raw){if(raw==null||raw.length<24||raw.length>512*1024||!four(raw,0,"RIFF")||!four(raw,8,"WEBP")||little(raw,4,4)!=raw.length-8)return false;int offset=12,primary=0;boolean extended=false;while(offset+8<=raw.length){long length=little(raw,offset+4,4);int start=offset+8;if(length>raw.length-start||length+(length&1)>raw.length-start)return false;int next=start+(int)length+(int)(length&1);
  if(four(raw,offset,"VP8X")){if(extended||offset!=12||length!=10||(raw[start]&2)!=0||!iconDimensions(little(raw,start+4,3)+1,little(raw,start+7,3)+1))return false;extended=true;}
  else if(four(raw,offset,"VP8L")){if(length<5||(raw[start]&255)!=0x2f)return false;long bits=little(raw,start+1,4);if(!iconDimensions((bits&0x3fff)+1,((bits>>14)&0x3fff)+1))return false;primary++;}
  else if(four(raw,offset,"VP8 ")){if(length<10||(raw[start+3]&255)!=0x9d||(raw[start+4]&255)!=1||(raw[start+5]&255)!=0x2a||!iconDimensions(little(raw,start+6,2)&0x3fff,little(raw,start+8,2)&0x3fff))return false;primary++;}
  else if(four(raw,offset,"ANIM")||four(raw,offset,"ANMF"))return false;offset=next;
 }return offset==raw.length&&primary==1; }
 private Result publicArt(Http r,String id)throws Exception{synchronized(this){if(closed||town==null||publicArtGame==null)return err(404,"NOT_FOUND");Guest g=lookup(r);if(g==null||g.state!=Admission.APPROVED||g.session==null)return err(404,"NOT_FOUND");TownView v=service.snapshot(g.session,town);boolean allowed=v.pinnedGame().map(x->x.gameId().equals(publicArtGame)).orElse(false)||v.archivedGames().stream().anyMatch(x->x.gameId().equals(publicArtGame));byte[] bytes=allowed?publicRoleArt.get(id):null;return bytes==null?err(404,"NOT_FOUND"):new Result(200,"image/webp",bytes.clone(),null);}}
 // These controls belong to the current host/game only, never a persisted secret-role payload.
 public enum PublicPrompt {NONE,CLOSE_EYES,OPEN_EYES,NOMINATIONS,VOTING}
 private final long clockOrigin=System.nanoTime();
 private UUID controlsGame;private Stage controlsStage;private Phase controlsPhase;private int controlsCycle;
 private long phaseStartAt;private boolean nightSound;private PublicPrompt prompt=PublicPrompt.NONE;
 private long hostNow(){return Math.max(1L,1L+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-clockOrigin));}
 private void syncControls(GameView g){
  if(g==null){controlsGame=null;controlsStage=null;controlsPhase=null;controlsCycle=0;phaseStartAt=0;nightSound=false;prompt=PublicPrompt.NONE;return;}
  boolean newGame=!Objects.equals(controlsGame,g.gameId());
  if(newGame){controlsGame=g.gameId();nightSound=false;}
  if(newGame||controlsStage!=g.stage()||controlsPhase!=g.phase()||controlsCycle!=g.cycle()){
   controlsStage=g.stage();controlsPhase=g.phase();controlsCycle=g.cycle();if(g.stage()!=Stage.PLAYING||g.phase()==Phase.DAY)nightSound=false;
   phaseStartAt=g.stage()==Stage.PLAYING?hostNow():0;
   prompt=g.stage()!=Stage.PLAYING?PublicPrompt.NONE:g.phase()==Phase.NIGHT?PublicPrompt.CLOSE_EYES:PublicPrompt.OPEN_EYES;
  }
 }
 private GameView controlsFor(UUID game){if(town==null||closed)throw new Failure(Code.STALE_GAME);GameView g=service.snapshot(st,town).pinnedGame().orElseThrow(()->new Failure(Code.STALE_GAME));if(!g.gameId().equals(game))throw new Failure(Code.STALE_GAME);if(g.stage()!=Stage.PLAYING)throw new Failure(Code.WRONG_STAGE);syncControls(g);return g;}
 public synchronized String publicPrompt(UUID game){controlsFor(game);return prompt.name();}
 public synchronized boolean nightSoundEnabled(UUID game){controlsFor(game);return nightSound;}
 public synchronized void setPublicPrompt(UUID game,String value){controlsFor(game);PublicPrompt p;try{p=PublicPrompt.valueOf(value);}catch(RuntimeException e){throw new Failure(Code.INVALID_INPUT);}if(prompt!=p){prompt=p;notifyChanged();}}
 public synchronized void setNightSound(UUID game,boolean value){controlsFor(game);if(nightSound!=value){nightSound=value;notifyChanged();}}

 private volatile Runnable changed=()->{}; private final ExecutorService domain=Executors.newSingleThreadExecutor(r->daemon(r,"Nocturne-Browser-Authority"));
 private final ThreadPoolExecutor http=new ThreadPoolExecutor(4,16,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),r->daemon(r,"Nocturne-Browser-HTTP"));
 private final Set<Socket> connections=ConcurrentHashMap.newKeySet();private final Thread acceptor;
 private static Thread daemon(Runnable r,String n){Thread t=new Thread(r,n);t.setDaemon(true);return t;}
 private static String credential(){byte[] b=new byte[32];RANDOM.nextBytes(b);String s=Base64.getUrlEncoder().withoutPadding().encodeToString(b);Arrays.fill(b,(byte)0);return s;}
 private static boolean localAddress(InetAddress a){return a instanceof Inet4Address&&!a.isAnyLocalAddress()&&(a.isSiteLocalAddress()||a.isLinkLocalAddress()||a.isLoopbackAddress());}
 private boolean permitted(InetAddress a){if(!localAddress(a)||a.isLoopbackAddress()!=local.isLoopbackAddress())return false;byte[] x=a.getAddress(),y=local.getAddress();for(int bit=0;bit<prefix;bit++)if(((x[bit/8]^y[bit/8])&(1<<(7-bit%8)))!=0)return false;return true;}
 private BrowserGameHost(File dir,String name,ServerSocket socket,int networkPrefix,Assets a)throws IOException{
  listener=Objects.requireNonNull(socket);local=socket.getInetAddress();prefix=networkPrefix;assets=Objects.requireNonNull(a);
  if(!socket.isBound()||socket.isClosed()||!localAddress(local)||prefix<8||prefix>32)throw new IOException("Browser bridge requires exact local address and prefix");
  origin="http://"+local.getHostAddress()+":"+socket.getLocalPort();storyteller=new Peer(UUID.randomUUID(),label(name));st=auth.add(storyteller);
  service=DurableTownService.open(dir,auth);acceptor=daemon(this::accept,"Nocturne-Browser-Listener");acceptor.start();
 }
 public static BrowserGameHost open(File dir,String name,ServerSocket local,int prefix,Assets assets)throws IOException{return new BrowserGameHost(dir,name,local,prefix,assets);}
 public synchronized String url(){if(System.nanoTime()-invitationStart>TimeUnit.HOURS.toNanos(4)){invitation=credential();invitationStart=System.nanoTime();}return origin+"/#join="+invitation;}
 public UUID peerId(){return storyteller.id();}public String displayName(){return storyteller.displayName();}
 public synchronized List<TownSummary> listTowns(){return service.listTowns(st);}
 public synchronized TownView snapshot(UUID t){return service.snapshot(st,t);}
 public synchronized CatchUp catchUp(UUID t,long after,int max){return service.catchUp(st,t,after,max);}
 public synchronized PrivateGrim storytellerSnapshot(UUID t,UUID game){return service.storytellerSnapshot(st,t,game);}
 public synchronized List<GuestRequest> pendingGuests(){pruneGuests();List<GuestRequest> out=new ArrayList<>();for(Guest g:requests.values())if(g.state==Admission.PENDING)out.add(new GuestRequest(g.id,g.name,g.pair));return Collections.unmodifiableList(out);}
 public synchronized boolean localConnectionReady(){return !closed&&!listenerFailed&&!listener.isClosed();}
 public boolean isRemote(){return true;}public String status(){return localConnectionReady()?"Nearby browser table":"Nearby table closed";}
 public void onChanged(Runnable cb){changed=cb==null?()->{}:cb;}private void notifyChanged(){try{changed.run();}catch(RuntimeException ignored){}}
 private <T> CompletableFuture<T> task(Callable<T> f){CompletableFuture<T> out=new CompletableFuture<>();try{domain.execute(()->{try{out.complete(f.call());}catch(Exception e){out.completeExceptionally(e);}});}catch(RuntimeException e){out.completeExceptionally(e);}return out;}
 private Reply command(Session s,UUID t,Command c,UUID req){long epoch=c instanceof CreateTown||c instanceof AcceptInvite?0:service.snapshot(s,t).membershipEpoch();return service.submit(s,new Request(req,t,epoch,c));}
 public CompletableFuture<TownCreated> createTownAsync(String name){return task(()->{synchronized(this){if(town!=null)throw new Failure(Code.GAME_PINNED);TownCreated made=(TownCreated)command(st,null,new CreateTown(name),UUID.randomUUID());town=made.townId();notifyChanged();return made;}});}
 public CompletableFuture<Reply> submitAsync(UUID t,Command c){return task(()->{synchronized(this){if(c instanceof SendChat||c instanceof InviteMember||c instanceof AcceptInvite)throw new Failure(Code.NOT_AUTHORIZED);Map<UUID,Boolean> alignments=Collections.emptyMap();if(c instanceof FinishGame finish&&finish.publishGrim()){Map<UUID,Boolean> chosen=new LinkedHashMap<>();for(TravellerInfo tr:service.storytellerTravellers(st,t,finish.gameId()))chosen.put(tr.peerId(),tr.evil());alignments=chosen;}
   Reply r=command(st,t,c,UUID.randomUUID());if(c instanceof FinishGame finish){publishedTravellerGame=finish.publishGrim()?finish.gameId():null;publishedTravellerAlignment=finish.publishGrim()?alignments:Collections.emptyMap();}
   if(c instanceof CreateGame create){publishedTravellerGame=null;publishedTravellerAlignment=Collections.emptyMap();roundNumber++;GameView newGame=service.snapshot(st,t).pinnedGame().orElseThrow();publicArtGame=newGame.gameId();publicRoleArt=Objects.equals(pendingArtScript,create.script())?pendingPublicArt:Collections.emptyMap();pendingArtScript=null;pendingPublicArt=Collections.emptyMap();int max=newGame.script().kind()==ScriptKind.TEENSYVILLE?7:20;for(Guest guest:guests.values()){if(guest.state!=Admission.APPROVED||guest.session==null)continue;if(service.snapshot(st,t).pinnedGame().orElseThrow().seats().size()>=max)break;command(guest.session,t,new JoinGame(newGame.gameId()),UUID.randomUUID());}}
   syncControls(service.snapshot(st,t).pinnedGame().orElse(null));notifyChanged();return r;}});}
 public CompletableFuture<ClaimOutcome> claimAsync(UUID t,UUID game,UUID slot){return task(()->{throw new Failure(Code.NOT_AUTHORIZED);});}
 public void clearVolatileReveal(){} public CompletableFuture<String> inviteAsync(UUID t){return task(()->url());}
 private Guest pending(UUID id){Guest g=requests.get(id);if(g==null||g.state!=Admission.PENDING||town==null)throw new Failure(Code.INVALID_INPUT);return g;}
 private void admit(Guest g){g.session=auth.add(g.peer);Invitation inv=(Invitation)command(st,town,new InviteMember(g.peer.id()),UUID.randomUUID());command(g.session,town,new AcceptInvite(inv.inviteId()),UUID.randomUUID());}
 private void rollbackAdmission(Guest g){try{command(st,town,new RemoveMember(g.peer.id()),UUID.randomUUID());}catch(RuntimeException ignored){}if(g.session!=null)auth.remove(g.session);g.session=null;}
 private void approved(Guest g){g.state=Admission.APPROVED;requests.remove(g.id);}
 public CompletableFuture<Void> approve(UUID id){return task(()->{synchronized(this){Guest g=pending(id);GameView game=service.snapshot(st,town).pinnedGame().orElse(null);if(game!=null&&game.stage()!=Stage.JOINING)throw new Failure(Code.WRONG_STAGE);if(game!=null&&game.seats().size()>=(game.script().kind()==ScriptKind.TEENSYVILLE?7:20))throw new Failure(Code.PLAYER_LIMIT);try{admit(g);if(game!=null)command(g.session,town,new JoinGame(game.gameId()),UUID.randomUUID());approved(g);}catch(RuntimeException e){rollbackAdmission(g);throw e;}finally{notifyChanged();}return null;}});}
 public CompletableFuture<Void> approveTraveller(UUID id,UUID game,PublicCharacter role,boolean evil){return task(()->{synchronized(this){Guest g=pending(id);GameView active=controlsFor(game);if(active.seats().size()>=20)throw new Failure(Code.PLAYER_LIMIT);if(role==null||!"traveller".equalsIgnoreCase(role.team()))throw new Failure(Code.INVALID_INPUT);try{admit(g);GameView latest=controlsFor(game);command(st,town,new AddTraveller(game,latest.revision(),g.id,role,evil),UUID.randomUUID());approved(g);}catch(RuntimeException e){rollbackAdmission(g);throw e;}finally{notifyChanged();}return null;}});}
 public CompletableFuture<Void> removeTraveller(UUID game,UUID peer){return task(()->{synchronized(this){GameView active=controlsFor(game);command(st,town,new RemoveTraveller(game,active.revision(),peer),UUID.randomUUID());notifyChanged();return null;}});}
 public synchronized List<TravellerInfo> travellerInfo(UUID game){controlsFor(game);return service.storytellerTravellers(st,town,game);}
 public synchronized List<MemberView> meetupMembers(){return town==null?Collections.emptyList():service.snapshot(st,town).members();}
 /** Remove an ordinary member between games or from unlocked round seating only. */
 public CompletableFuture<Void> removeGuest(UUID id){return task(()->{synchronized(this){Guest guest=guests.values().stream().filter(g->g.id.equals(id)&&g.state==Admission.APPROVED).findFirst().orElseThrow(()->new Failure(Code.INVALID_INPUT));GameView active=service.snapshot(st,town).pinnedGame().orElse(null);if(active!=null){if(active.stage()!=Stage.JOINING)throw new Failure(Code.WRONG_STAGE);if(active.seats().stream().anyMatch(s->s.peerId().equals(id)))command(guest.session,town,new LeaveGame(active.gameId()),UUID.randomUUID());}command(st,town,new RemoveMember(id),UUID.randomUUID());auth.remove(guest.session);guest.session=null;markDenied(guest);notifyChanged();return null;}});}
 public CompletableFuture<Void> deny(UUID id){return task(()->{synchronized(this){Guest g=requests.get(id);if(g==null||g.state!=Admission.PENDING)throw new Failure(Code.INVALID_INPUT);markDenied(g);notifyChanged();return null;}});}
 private void markDenied(Guest g){g.state=Admission.DENIED;g.deniedAt=System.nanoTime();requests.remove(g.id);if(guests.size()>MAX_GUESTS*2){Guest oldest=null;for(Guest x:guests.values())if(x.state==Admission.DENIED&&(oldest==null||x.deniedAt<oldest.deniedAt))oldest=x;if(oldest!=null)guests.remove(oldest.token);}}
 private void pruneGuests(){long now=System.nanoTime();Iterator<Guest> it=guests.values().iterator();while(it.hasNext()){Guest g=it.next();if(g.state==Admission.PENDING&&now-g.created>TimeUnit.MINUTES.toNanos(5)){g.state=Admission.DENIED;g.deniedAt=now;requests.remove(g.id);}if(g.state==Admission.DENIED&&now-g.deniedAt>TimeUnit.MINUTES.toNanos(1)){requests.remove(g.id);it.remove();}}}
 private int activeGuests(){int n=0;for(Guest g:guests.values())if(g.state!=Admission.DENIED)n++;return n;}
 private static String label(String n){n=n==null?"":n.trim();if(n.isEmpty()||n.length()>48||n.chars().anyMatch(Character::isISOControl))throw new Failure(Code.INVALID_INPUT);return n;}
 private void accept(){while(!closed)try{Socket s=listener.accept();if(!permitted(s.getInetAddress())){s.close();continue;}s.setSoTimeout(8000);connections.add(s);try{http.execute(()->{try(Socket c=s){serve(c);}catch(Exception ignored){}finally{connections.remove(s);}});}catch(RejectedExecutionException e){connections.remove(s);s.close();}}catch(IOException e){if(!closed){listenerFailed=true;notifyChanged();}break;}}
 private record Http(String method,String path,Map<String,String> headers,byte[] body){}
 private static String line(InputStream in,int limit)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(int n=0;n<limit;n++){int c=in.read();if(c<0)throw new EOFException();if(c=='\r'){if(in.read()!='\n')throw new IOException();return b.toString("US-ASCII");}if(c<32||c>126)throw new IOException();b.write(c);}throw new IOException();}
 private Http request(InputStream in)throws IOException{String[] r=line(in,1024).split(" ",-1);if(r.length!=3||!(r[0].equals("GET")||r[0].equals("POST"))||!r[2].equals("HTTP/1.1")||(!r[1].matches("/[A-Za-z0-9_./-]{0,256}")&&!r[1].matches("/assets/characters/public/[A-Za-z0-9_:-]{1,120}\\.webp"))||r[1].contains("..")||r[1].contains("//"))throw new IOException();Map<String,String> h=new HashMap<>();int total=0;while(true){String v=line(in,2048);if(v.isEmpty())break;total+=v.length();if(total>MAX_HEADER)throw new IOException();int p=v.indexOf(':');if(p<=0)throw new IOException();String k=v.substring(0,p).toLowerCase(Locale.ROOT),value=v.substring(p+1).trim();if(!k.matches("[a-z0-9-]+")||h.put(k,value)!=null)throw new IOException();}if(!origin.substring(7).equals(h.get("host"))||h.containsKey("transfer-encoding"))throw new IOException();int count=0;try{if(h.containsKey("content-length"))count=Integer.parseInt(h.get("content-length"));}catch(NumberFormatException e){throw new IOException();}if(count<0||count>MAX_BODY||r[0].equals("GET")&&count!=0)throw new IOException();byte[] b=new byte[count];new DataInputStream(in).readFully(b);return new Http(r[0],r[1],h,b);}
 private static JSONObject obj(Object... kv)throws JSONException{JSONObject x=new JSONObject();for(int i=0;i<kv.length;i+=2)x.put((String)kv[i],kv[i+1]);return x;}
 private static final class Result { final int status;final String type;final byte[] data;final String cookie;Result(int s,String t,byte[] d,String c){status=s;type=t;data=d;cookie=c;} }
 private static Result json(int status,JSONObject value,String cookie){return new Result(status,"application/json; charset=utf-8",value.toString().getBytes(StandardCharsets.UTF_8),cookie);}
 private static Result err(int status,String code)throws JSONException{return json(status,obj("status","error","code",code),null);}
 private Guest lookup(Http r){String c=r.headers.get("cookie");if(c==null||c.length()>2048)return null;String match=null;for(String x:c.split(";")){String s=x.trim();if(s.startsWith(COOKIE+"=")){if(match!=null)return null;match=s.substring(COOKIE.length()+1);}}return match==null||!match.matches("[A-Za-z0-9_-]{43}")?null:guests.get(match);}
 private void serve(Socket s)throws IOException{BufferedInputStream in=new BufferedInputStream(s.getInputStream());Http r;Result result;try{r=request(in);result=route(r);}catch(Failure e){try{result=err(409,e.code().name());}catch(JSONException fail){return;}}catch(Exception e){try{result=err(400,"INVALID_REQUEST");}catch(JSONException fail){return;}}OutputStream out=s.getOutputStream();String reason=result.status==200?"OK":result.status==404?"Not Found":result.status==403?"Forbidden":result.status==409?"Conflict":result.status==429?"Too Many Requests":"Bad Request";String h="HTTP/1.1 "+result.status+" "+reason+"\r\nContent-Type: "+result.type+"\r\nContent-Length: "+result.data.length+"\r\nConnection: close\r\nCache-Control: no-store, no-cache, must-revalidate, max-age=0\r\nPragma: no-cache\r\nExpires: 0\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; connect-src 'self'; font-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'\r\nPermissions-Policy: camera=(), microphone=(), geolocation=()\r\n";if(result.cookie!=null)h+="Set-Cookie: "+COOKIE+"="+result.cookie+"; HttpOnly; SameSite=Strict; Path=/"+(result.cookie.isEmpty()?"; Max-Age=0":"; Max-Age=43200")+"\r\n";try{out.write((h+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(result.data);out.flush();}finally{Arrays.fill(result.data,(byte)0);}}
 private Result route(Http r)throws Exception{
  if(!r.path.startsWith("/api/")){if(!r.method.equals("GET"))return err(403,"NOT_ALLOWED");String p=r.path.equals("/")?"index.html":r.path.substring(1);if(p.matches("assets/characters/public/[A-Za-z0-9_:-]{1,120}\\.webp"))return publicArt(r,p.substring("assets/characters/public/".length(),p.length()-5));if(p.matches("assets/script-logo/[a-f0-9-]{36}\\.png")){UUID requested=UUID.fromString(p.substring(19,p.length()-4));synchronized(this){if(town==null)return err(404,"NOT_FOUND");TownView v=service.snapshot(st,town);UUID current=v.pinnedGame().map(GameView::gameId).orElseGet(()->v.archivedGames().isEmpty()?null:v.archivedGames().get(v.archivedGames().size()-1).gameId());if(!requested.equals(current))return err(404,"NOT_FOUND");}p="assets/script-logo.png";}if(!(p.equals("index.html")||p.equals("app.js")||p.equals("night-audio.js")||p.equals("style.css")||p.equals("assets/script-logo.png")||p.equals("assets/community/ccc-parchment.png")||p.matches("assets/characters/[A-Za-z0-9_-]{1,128}\\.webp")||p.matches("assets/token/(background-img|character-token-noise|clockface|shroud)\\.webp")||p.equals("assets/fonts/Metamorphous.woff2")||p.matches("assets/editions/(tb_logo|bmr_logo|snv_logo|taf_logo)\\.webp")))return err(404,"NOT_FOUND");byte[] data=assets.read(p);if(data==null||data.length>8*1024*1024)return err(404,"NOT_FOUND");String type=p.endsWith(".html")?"text/html; charset=utf-8":p.endsWith(".js")?"text/javascript; charset=utf-8":p.endsWith(".css")?"text/css; charset=utf-8":p.endsWith(".png")?"image/png":p.endsWith(".webp")?"image/webp":p.endsWith(".svg")?"image/svg+xml":p.endsWith(".woff2")?"font/woff2":"image/jpeg";return new Result(200,type,data.clone(),null);}
  if(r.method.equals("POST")){if(!origin.equals(r.headers.get("origin"))||!"1".equals(r.headers.get("x-nocturne-request"))||!r.headers.getOrDefault("content-type","").split(";")[0].trim().equals("application/json"))return err(403,"ORIGIN_REQUIRED");}
  synchronized(this){if(closed)return err(403,"CLOSED");pruneGuests();Guest g=lookup(r);
   if(r.method.equals("POST")&&r.path.equals("/api/join")){
    // Existing authenticated browser never creates a duplicate request on reload.
    if(g!=null&&g.state!=Admission.DENIED)return json(200,state(g),null);
    if(town==null)return err(409,"WRONG_STAGE");
    JSONObject b=new JSONObject(new String(r.body,StandardCharsets.UTF_8));
    boolean retry=b.has("attempt");
    if(b.length()!=(retry?3:2)||!invitation.equals(b.optString("capability"))||System.nanoTime()-invitationStart>TimeUnit.HOURS.toNanos(4))return err(403,"INVITE_INVALID");
    String name=label(b.getString("name"));UUID attempt=null;
    if(retry){try{attempt=UUID.fromString(b.getString("attempt"));if(!attempt.toString().equalsIgnoreCase(b.getString("attempt"))||attempt.version()!=4||attempt.variant()!=2)throw new IllegalArgumentException();}catch(RuntimeException e){return err(400,"INVALID_REQUEST");}
     // A lost HTTP join response can be recovered by the SAME in-memory random
     // attempt. Neither name nor the shared QR alone grants an existing seat.
     for(Guest prior:guests.values())if(attempt.equals(prior.joinAttempt)){
      if(!name.equals(prior.name)||prior.state==Admission.DENIED)return err(403,"JOIN_RETRY_INVALID");
      return json(200,state(prior),prior.token);
     }
    }
    if(activeGuests()>=MAX_GUESTS)return err(429,"TABLE_FULL");
    if(g!=null&&g.state==Admission.DENIED)guests.remove(g.token);
    Guest fresh=new Guest(name,attempt);guests.put(fresh.token,fresh);requests.put(fresh.id,fresh);notifyChanged();return json(200,obj("status","pending","pair",fresh.pair),fresh.token);
   }
   if(g==null){if(r.method.equals("GET")&&r.path.equals("/api/state"))return json(200,obj("status","unjoined"),null);return err(403,"NOT_AUTHENTICATED");}
   if(r.method.equals("GET")&&r.path.equals("/api/state")){if(g.state==Admission.DENIED){guests.remove(g.token);return json(200,obj("status","denied","pair",g.pair),"");}return json(200,state(g),null);}
   if(g.state!=Admission.APPROVED||g.session==null)return err(403,"NOT_APPROVED");
   if(r.method.equals("POST")&&r.path.equals("/api/claim")){JSONObject b=new JSONObject(new String(r.body,StandardCharsets.UTF_8));if(b.length()!=3)return err(400,"INVALID_REQUEST");UUID game=UUID.fromString(b.getString("game")),slot=UUID.fromString(b.getString("slot")),req=UUID.fromString(b.getString("requestId"));GameView active=service.snapshot(g.session,town).pinnedGame().orElseThrow(()->new Failure(Code.STALE_GAME));if(!active.gameId().equals(game))throw new Failure(Code.STALE_GAME);if(active.stage()!=Stage.DRAWING)throw new Failure(Code.WRONG_STAGE);ClaimOutcome c=service.claimStamped(g.session,service.stamp(),new ClaimRequest(req,town,service.snapshot(g.session,town).membershipEpoch(),game,slot));notifyChanged();JSONObject result=obj("status","claimed");if(c.reveal().isPresent())try(EphemeralReveal reveal=c.reveal().get()){long remaining=reveal.remainingMillis();if(remaining>0){char[] id=reveal.copyRoleId(),name=reveal.copyRoleLabel();try{result.put("role",obj("id",new String(id),"name",new String(name),"team",reveal.team().name())).put("remainingMs",reveal.remainingMillis());}finally{Arrays.fill(id,'\0');Arrays.fill(name,'\0');}}}return json(200,result,null);}
   return err(404,"NOT_FOUND");
  }
 }
 private JSONObject state(Guest g)throws Exception{JSONObject x=obj("status",g.state.name().toLowerCase(Locale.ROOT),"pair",g.pair);if(g.state!=Admission.APPROVED||g.session==null)return x;TownView v=service.snapshot(g.session,town);x.put("ownPeer",g.id.toString());x.put("town",town.toString()).put("round",roundNumber).put("sequence",v.sequence());if(v.pinnedGame().isPresent()){GameView active=v.pinnedGame().get();syncControls(active);JSONObject game=publicGame(active);if(active.stage()==Stage.PLAYING){Map<UUID,TravellerInfo> travellers=new HashMap<>();for(TravellerInfo info:service.storytellerTravellers(st,town,active.gameId()))travellers.put(info.peerId(),info);JSONArray seats=game.getJSONArray("seats");for(int i=0;i<seats.length();i++){JSONObject seat=seats.getJSONObject(i);TravellerInfo tr=travellers.get(UUID.fromString(seat.getString("peer")));if(tr!=null){PublicCharacter role=tr.character();seat.put("traveller",obj("id",role.id(),"name",role.name(),"ability",role.ability(),"team","traveller"));}}}game.put("prompt",prompt.name());game.put("phaseStartAt",phaseStartAt);game.put("nightSound",active.stage()==Stage.PLAYING&&nightSound);x.put("game",game);}else {syncControls(null);if(!v.archivedGames().isEmpty())x.put("archive",archive(v.archivedGames().get(v.archivedGames().size()-1)));}x.put("hostNow",hostNow());return x;}
 private JSONObject script(ScriptRef s,UUID game)throws JSONException{JSONArray roster=new JSONArray();for(PublicCharacter c:s.roster()){JSONObject role=obj("id",c.id(),"name",c.name(),"team",c.team(),"ability",c.ability());if(Objects.equals(game,publicArtGame)&&publicRoleArt.containsKey(c.id()))role.put("localArt",true);roster.put(role);}return obj("id",s.id(),"title",s.title(),"kind",s.kind().name(),"roster",roster);}
 private static JSONArray seats(List<SeatView> seats)throws JSONException{JSONArray a=new JSONArray();for(SeatView s:seats)a.put(obj("peer",s.peerId().toString(),"name",s.displayName(),"alive",s.alive(),"vote",s.deadVoteAvailable(),"claimed",s.claimed()));return a;}
 private JSONObject publicGame(GameView g)throws JSONException{JSONArray slots=new JSONArray();for(SlotView s:g.slots())slots.put(obj("number",s.number(),"id",s.tokenId().toString(),"claimed",s.claimed()));return obj("id",g.gameId().toString(),"title",g.title(),"stage",g.stage().name(),"phase",g.phase()==null?"":g.phase().name(),"cycle",g.cycle(),"locked",g.lockedCount(),"revision",g.revision(),"script",script(g.script(),g.gameId()),"seats",seats(g.seats()),"slots",slots);}
 private JSONObject archive(ArchiveView a)throws JSONException{JSONObject x=obj("id",a.gameId().toString(),"title",a.title(),"winner",a.winner().name(),"cycle",a.finalCycle(),"script",script(a.script(),a.gameId()),"seats",seats(a.seats()));if(a.publishedGrim().isPresent()){JSONArray roles=new JSONArray();for(PublishedRole p:a.publishedGrim().get()){JSONObject role=obj("peer",p.peerId().toString(),"id",p.roleId(),"name",p.roleLabel(),"team",p.team().name());if(Objects.equals(a.gameId(),publishedTravellerGame)&&publishedTravellerAlignment.containsKey(p.peerId()))role.put("alignment",Boolean.TRUE.equals(publishedTravellerAlignment.get(p.peerId()))?"evil":"good");roles.put(role);}x.put("published",roles);}return x;}
 @Override public synchronized void close()throws IOException{if(closed)return;closed=true;listener.close();for(Socket s:connections)try{s.close();}catch(IOException ignored){}http.shutdownNow();domain.shutdownNow();guests.clear();requests.clear();pendingArtScript=null;pendingPublicArt=Collections.emptyMap();publicRoleArt=Collections.emptyMap();service.close();}
}
