package com.nocturne.towns

import java.io.*
import java.net.*
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.*
import java.util.concurrent.*
import java.util.regex.Pattern
import org.json.*
import com.nocturne.towns.TownProtocol.*

/**
 * Trusted in-person HTTP only. Unencrypted local transport is not protection
 * against hostile nearby networks or browsers. DurableTownService owns all
 * authorization, revisioning and one-shot claims. No private role is cached
 * in this browser bridge or included in its public state.
 */
class BrowserGameHost private constructor(dir:File,name:String?,socket:ServerSocket,networkPrefix:Int,private val assets:Assets):TownClient {
    fun interface Assets { @Throws(IOException::class) fun read(path:String):ByteArray? }
    @JvmRecord data class GuestRequest(val id:UUID,val name:String,val pair:String)
    private enum class Admission { PENDING, APPROVED, DENIED }

    private class Auth:AuthVerifier {
        private val peers=HashMap<UUID,Peer>()
        @Synchronized fun add(p:Peer):Session=Session(UUID.randomUUID()).also{peers[it.handle()]=p}
        @Synchronized fun remove(s:Session?){peers.remove(s!!.handle())}
        @Synchronized override fun require(s:Session?):Peer=peers[s?.handle()]?:throw Failure(Code.NOT_AUTHENTICATED)
    }
    private class Guest(val name:String,val joinAttempt:UUID?){
        val id:UUID=UUID.randomUUID();val token=credential();val pair=String.format(Locale.ROOT,"%06d",RANDOM.nextInt(1_000_000));val peer=Peer(id,name)
        val created=System.nanoTime();var deniedAt=0L;var session:Session?=null;var state=Admission.PENDING
    }
    private val auth=Auth()
    private val storyteller:Peer
    private val st:Session
    private val service:DurableTownService
    private val listener=socket
    private val local=socket.inetAddress
    private val prefix=networkPrefix
    private val origin:String
    private var invitation=credential()
    private var invitationStart=System.nanoTime()
    private val guests=LinkedHashMap<String,Guest>()
    private val requests=LinkedHashMap<UUID,Guest>()
    private var town:UUID?=null
    private var roundNumber=0L
    private var publishedTravellerGame:UUID?=null
    private var publishedTravellerAlignment:Map<UUID,Boolean> = emptyMap()
    @Volatile private var closed=false
    @Volatile private var listenerFailed=false
    private var pendingArtScript:ScriptRef?=null
    private var pendingPublicArt:Map<String,ByteArray> = emptyMap()
    private var publicRoleArt:Map<String,ByteArray> = emptyMap()
    private var publicArtGame:UUID?=null

    /** Only host-selected public script artwork; no role assignments or remote URLs. */
    @Synchronized fun preparePublicRoleArt(script:ScriptRef?,images:Map<out String?,ByteArray?>?){
        if(closed||script==null||images==null||images.size>120)throw IllegalArgumentException("Invalid public role art")
        val allowed=script.roster().mapTo(HashSet()){it.id()}
        val validated=LinkedHashMap<String,ByteArray>();var total=0L
        for((id,image)in images){
            if(id==null||!PUBLIC_ROLE_ID.matcher(id).matches()||!allowed.contains(id)||!validRoleWebp(image))throw IllegalArgumentException("Invalid public role art")
            total+=image!!.size;if(total>8L*1024*1024)throw IllegalArgumentException("Public role art exceeds budget")
            validated[id]=image.clone()
        }
        pendingArtScript=script;pendingPublicArt=Collections.unmodifiableMap(validated)
    }
    private fun publicArt(r:Http,id:String):Result=synchronized(this){
        if(closed||town==null||publicArtGame==null)return@synchronized err(404,"NOT_FOUND")
        val guest=lookup(r)
        if(guest==null||guest.state!=Admission.APPROVED||guest.session==null)return@synchronized err(404,"NOT_FOUND")
        val v=service.snapshot(guest.session,town)
        val allowed=v.pinnedGame().map{it.gameId()==publicArtGame}.orElse(false)||v.archivedGames().any{it.gameId()==publicArtGame}
        val bytes=if(allowed)publicRoleArt[id]else null
        if(bytes==null)err(404,"NOT_FOUND")else Result(200,"image/webp",bytes.clone(),null)
    }

