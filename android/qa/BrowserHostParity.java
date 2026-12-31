package com.nocturne.towns;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static com.nocturne.towns.TownProtocol.*;

/** Same fixture compiled/run against Java and Kotlin actual local HTTP host.
 * Three completed rounds in two independent towns; real localhost HTTP, not RF. */
public final class BrowserHostParity {
    static int checks;
    static synchronized void ok(boolean b,String name){if(!b)throw new AssertionError(name);checks++;}
    static <T>T get(CompletableFuture<T> f)throws Exception{return f.get(10,TimeUnit.SECONDS);}
    record Response(int code,Map<String,String> headers,byte[] bytes){
        JSONObject json()throws Exception{return new JSONObject(new String(bytes,StandardCharsets.UTF_8));}
        String cookie(){String c=headers.get("set-cookie");return c==null?null:c.split(";")[0];}
    }
    record Guest(String name,String attempt,String cookie,String pair){}
    static class Table implements AutoCloseable{
        final BrowserGameHost host;final String origin,cap;final int port;final UUID town;final ArrayList<Guest> guests=new ArrayList<>();
        Table(Path root)throws Exception{
            ServerSocket bound=new ServerSocket(0,50,InetAddress.getByName("127.0.0.1"));
            host=BrowserGameHost.open(root.toFile(),"ST",bound,8,path->path.equals("index.html")?"<html>fixture</html>".getBytes(StandardCharsets.UTF_8):null);
            String url=host.url();int split=url.indexOf("/#join=");origin=url.substring(0,split);cap=url.substring(split+7);port=bound.getLocalPort();
            town=get(host.createTownAsync("Test town")).townId();
        }
        public void close()throws Exception{host.close();}
        Response request(String method,String path,JSONObject body,String cookie,boolean trusted)throws Exception{
            byte[] data=body==null?new byte[0]:body.toString().getBytes(StandardCharsets.UTF_8);
            String headers=method+" "+path+" HTTP/1.1\r\nHost: 127.0.0.1:"+port+"\r\n";
            if(cookie!=null)headers+="Cookie: "+cookie+"\r\n";
            if(method.equals("POST"))headers+="Origin: "+(trusted?origin:"http://evil.invalid")+"\r\nX-Nocturne-Request: 1\r\nContent-Type: application/json\r\nContent-Length: "+data.length+"\r\n";
            return raw(headers+"\r\n",data);
        }
        Response raw(String headers,byte[] data)throws Exception{
            try(Socket s=new Socket("127.0.0.1",port)){s.setSoTimeout(10000);OutputStream out=s.getOutputStream();out.write(headers.getBytes(StandardCharsets.US_ASCII));out.write(data);out.flush();InputStream in=s.getInputStream();ByteArrayOutputStream header=new ByteArrayOutputStream();int a=0,b=0,c=0,d=0;for(int i=0;i<16384;i++){int n=in.read();if(n<0)throw new EOFException();header.write(n);a=b;b=c;c=d;d=n;if(a==13&&b==10&&c==13&&d==10)break;}
                String[] lines=header.toString("US-ASCII").split("\r\n");int code=Integer.parseInt(lines[0].split(" ")[1]);Map<String,String> h=new HashMap<>();for(int i=1;i<lines.length;i++){int p=lines[i].indexOf(':');if(p>0)h.put(lines[i].substring(0,p).toLowerCase(Locale.ROOT),lines[i].substring(p+1).trim());}
                int len=Integer.parseInt(h.get("content-length"));byte[] bytes=new byte[len];new DataInputStream(in).readFully(bytes);
                ok("no-store, no-cache, must-revalidate, max-age=0".equals(h.get("cache-control")),"no-store");ok("DENY".equals(h.get("x-frame-options")),"frame deny");ok("no-referrer".equals(h.get("referrer-policy")),"referrer");ok(h.get("content-security-policy").contains("default-src 'none'"),"CSP");return new Response(code,h,bytes);}
        }
        JSONObject joinBody(String name,String attempt)throws Exception{return new JSONObject().put("capability",cap).put("name",name).put("attempt",attempt);}
        Guest pending(String name)throws Exception{
            String attempt=UUID.randomUUID().toString();JSONObject body=joinBody(name,attempt);
            Response r=request("POST","/api/join",body,null,true);ok(r.code==200&&r.json().getString("status").equals("pending"),"pending admission");
            ok(r.headers.get("set-cookie").contains("HttpOnly; SameSite=Strict; Path=/; Max-Age=43200"),"cookie attributes");
            String cookie=r.cookie(),pair=r.json().getString("pair");
            Response retry=request("POST","/api/join",body,null,true);ok(retry.code==200&&cookie.equals(retry.cookie())&&pair.equals(retry.json().getString("pair")),"lost join response");
            ok(request("POST","/api/join",joinBody(name+" other",attempt),null,true).code==403,"retry bound to name");
            Response reload=request("POST","/api/join",body,cookie,true);ok(reload.code==200&&reload.cookie()==null&&pair.equals(reload.json().getString("pair")),"existing cookie no duplicate");
            Guest g=new Guest(name,attempt,cookie,pair);guests.add(g);return g;
        }
        BrowserGameHost.GuestRequest requestFor(Guest g){return host.pendingGuests().stream().filter(r->r.pair().equals(g.pair)).findFirst().orElseThrow();}
        void admit(Guest g)throws Exception{get(host.approve(requestFor(g).id()));ok(state(g).getString("status").equals("approved"),"admitted");}
        JSONObject state(Guest g)throws Exception{Response r=request("GET","/api/state",null,g.cookie,true);ok(r.code==200,"state 200");return r.json();}
        GameView view(){return host.snapshot(town).pinnedGame().orElseThrow();}
        Reply command(Command c)throws Exception{return get(host.submitAsync(town,c));}
        void checkPublic(Guest g)throws Exception{String state=state(g).toString();ok(!state.contains("SECRET_ACTUAL")&&!state.contains("SECRET_SHOWN"),"no role secret in public projection");}
        void security()throws Exception{
            ok(request("GET","/",null,null,true).code==200,"static page");
            ok(request("GET","/api/state",null,null,true).json().getString("status").equals("unjoined"),"unjoined");
            ok(request("GET","/assets/private-file.json",null,null,true).code==404,"private path blocked");
            ok(request("GET","/../private",null,null,true).code==400,"traversal blocked");
            ok(request("POST","/api/join",joinBody("Bad",UUID.randomUUID().toString()),null,false).code==403,"origin gate");
            ok(raw("GET /api/state HTTP/1.1\r\nHost: 127.0.0.1:"+port+"\r\nHost: 127.0.0.1:"+port+"\r\n\r\n",new byte[0]).code==400,"duplicate header");
            ok(raw("POST /api/join HTTP/1.1\r\nHost: 127.0.0.1:"+port+"\r\nContent-Length: 4097\r\n\r\n",new byte[0]).code==400,"bounded body");
        }
        void assertRole(Response claim)throws Exception{
            ok(claim.code==200,"claim success");JSONObject value=claim.json(),role=value.getJSONObject("role");
            ok(value.length()==3&&value.getString("status").equals("claimed")&&role.length()==3,"claim body schema");
            ok(role.getString("id").startsWith("SECRET_SHOWN-"),"targeted shown role");ok(!value.toString().contains("SECRET_ACTUAL"),"actual role private");
            long ms=value.getLong("remainingMs");ok(ms>0&&ms<=7000,"7 sec maximum");
        }
        void round(int round,boolean publish,boolean traveller)throws Exception{
            ScriptRef script=new ScriptRef("fixture"+round,"Script "+round,ScriptKind.FULL,List.of(new PublicCharacter("catalogue","Public role","townsfolk","Ability")));
            byte[] icon=Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvB8ABAAfQqX50r/+BiOh/AAA=");
            try{host.preparePublicRoleArt(script,Map.of("secret-not-in-script",icon));throw new AssertionError("unauthorized art accepted");}catch(IllegalArgumentException expected){checks++;}
            try{host.preparePublicRoleArt(script,Map.of("catalogue",new byte[32]));throw new AssertionError("invalid art accepted");}catch(IllegalArgumentException expected){checks++;}
            host.preparePublicRoleArt(script,Map.of("catalogue",icon));byte[] expectedIcon=icon.clone();Arrays.fill(icon,(byte)0);
            command(new CreateGame("Round "+round,script));GameView g=view();UUID game=g.gameId();int count=g.seats().size();ok(count==guests.size(),"approved members automatically seated");
            String artPath="/assets/characters/public/catalogue.webp";ok(request("GET",artPath,null,null,true).code==404,"public art requires approved guest");
            Response art=request("GET",artPath,null,guests.get(0).cookie,true);ok(art.code==200&&Arrays.equals(expectedIcon,art.bytes()),"public art exact cloned bytes");
            ok(state(guests.get(0)).getJSONObject("game").getJSONObject("script").getJSONArray("roster").getJSONObject(0).getBoolean("localArt"),"public roster local art flag");
            command(new LockGame(game,g.revision(),count));g=view();Distribution split=standardSplit(count,ScriptKind.FULL);List<BagEntry> roles=new ArrayList<>();
            for(Team team:Team.values())for(int j=0;j<split.count(team);j++){String k=round+"-"+team+"-"+j;roles.add(new BagEntry(new RoleSpec("SECRET_ACTUAL-"+k,"SECRET_ACTUAL "+k,team),new RoleSpec("SECRET_SHOWN-"+k,"SECRET_SHOWN "+k,team)));}
            Map<String,String> gardened=new HashMap<>();
            if(round==2){List<UUID> seats=g.seats().stream().map(SeatView::peerId).toList();for(int i=0;i<seats.size();i++)gardened.put(g.seats().get(i).displayName(),roles.get(i).shown().id());command(new PublishGardenedBag(game,g.revision(),seats,roles,null));}
            else {command(new SetPrivateBag(game,g.revision(),roles,null));g=view();command(new PublishBag(game,g.revision()));}
            List<UUID> slots=view().availableTokens();ok(slots.size()==count,"published slots");
            for(Guest guest:guests)checkPublic(guest);
            // Real concurrent HTTP requests from two independent cookies compete for slot zero.
            ExecutorService pool=Executors.newFixedThreadPool(2);CountDownLatch start=new CountDownLatch(1);
            JSONObject first=new JSONObject().put("game",game.toString()).put("slot",slots.get(0).toString()).put("requestId",UUID.randomUUID().toString());
            JSONObject second=new JSONObject().put("game",game.toString()).put("slot",slots.get(0).toString()).put("requestId",UUID.randomUUID().toString());
            int winner;
            try{
                Future<Response> r0=pool.submit(()->{start.await();return request("POST","/api/claim",first,guests.get(0).cookie,true);});
                Future<Response> r1=pool.submit(()->{start.await();return request("POST","/api/claim",second,guests.get(1).cookie,true);});start.countDown();
                Response a=r0.get(10,TimeUnit.SECONDS),b=r1.get(10,TimeUnit.SECONDS);winner=a.code==200?0:1;
                Response won=winner==0?a:b,lost=winner==0?b:a;
                ok(won.code==200&&lost.code==409&&lost.json().getString("code").equals("TOKEN_UNAVAILABLE"),"exactly one concurrent slot winner");
                assertRole(won);if(round==2)ok(gardened.get(guests.get(winner).name).equals(won.json().getJSONObject("role").getString("id")),"gardened race winner gets assigned role");
                JSONObject wonBody=winner==0?first:second;
                Response replay=request("POST","/api/claim",wonBody,guests.get(winner).cookie,true);ok(replay.code==200&&!replay.json().has("role"),"race replay has no role");
                if(round==1){Thread.sleep(7100);Response expired=request("POST","/api/claim",wonBody,guests.get(winner).cookie,true);ok(expired.code==200&&!expired.json().has("role"),"cannot retrieve after seven seconds");}
            }finally{pool.shutdownNow();}
            int nextSlot=1;for(int i=0;i<count;i++){
                Guest peer=guests.get(i);if(i==winner)continue;
                String req=UUID.randomUUID().toString();UUID chosen=slots.get(nextSlot++);JSONObject body=new JSONObject().put("game",game.toString()).put("slot",chosen.toString()).put("requestId",req);
                Response claim=request("POST","/api/claim",body,peer.cookie,true);assertRole(claim);if(round==2)ok(gardened.get(peer.name).equals(claim.json().getJSONObject("role").getString("id")),"gardened guest gets assigned role regardless of slot");
                Response replay=request("POST","/api/claim",body,peer.cookie,true);ok(replay.code==200&&!replay.json().has("role"),"replay role absent");
                JSONObject repeat=new JSONObject().put("game",game.toString()).put("slot",chosen.toString()).put("requestId",UUID.randomUUID().toString());
                Response already=request("POST","/api/claim",repeat,peer.cookie,true);ok(already.code==409&&already.json().getString("code").equals("ALREADY_CLAIMED"),"second claim denied");
                checkPublic(peer);
            }
            command(new StartGame(game,view().revision()));JSONObject live=state(guests.get(0)).getJSONObject("game");ok(live.getString("phase").equals("NIGHT")&&live.getString("prompt").equals("CLOSE_EYES"),"night prompt");
            host.setNightSound(game,true);ok(state(guests.get(0)).getJSONObject("game").getBoolean("nightSound"),"sound state");
            command(new AdvancePhase(game,view().revision()));live=state(guests.get(0)).getJSONObject("game");ok(live.getString("phase").equals("DAY")&&live.getString("prompt").equals("OPEN_EYES")&&!live.getBoolean("nightSound"),"day prompt reset");
            UUID firstPeer=view().seats().get(0).peerId();command(new SetSeatStatus(game,view().revision(),firstPeer,false,true));
            JSONObject seat=state(guests.get(0)).getJSONObject("game").getJSONArray("seats").getJSONObject(0);ok(!seat.getBoolean("alive")&&seat.getBoolean("vote"),"ghost vote");
            if(traveller){
                Guest late=pending("Late traveller");get(host.approveTraveller(requestFor(late).id(),game,new PublicCharacter("tr","Traveller","traveller","Public ability"),true));
                JSONArray seats=state(late).getJSONObject("game").getJSONArray("seats");JSONObject tr=seats.getJSONObject(seats.length()-1).getJSONObject("traveller");ok(tr.getString("name").equals("Traveller")&&!tr.has("alignment"),"traveller public role private alignment");
            }
            checkPublic(guests.get(0));command(new FinishGame(game,view().revision(),Winner.GOOD,publish));JSONObject archive=state(guests.get(0)).getJSONObject("archive");
            ok(archive.has("published")==publish,"explicit publication gate");if(publish){ok(archive.toString().contains("SECRET_ACTUAL")&&!archive.toString().contains("SECRET_SHOWN"),"finished actual role explicit");}
            else ok(!archive.toString().contains("SECRET_"),"unpublished archive private");
            ok(host.snapshot(town).pinnedGame().isEmpty(),"round ended");
        }
    }
    static void verifyStored(Path root,UUID town,UUID stId,boolean... published)throws Exception{
        Session session=new Session(UUID.randomUUID());AuthVerifier auth=s->{if(!session.equals(s))throw new Failure(Code.NOT_AUTHENTICATED);return new Peer(stId,"ST");};
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth)){
            TownView v=service.snapshot(session,town);ok(v.pinnedGame().isEmpty()&&v.archivedGames().size()==published.length,"durable complete archives");
            for(int i=0;i<published.length;i++){ArchiveView a=v.archivedGames().get(i);ok(a.publishedGrim().isPresent()==published[i],"durable publication gate");if(published[i])ok(a.publishedGrim().get().stream().allMatch(r->r.roleId().startsWith("SECRET_ACTUAL")),"durable actual publication");}
        }
    }
    public static void main(String[] args)throws Exception{
        ok(BrowserGameHost.GuestRequest.class.isRecord(),"Java record ABI");
        Path root=Files.createTempDirectory("nocturne-browser-parity");
        Path aPath=root.resolve("town-a"),bPath=root.resolve("town-b");UUID aTown,aSt,bTown,bSt;
        try(Table a=new Table(aPath)){a.security();for(int i=1;i<=5;i++)a.admit(a.pending("Guest "+i));a.round(1,false,true);a.round(2,true,false);aTown=a.town;aSt=a.host.peerId();}
        verifyStored(aPath,aTown,aSt,false,true);
        try(Table b=new Table(bPath)){for(int i=1;i<=5;i++)b.admit(b.pending("Guest "+i));b.round(3,false,false);bTown=b.town;bSt=b.host.peerId();}
        verifyStored(bPath,bTown,bSt,false);
        System.out.println("Browser localhost: 3 rounds / 2 towns; "+checks+" checks passed");
    }
}