    enum class PublicPrompt { NONE,CLOSE_EYES,OPEN_EYES,NOMINATIONS,VOTING }
    private val clockOrigin=System.nanoTime()
    private var controlsGame:UUID?=null
    private var controlsStage:Stage?=null
    private var controlsPhase:Phase?=null
    private var controlsCycle=0
    private var phaseStartAt=0L
    private var nightSound=false
    private var prompt=PublicPrompt.NONE
    private fun hostNow():Long=maxOf(1L,1L+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-clockOrigin))
    private fun syncControls(g:GameView?){
        if(g==null){controlsGame=null;controlsStage=null;controlsPhase=null;controlsCycle=0;phaseStartAt=0;nightSound=false;prompt=PublicPrompt.NONE;return}
        val newGame=controlsGame!=g.gameId()
        if(newGame){controlsGame=g.gameId();nightSound=false}
        if(newGame||controlsStage!=g.stage()||controlsPhase!=g.phase()||controlsCycle!=g.cycle()){
            controlsStage=g.stage();controlsPhase=g.phase();controlsCycle=g.cycle()
            if(g.stage()!=Stage.PLAYING||g.phase()==Phase.DAY)nightSound=false
            phaseStartAt=if(g.stage()==Stage.PLAYING)hostNow()else 0
            prompt=if(g.stage()!=Stage.PLAYING)PublicPrompt.NONE else if(g.phase()==Phase.NIGHT)PublicPrompt.CLOSE_EYES else PublicPrompt.OPEN_EYES
        }
    }
    private fun controlsFor(game:UUID?):GameView{
        if(town==null||closed)throw Failure(Code.STALE_GAME)
        val g=service.snapshot(st,town).pinnedGame().orElseThrow{Failure(Code.STALE_GAME)}
        if(g.gameId()!=game)throw Failure(Code.STALE_GAME)
        if(g.stage()!=Stage.PLAYING)throw Failure(Code.WRONG_STAGE)
        syncControls(g);return g
    }
    @Synchronized fun publicPrompt(game:UUID?):String{controlsFor(game);return prompt.name}
    @Synchronized fun nightSoundEnabled(game:UUID?):Boolean{controlsFor(game);return nightSound}
    @Synchronized fun setPublicPrompt(game:UUID?,value:String?){
        controlsFor(game)
        val p=try{PublicPrompt.valueOf(value!!)}catch(_:RuntimeException){throw Failure(Code.INVALID_INPUT)}
        if(prompt!=p){prompt=p;notifyChanged()}
    }
    @Synchronized fun setNightSound(game:UUID?,value:Boolean){controlsFor(game);if(nightSound!=value){nightSound=value;notifyChanged()}}

    @Volatile private var changed=Runnable{}
    private val domain=Executors.newSingleThreadExecutor{r->daemon(r,"Nocturne-Browser-Authority")}
    private val http=ThreadPoolExecutor(4,16,30,TimeUnit.SECONDS,ArrayBlockingQueue<Runnable>(48)){r->daemon(r,"Nocturne-Browser-HTTP")}
    private val connections=ConcurrentHashMap.newKeySet<Socket>()
    private val acceptor:Thread
    init{
        if(!socket.isBound||socket.isClosed||!localAddress(local)||prefix<8||prefix>32)throw IOException("Browser bridge requires exact local address and prefix")
        origin="http://${local.hostAddress}:${socket.localPort}"
        storyteller=Peer(UUID.randomUUID(),label(name));st=auth.add(storyteller)
        service=DurableTownService.open(dir,auth);acceptor=daemon(Runnable(::accept),"Nocturne-Browser-Listener");acceptor.start()
    }
    private fun permitted(a:InetAddress):Boolean{
        if(!localAddress(a)||a.isLoopbackAddress!=local.isLoopbackAddress)return false
        val x=a.address;val y=local.address
        for(bit in 0 until prefix)if(((x[bit/8].toInt() xor y[bit/8].toInt()) and (1 shl (7-bit%8)))!=0)return false
        return true
    }
    @Synchronized fun url():String{
        if(System.nanoTime()-invitationStart>TimeUnit.HOURS.toNanos(4)){invitation=credential();invitationStart=System.nanoTime()}
        return "$origin/#join=$invitation"
    }
    override fun peerId():UUID=storyteller.id()
    override fun displayName():String=storyteller.displayName()
    @Synchronized override fun listTowns():List<TownSummary> = service.listTowns(st)
    @Synchronized override fun snapshot(t:UUID?):TownView=service.snapshot(st,t)
    @Synchronized override fun catchUp(t:UUID?,after:Long,max:Int):CatchUp=service.catchUp(st,t,after,max)
    @Synchronized override fun storytellerSnapshot(t:UUID?,game:UUID?):PrivateGrim=service.storytellerSnapshot(st,t,game)
    @Synchronized fun pendingGuests():List<GuestRequest>{
        pruneGuests();return Collections.unmodifiableList(requests.values.filter{it.state==Admission.PENDING}.map{GuestRequest(it.id,it.name,it.pair)})
    }
    @Synchronized fun localConnectionReady():Boolean=!closed&&!listenerFailed&&!listener.isClosed
    override fun isRemote():Boolean=true
    override fun status():String=if(localConnectionReady())"Nearby browser table" else "Nearby table closed"
    override fun onChanged(cb:Runnable?){changed=cb?:Runnable{}}
    private fun notifyChanged(){try{changed.run()}catch(_:RuntimeException){}}
    private fun <T> task(f:()->T):CompletableFuture<T>{
        val out=CompletableFuture<T>()
        try{domain.execute{try{out.complete(f())}catch(e:Exception){out.completeExceptionally(e)}}}catch(e:RuntimeException){out.completeExceptionally(e)}
        return out
    }
    private fun command(s:Session?,t:UUID?,c:Command?,req:UUID):Reply{
        val epoch=if(c is CreateTown||c is AcceptInvite)0L else service.snapshot(s,t).membershipEpoch()
        return service.submit(s,Request(req,t,epoch,c))
    }
    override fun createTownAsync(name:String?):CompletableFuture<TownCreated> = task{synchronized(this){
        if(town!=null)throw Failure(Code.GAME_PINNED);val made=command(st,null,CreateTown(name),UUID.randomUUID()) as TownCreated
        town=made.townId();notifyChanged();made
    }}
    override fun submitAsync(t:UUID?,c:Command?):CompletableFuture<Reply> = task{synchronized(this){
        if(c is SendChat||c is InviteMember||c is AcceptInvite)throw Failure(Code.NOT_AUTHORIZED)
        var alignments:Map<UUID,Boolean> = emptyMap()
        if(c is FinishGame&&c.publishGrim())alignments=service.storytellerTravellers(st,t,c.gameId()).associateTo(LinkedHashMap()){it.peerId() to it.evil()}
        val r=command(st,t,c,UUID.randomUUID())
        if(c is FinishGame){publishedTravellerGame=if(c.publishGrim())c.gameId()else null;publishedTravellerAlignment=if(c.publishGrim())alignments else emptyMap()}
        if(c is CreateGame){
            publishedTravellerGame=null;publishedTravellerAlignment=emptyMap();roundNumber++
            val newGame=service.snapshot(st,t).pinnedGame().orElseThrow();publicArtGame=newGame.gameId();publicRoleArt=if(pendingArtScript==c.script())pendingPublicArt else emptyMap();pendingArtScript=null;pendingPublicArt=emptyMap()
            val max=if(newGame.script().kind()==ScriptKind.TEENSYVILLE)7 else 20
            for(guest in guests.values){
                if(guest.state!=Admission.APPROVED||guest.session==null)continue
                if(service.snapshot(st,t).pinnedGame().orElseThrow().seats().size>=max)break
                command(guest.session,t,JoinGame(newGame.gameId()),UUID.randomUUID())
            }
        }
        syncControls(service.snapshot(st,t).pinnedGame().orElse(null));notifyChanged();r
    }}
    // Storyteller cannot claim browser guest roles on this UI's client path.
    override fun claimAsync(t:UUID?,game:UUID?,slot:UUID?):CompletableFuture<ClaimOutcome> = task{throw Failure(Code.NOT_AUTHORIZED)}
    override fun clearVolatileReveal(){}
    override fun inviteAsync(t:UUID?):CompletableFuture<String> = task{url()}
    private fun pending(id:UUID?):Guest{
        val g=requests[id];if(g==null||g.state!=Admission.PENDING||town==null)throw Failure(Code.INVALID_INPUT);return g
    }
    private fun admit(g:Guest){
        g.session=auth.add(g.peer);val inv=command(st,town,InviteMember(g.peer.id()),UUID.randomUUID()) as Invitation
        command(g.session,town,AcceptInvite(inv.inviteId()),UUID.randomUUID())
    }
    private fun rollbackAdmission(g:Guest){
        try{command(st,town,RemoveMember(g.peer.id()),UUID.randomUUID())}catch(_:RuntimeException){}
        if(g.session!=null)auth.remove(g.session);g.session=null
    }
    private fun approved(g:Guest){g.state=Admission.APPROVED;requests.remove(g.id)}
    fun approve(id:UUID?):CompletableFuture<Void?> = task{synchronized(this){
        val g=pending(id);val game=service.snapshot(st,town).pinnedGame().orElse(null)
        if(game!=null&&game.stage()!=Stage.JOINING)throw Failure(Code.WRONG_STAGE)
        if(game!=null&&game.seats().size>=(if(game.script().kind()==ScriptKind.TEENSYVILLE)7 else 20))throw Failure(Code.PLAYER_LIMIT)
        try{admit(g);if(game!=null)command(g.session,town,JoinGame(game.gameId()),UUID.randomUUID());approved(g)}
        catch(e:RuntimeException){rollbackAdmission(g);throw e}finally{notifyChanged()};null
    }}
    fun approveTraveller(id:UUID?,game:UUID?,role:PublicCharacter?,evil:Boolean):CompletableFuture<Void?> = task{synchronized(this){
        val g=pending(id);val active=controlsFor(game)
        if(active.seats().size>=20)throw Failure(Code.PLAYER_LIMIT)
        if(role==null||!"traveller".equals(role.team(),ignoreCase=true))throw Failure(Code.INVALID_INPUT)
        try{admit(g);val latest=controlsFor(game);command(st,town,AddTraveller(game,latest.revision(),g.id,role,evil),UUID.randomUUID());approved(g)}
        catch(e:RuntimeException){rollbackAdmission(g);throw e}finally{notifyChanged()};null
    }}
    fun removeTraveller(game:UUID?,peer:UUID?):CompletableFuture<Void?> = task{synchronized(this){
        val active=controlsFor(game);command(st,town,RemoveTraveller(game,active.revision(),peer),UUID.randomUUID());notifyChanged();null
    }}
    @Synchronized fun travellerInfo(game:UUID?):List<TravellerInfo>{controlsFor(game);return service.storytellerTravellers(st,town,game)}
    @Synchronized fun meetupMembers():List<MemberView> = if(town==null)emptyList()else service.snapshot(st,town).members()
    /** Ordinary members are removable between games or before seat lock only. */
    fun removeGuest(id:UUID?):CompletableFuture<Void?> = task{synchronized(this){
        val guest=guests.values.firstOrNull{it.id==id&&it.state==Admission.APPROVED}?:throw Failure(Code.INVALID_INPUT)
        val active=service.snapshot(st,town).pinnedGame().orElse(null)
        if(active!=null){
            if(active.stage()!=Stage.JOINING)throw Failure(Code.WRONG_STAGE)
            if(active.seats().any{it.peerId()==id})command(guest.session,town,LeaveGame(active.gameId()),UUID.randomUUID())
        }
        command(st,town,RemoveMember(id),UUID.randomUUID());auth.remove(guest.session);guest.session=null;markDenied(guest);notifyChanged();null
    }}
    fun deny(id:UUID?):CompletableFuture<Void?> = task{synchronized(this){
        val g=requests[id];if(g==null||g.state!=Admission.PENDING)throw Failure(Code.INVALID_INPUT)
        markDenied(g);notifyChanged();null
    }}
    private fun markDenied(g:Guest){
        g.state=Admission.DENIED;g.deniedAt=System.nanoTime();requests.remove(g.id)
        if(guests.size>MAX_GUESTS*2)guests.values.filter{it.state==Admission.DENIED}.minByOrNull{it.deniedAt}?.let{guests.remove(it.token)}
    }
    private fun pruneGuests(){
        val now=System.nanoTime();val it=guests.values.iterator()
        while(it.hasNext()){
            val g=it.next()
            if(g.state==Admission.PENDING&&now-g.created>TimeUnit.MINUTES.toNanos(5)){g.state=Admission.DENIED;g.deniedAt=now;requests.remove(g.id)}
            if(g.state==Admission.DENIED&&now-g.deniedAt>TimeUnit.MINUTES.toNanos(1)){requests.remove(g.id);it.remove()}
        }
    }
    private fun activeGuests():Int=guests.values.count{it.state!=Admission.DENIED}

    private fun accept(){
        while(!closed)try{
            val s=listener.accept();if(!permitted(s.inetAddress)){s.close();continue}
            s.soTimeout=8000;connections.add(s)
            try{http.execute{try{s.use{serve(it)}}catch(_:Exception){}finally{connections.remove(s)}}}
            catch(_:RejectedExecutionException){connections.remove(s);s.close()}
        }catch(_:IOException){if(!closed){listenerFailed=true;notifyChanged()};break}
    }
    // Never generate a toString() with cookie headers or request body.
    private class Http(val method:String,val path:String,val headers:Map<String,String>,val body:ByteArray)
    private class Result(val status:Int,val type:String,val data:ByteArray,val cookie:String?)
    private fun request(input:InputStream):Http{
        val r=REQUEST_SPACE.split(line(input,1024),-1)
        if(r.size!=3||(r[0]!="GET"&&r[0]!="POST")||r[2]!="HTTP/1.1"||(!REQUEST_PATH.matcher(r[1]).matches()&&!PUBLIC_REQUEST_PATH.matcher(r[1]).matches())||r[1].contains("..")||r[1].contains("//"))throw IOException()
        val h=HashMap<String,String>();var total=0
        while(true){
            val v=line(input,2048);if(v.isEmpty())break;total+=v.length;if(total>MAX_HEADER)throw IOException()
            val p=v.indexOf(':');if(p<=0)throw IOException()
            val key=v.substring(0,p).lowercase(Locale.ROOT);val value=javaTrim(v.substring(p+1))
            if(!HEADER_KEY.matcher(key).matches()||h.put(key,value)!=null)throw IOException()
        }
        if(origin.substring(7)!=h["host"]||h.containsKey("transfer-encoding"))throw IOException()
        val count=try{if(h.containsKey("content-length"))Integer.parseInt(h["content-length"])else 0}catch(_:NumberFormatException){throw IOException()}
        if(count<0||count>MAX_BODY||(r[0]=="GET"&&count!=0))throw IOException()
        val b=ByteArray(count);DataInputStream(input).readFully(b);return Http(r[0],r[1],h,b)
    }
    private fun lookup(r:Http):Guest?{
        val cookie=r.headers["cookie"]?:return null;if(cookie.length>2048)return null
        var match:String?=null
        for(x in cookie.split(';')){val s=javaTrim(x);if(s.startsWith("$COOKIE=")){if(match!=null)return null;match=s.substring(COOKIE.length+1)}}
        return if(match==null||!COOKIE_VALUE.matcher(match).matches())null else guests[match]
    }
    private fun serve(s:Socket){
        val input=BufferedInputStream(s.getInputStream())
        val result=try{val r=request(input);try{route(r)}finally{r.body.fill(0)}}
        catch(e:Failure){try{err(409,e.code().name)}catch(_:JSONException){return}}
        catch(_:Exception){try{err(400,"INVALID_REQUEST")}catch(_:JSONException){return}}
        try{
            val out=s.getOutputStream()
            val reason=when(result.status){200->"OK";404->"Not Found";403->"Forbidden";409->"Conflict";429->"Too Many Requests";else->"Bad Request"}
            val headers=StringBuilder("HTTP/1.1 ${result.status} $reason\r\nContent-Type: ${result.type}\r\nContent-Length: ${result.data.size}\r\nConnection: close\r\nCache-Control: no-store, no-cache, must-revalidate, max-age=0\r\nPragma: no-cache\r\nExpires: 0\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; connect-src 'self'; font-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'\r\nPermissions-Policy: camera=(), microphone=(), geolocation=()\r\n")
            result.cookie?.let{headers.append("Set-Cookie: $COOKIE=$it; HttpOnly; SameSite=Strict; Path=/").append(if(it.isEmpty())"; Max-Age=0" else "; Max-Age=43200").append("\r\n")}
            out.write(headers.append("\r\n").toString().toByteArray(StandardCharsets.US_ASCII));out.write(result.data);out.flush()
        }finally{result.data.fill(0)}
    }
    private fun route(r:Http):Result{
        if(!r.path.startsWith("/api/"))return asset(r)
        if(r.method=="POST"){
            if(origin!=r.headers["origin"]||r.headers["x-nocturne-request"]!="1"||javaTrim(SEMICOLON.split(r.headers["content-type"]?:"")[0])!="application/json")return err(403,"ORIGIN_REQUIRED")
        }
        return synchronized(this){
            if(closed)return@synchronized err(403,"CLOSED")
            pruneGuests();val g=lookup(r)
            if(r.method=="POST"&&r.path=="/api/join")return@synchronized join(r,g)
            if(g==null){
                if(r.method=="GET"&&r.path=="/api/state")return@synchronized json(200,obj("status","unjoined"),null)
                return@synchronized err(403,"NOT_AUTHENTICATED")
            }
            if(r.method=="GET"&&r.path=="/api/state"){
                if(g.state==Admission.DENIED){guests.remove(g.token);return@synchronized json(200,obj("status","denied","pair",g.pair),"")}
                return@synchronized json(200,state(g),null)
            }
            if(g.state!=Admission.APPROVED||g.session==null)return@synchronized err(403,"NOT_APPROVED")
            if(r.method=="POST"&&r.path=="/api/claim")return@synchronized claim(r,g)
            err(404,"NOT_FOUND")
        }
    }
    private fun asset(r:Http):Result{
        if(r.method!="GET")return err(403,"NOT_ALLOWED")
        var p=if(r.path=="/")"index.html" else r.path.substring(1)
        if(PUBLIC_ART.matcher(p).matches())return publicArt(r,p.substring("assets/characters/public/".length,p.length-5))
        if(SCRIPT_LOGO.matcher(p).matches()){
            val requested=UUID.fromString(p.substring(19,p.length-4))
            synchronized(this){
                if(town==null)return err(404,"NOT_FOUND")
                val v=service.snapshot(st,town)
                val current=v.pinnedGame().map{it.gameId()}.orElseGet{v.archivedGames().lastOrNull()?.gameId()}
                if(requested!=current)return err(404,"NOT_FOUND")
            }
            p="assets/script-logo.png"
        }
        if(p !in STATIC_ASSETS&&!CHARACTER.matcher(p).matches()&&!TOKEN.matcher(p).matches()&&!EDITION.matcher(p).matches())return err(404,"NOT_FOUND")
        val data=assets.read(p);if(data==null||data.size>8*1024*1024)return err(404,"NOT_FOUND")
        val type=when{p.endsWith(".html")->"text/html; charset=utf-8";p.endsWith(".js")->"text/javascript; charset=utf-8";p.endsWith(".css")->"text/css; charset=utf-8";p.endsWith(".png")->"image/png";p.endsWith(".webp")->"image/webp";p.endsWith(".svg")->"image/svg+xml";p.endsWith(".woff2")->"font/woff2";else->"image/jpeg"}
        return Result(200,type,data.clone(),null)
    }
    /** Called only on host monitor. Joining again with valid cookie is idempotent.
     * Lost-response retry requires the same random v4 attempt, name and QR. */
    private fun join(r:Http,g:Guest?):Result{
        if(g!=null&&g.state!=Admission.DENIED)return json(200,state(g),null)
        if(town==null)return err(409,"WRONG_STAGE")
        val b=JSONObject(String(r.body,StandardCharsets.UTF_8));val retry=b.has("attempt")
        if(b.length()!=(if(retry)3 else 2)||invitation!=b.optString("capability")||System.nanoTime()-invitationStart>TimeUnit.HOURS.toNanos(4))return err(403,"INVITE_INVALID")
        val name=label(b.getString("name"));var attempt:UUID?=null
        if(retry){
            attempt=try{
                val text=b.getString("attempt");val value=UUID.fromString(text)
                if(!value.toString().equals(text,ignoreCase=true)||value.version()!=4||value.variant()!=2)throw IllegalArgumentException()
                value
            }catch(_:RuntimeException){return err(400,"INVALID_REQUEST")}
            for(prior in guests.values)if(attempt==prior.joinAttempt){
                if(name!=prior.name||prior.state==Admission.DENIED)return err(403,"JOIN_RETRY_INVALID")
                return json(200,state(prior),prior.token)
            }
        }
        if(activeGuests()>=MAX_GUESTS)return err(429,"TABLE_FULL")
        if(g!=null&&g.state==Admission.DENIED)guests.remove(g.token)
        val fresh=Guest(name,attempt);guests[fresh.token]=fresh;requests[fresh.id]=fresh;notifyChanged()
        return json(200,obj("status","pending","pair",fresh.pair),fresh.token)
    }
    /** Only targeted HTTP response carries shown role, once. A replay receipt
     * has no role. Bytes are wiped on response completion; chars wiped even
     * if expiration races with a copy. No private role reaches state(). */
    private fun claim(r:Http,guest:Guest):Result{
        val b=JSONObject(String(r.body,StandardCharsets.UTF_8));if(b.length()!=3)return err(400,"INVALID_REQUEST")
        val game=UUID.fromString(b.getString("game"));val slot=UUID.fromString(b.getString("slot"));val req=UUID.fromString(b.getString("requestId"))
        val active=service.snapshot(guest.session,town).pinnedGame().orElseThrow{Failure(Code.STALE_GAME)}
        if(active.gameId()!=game)throw Failure(Code.STALE_GAME)
        if(active.stage()!=Stage.DRAWING)throw Failure(Code.WRONG_STAGE)
        val c=service.claimStamped(guest.session,service.stamp(),ClaimRequest(req,town,service.snapshot(guest.session,town).membershipEpoch(),game,slot))
        notifyChanged();val result=obj("status","claimed")
        c.reveal().orElse(null)?.use{reveal->
            if(reveal.remainingMillis()>0){
                var id:CharArray?=null;var name:CharArray?=null
                try{id=reveal.copyRoleId();name=reveal.copyRoleLabel();result.put("role",obj("id",String(id),"name",String(name),"team",reveal.team().name)).put("remainingMs",reveal.remainingMillis())}
                finally{id?.fill('\u0000');name?.fill('\u0000')}
            }
        }
        return json(200,result,null)
    }
    private fun state(g:Guest):JSONObject{
        val x=obj("status",g.state.name.lowercase(Locale.ROOT),"pair",g.pair)
        if(g.state!=Admission.APPROVED||g.session==null)return x
        val v=service.snapshot(g.session,town);x.put("ownPeer",g.id.toString());x.put("town",town!!.toString()).put("round",roundNumber).put("sequence",v.sequence())
        if(v.pinnedGame().isPresent){
            val active=v.pinnedGame().get();syncControls(active);val game=publicGame(active)
            if(active.stage()==Stage.PLAYING){
                val travellers=service.storytellerTravellers(st,town,active.gameId()).associateBy{it.peerId()};val seats=game.getJSONArray("seats")
                for(i in 0 until seats.length()){
                    val seat=seats.getJSONObject(i);val tr=travellers[UUID.fromString(seat.getString("peer"))]
                    if(tr!=null){val role=tr.character();seat.put("traveller",obj("id",role.id(),"name",role.name(),"ability",role.ability(),"team","traveller"))}
                }
            }
            game.put("prompt",prompt.name);game.put("phaseStartAt",phaseStartAt);game.put("nightSound",active.stage()==Stage.PLAYING&&nightSound);x.put("game",game)
        }else{syncControls(null);if(v.archivedGames().isNotEmpty())x.put("archive",archive(v.archivedGames().last()))}
        x.put("hostNow",hostNow());return x
    }
    private fun script(s:ScriptRef,game:UUID):JSONObject{
        val roster=JSONArray();for(c in s.roster()){
            val role=obj("id",c.id(),"name",c.name(),"team",c.team(),"ability",c.ability())
            if(game==publicArtGame&&publicRoleArt.containsKey(c.id()))role.put("localArt",true);roster.put(role)
        };return obj("id",s.id(),"title",s.title(),"kind",s.kind().name,"roster",roster)
    }
    private fun publicGame(g:GameView):JSONObject{
        val slots=JSONArray();for(s in g.slots())slots.put(obj("number",s.number(),"id",s.tokenId().toString(),"claimed",s.claimed()))
        return obj("id",g.gameId().toString(),"title",g.title(),"stage",g.stage().name,"phase",g.phase()?.name?:"","cycle",g.cycle(),"locked",g.lockedCount(),"revision",g.revision(),"script",script(g.script(),g.gameId()),"seats",seats(g.seats()),"slots",slots)
    }
    private fun archive(a:ArchiveView):JSONObject{
        val x=obj("id",a.gameId().toString(),"title",a.title(),"winner",a.winner().name,"cycle",a.finalCycle(),"script",script(a.script(),a.gameId()),"seats",seats(a.seats()))
        if(a.publishedGrim().isPresent){
            val roles=JSONArray()
            for(p in a.publishedGrim().get()){
                val role=obj("peer",p.peerId().toString(),"id",p.roleId(),"name",p.roleLabel(),"team",p.team().name)
                if(a.gameId()==publishedTravellerGame&&publishedTravellerAlignment.containsKey(p.peerId()))role.put("alignment",if(publishedTravellerAlignment[p.peerId()]==true)"evil" else "good")
                roles.put(role)
            };x.put("published",roles)
        };return x
    }
    @Synchronized @Throws(IOException::class)
    override fun close(){
        if(closed)return;closed=true;listener.close()
        for(s in connections)try{s.close()}catch(_:IOException){}
        http.shutdownNow();domain.shutdownNow();guests.clear();requests.clear();pendingArtScript=null;pendingPublicArt=emptyMap();publicRoleArt=emptyMap();service.close()
    }

    companion object{
        private val RANDOM=SecureRandom()
        private const val MAX_BODY=4096
        private const val MAX_HEADER=8192
        private const val MAX_GUESTS=40
        private const val COOKIE="nocturne_guest"
        private val PUBLIC_ROLE_ID=Pattern.compile("[A-Za-z0-9_:-]{1,120}")
        private val PUBLIC_ART=Pattern.compile("assets/characters/public/[A-Za-z0-9_:-]{1,120}\\.webp")
        private val REQUEST_PATH=Pattern.compile("/[A-Za-z0-9_./-]{0,256}")
        private val PUBLIC_REQUEST_PATH=Pattern.compile("/assets/characters/public/[A-Za-z0-9_:-]{1,120}\\.webp")
        private val HEADER_KEY=Pattern.compile("[a-z0-9-]+")
        private val REQUEST_SPACE=Pattern.compile(" ")
        private val SEMICOLON=Pattern.compile(";")
        private val COOKIE_VALUE=Pattern.compile("[A-Za-z0-9_-]{43}")
        private val SCRIPT_LOGO=Pattern.compile("assets/script-logo/[a-f0-9-]{36}\\.png")
        private val CHARACTER=Pattern.compile("assets/characters/[A-Za-z0-9_-]{1,128}\\.webp")
        private val TOKEN=Pattern.compile("assets/token/(background-img|character-token-noise|clockface|shroud)\\.webp")
        private val EDITION=Pattern.compile("assets/editions/(tb_logo|bmr_logo|snv_logo|taf_logo)\\.webp")
        private val STATIC_ASSETS=setOf("index.html","app.js","night-audio.js","style.css","assets/script-logo.png","assets/community/ccc-parchment.png","assets/fonts/Metamorphous.woff2")

        @JvmStatic @Throws(IOException::class)
        fun open(dir:File,name:String?,local:ServerSocket,prefix:Int,assets:Assets):BrowserGameHost=BrowserGameHost(dir,name,local,prefix,assets)
        private fun javaTrim(s:String):String=s.trim{it.code<=32}
        private fun daemon(r:Runnable,n:String)=Thread(r,n).apply{isDaemon=true}
        private fun credential():String{
            val b=ByteArray(32);RANDOM.nextBytes(b)
            try{return Base64.getUrlEncoder().withoutPadding().encodeToString(b)}finally{b.fill(0)}
        }
        private fun localAddress(a:InetAddress?):Boolean=a is Inet4Address&&!a.isAnyLocalAddress&&(a.isSiteLocalAddress||a.isLinkLocalAddress||a.isLoopbackAddress)
        private fun label(raw:String?):String{
            val n=raw?.let(::javaTrim)?:""
            if(n.isEmpty()||n.length>48||n.chars().anyMatch{Character.isISOControl(it)})throw Failure(Code.INVALID_INPUT)
            return n
        }
        private fun little(raw:ByteArray,start:Int,length:Int):Long{
            var x=0L;for(i in 0 until length)x=x or ((raw[start+i].toInt() and 255).toLong() shl (8*i));return x
        }
        private fun four(b:ByteArray,at:Int,tag:String):Boolean{
            if(at+4>b.size)return false
            for(i in 0..3)if((b[at+i].toInt() and 255)!=tag[i].code)return false
            return true
        }
        private fun iconDimensions(w:Long,h:Long)=w>0&&h>0&&w<=320&&h<=320
        private fun validRoleWebp(raw:ByteArray?):Boolean{
            if(raw==null||raw.size<24||raw.size>512*1024||!four(raw,0,"RIFF")||!four(raw,8,"WEBP")||little(raw,4,4)!=raw.size-8L)return false
            var offset=12;var primary=0;var extended=false
            while(offset+8<=raw.size){
                val length=little(raw,offset+4,4);val start=offset+8
                if(length>raw.size-start||length+(length and 1)>raw.size-start)return false
                val next=start+length.toInt()+(length and 1).toInt()
                when{
                    four(raw,offset,"VP8X")->{if(extended||offset!=12||length!=10L||(raw[start].toInt() and 2)!=0||!iconDimensions(little(raw,start+4,3)+1,little(raw,start+7,3)+1))return false;extended=true}
                    four(raw,offset,"VP8L")->{if(length<5||(raw[start].toInt() and 255)!=0x2f)return false;val bits=little(raw,start+1,4);if(!iconDimensions((bits and 0x3fff)+1,((bits shr 14) and 0x3fff)+1))return false;primary++}
                    four(raw,offset,"VP8 ")->{if(length<10||(raw[start+3].toInt() and 255)!=0x9d||(raw[start+4].toInt() and 255)!=1||(raw[start+5].toInt() and 255)!=0x2a||!iconDimensions(little(raw,start+6,2) and 0x3fff,little(raw,start+8,2) and 0x3fff))return false;primary++}
                    four(raw,offset,"ANIM")||four(raw,offset,"ANMF")->return false
                };offset=next
            };return offset==raw.size&&primary==1
        }
        private fun line(input:InputStream,limit:Int):String{
            val b=ByteArrayOutputStream()
            repeat(limit){val c=input.read();if(c<0)throw EOFException();if(c==13){if(input.read()!=10)throw IOException();return b.toString("US-ASCII")};if(c<32||c>126)throw IOException();b.write(c)}
            throw IOException()
        }
        private fun obj(vararg kv:Any?):JSONObject{
            val x=JSONObject();var i=0;while(i<kv.size){x.put(kv[i] as String,kv[i+1]);i+=2};return x
        }
        private fun json(status:Int,value:JSONObject,cookie:String?):Result=Result(status,"application/json; charset=utf-8",value.toString().toByteArray(StandardCharsets.UTF_8),cookie)
        private fun err(status:Int,code:String):Result=json(status,obj("status","error","code",code),null)
        private fun seats(seats:List<SeatView>):JSONArray{
            val a=JSONArray();for(s in seats)a.put(obj("peer",s.peerId().toString(),"name",s.displayName(),"alive",s.alive(),"vote",s.deadVoteAvailable(),"claimed",s.claimed()));return a
        }
    }
}
