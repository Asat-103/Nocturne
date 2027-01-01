package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.File
import java.io.IOException
import java.util.Optional
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

/** Persistent local authority. Demo identities use a separate directory and are not network peers. */
class LocalTownClient private constructor(folder:File,initialName:String?,private val demo:Boolean):TownClient {
    private data class Identity(val demo:Boolean,val peers:List<Peer>)
    private class LocalAuth:AuthVerifier {
        private val sessions=HashMap<UUID,Peer>()
        @Synchronized fun attach(peer:Peer)=Session(UUID.randomUUID()).also{sessions[it.handle()!!]=peer}
        @Synchronized override fun require(session:Session?):Peer=if(session==null)throw Failure(Code.NOT_AUTHENTICATED) else sessions[session.handle()]?:throw Failure(Code.NOT_AUTHENTICATED)
    }
    private val auth=LocalAuth()
    private val service=DurableTownService.open(File(folder,"authority"),auth)
    private val actors:List<Peer>
    private val sessions=HashMap<UUID,Session>()
    private var actor:Peer
    private var activeReveal:EphemeralReveal?=null
    private var closed=false
    init {
        try{
            val identity=AtomicTownFile(File(folder,"local-identity.bin"))
            val id=if(identity.exists()){
                val loaded=identity.read{input->
                    val isDemo=input.readBoolean();val n=TownCodec.count(input);TownCodec.check(n in 1..8,"Invalid local identity count")
                    val peers=ArrayList<Peer>();val ids=HashSet<UUID>();repeat(n){val p=TownCodec.peer(input);TownCodec.check(ids.add(p.id()),"Duplicate local identity");peers.add(p)};Identity(isDemo,peers)
                }
                if(loaded.demo!=demo)throw IOException("Local/demo storage mismatch: use a separate directory");loaded
            }else{
                var name=initialName.orEmpty().trim{it<=' '};if(name.isEmpty())name=if(demo)"Demo Storyteller" else "Local player";name=name.take(60)
                val peers=ArrayList<Peer>();peers.add(Peer(UUID.randomUUID(),name));if(demo)for(k in 1..7)peers.add(Peer(UUID.randomUUID(),"Demo player $k"))
                val saved=Identity(demo,peers);identity.write{out->out.writeBoolean(saved.demo);TownCodec.rows(out,saved.peers.size);for(peer in saved.peers)TownCodec.peer(out,peer)};saved
            }
            if(!demo&&id.peers.size!=1||demo&&id.peers.size!=8)throw IOException("Invalid local mode identity")
            actors=TownProtocol.immutableList(id.peers);actor=actors[0];for(p in actors)sessions[p.id()]=auth.attach(p)
        }catch(e:IOException){service.close();throw e}catch(e:RuntimeException){service.close();throw e}
    }
    @Synchronized fun isDemo()=demo
    @Synchronized override fun peerId():UUID=actor.id()
    @Synchronized override fun displayName():String=actor.displayName()
    @Synchronized fun demoActors():List<Peer> = if(demo)actors else emptyList()
    @Synchronized fun switchDemoActor(id:UUID?){ensureOpen();if(!demo)throw Failure(Code.NOT_AUTHORIZED);val selected=actors.firstOrNull{it.id()==id}?:throw Failure(Code.NOT_AUTHORIZED);clearVolatileReveal();actor=selected}
    private fun ensureOpen(){check(!closed){"Town client closed"}}
    private fun session():Session{ensureOpen();return sessions.getValue(actor.id())}
    private fun submitAs(who:Peer,town:UUID,command:Command):Reply{
        val s=sessions.getValue(who.id());val epoch=if(command is AcceptInvite)0 else service.snapshot(s,town).membershipEpoch()
        return service.submit(s,Request(UUID.randomUUID(),town,epoch,command))
    }
    @Synchronized override fun listTowns():List<TownSummary> = service.listTowns(session())
    @Synchronized fun createTown(name:String?):TownCreated=service.submit(session(),Request(UUID.randomUUID(),null,0,CreateTown(name))) as TownCreated
    @Synchronized override fun snapshot(town:UUID):TownView=service.snapshot(session(),town)
    @Synchronized override fun catchUp(town:UUID,after:Long,max:Int):CatchUp=service.catchUp(session(),town,after,max)
    @Synchronized fun submit(town:UUID,command:Command):Reply{ensureOpen();return submitAs(actor,town,command)}
    @Synchronized override fun storytellerSnapshot(town:UUID,game:UUID):PrivateGrim=service.storytellerSnapshot(session(),town,game)
    @Synchronized fun claim(town:UUID,game:UUID,token:UUID):ClaimOutcome{
        val tap=System.nanoTime();clearVolatileReveal();val s=session();val epoch=service.snapshot(s,town).membershipEpoch()
        val out=service.claimAndReveal(s,ClaimRequest(UUID.randomUUID(),town,epoch,game,token));activeReveal=out.reveal().orElse(null)
        activeReveal?.let{it.limitToLocalTap(tap);if(it.remainingMillis()==0L){activeReveal=null;return ClaimOutcome(out.receipt(),Optional.empty())}}
        return out
    }
    @Synchronized override fun clearVolatileReveal(){activeReveal?.close();activeReveal=null}
    @Synchronized fun createDemoTown(name:String?):TownCreated{
        if(!demo)throw Failure(Code.NOT_AUTHORIZED);val made=createTown(name)
        for(p in actors)if(p.id()!=actor.id()){val inv=submitAs(actor,made.townId(),InviteMember(p.id())) as Invitation;submitAs(p,made.townId(),AcceptInvite(inv.inviteId()))};return made
    }
    @Synchronized fun demoJoinAll(town:UUID,game:UUID,count:Int){
        if(!demo)throw Failure(Code.NOT_AUTHORIZED);val g=snapshot(town).pinnedGame().orElseThrow{Failure(Code.STALE_GAME)}
        if(g.gameId()!=game)throw Failure(Code.STALE_GAME);if(g.storytellerId()!=actor.id())throw Failure(Code.NOT_AUTHORIZED);if(g.stage()!=Stage.JOINING)throw Failure(Code.WRONG_STAGE)
        TownProtocol.standardSplit(count,g.script().kind());if(count>7||count<g.seats().size)throw Failure(Code.COUNT_MISMATCH)
        val current=g.seats().mapTo(HashSet()){it.peerId()};for(p in actors){if(current.size==count)break;if(p.id()!=actor.id()&&p.id() !in current){submitAs(p,town,JoinGame(game));current.add(p.id())}}
        if(current.size!=count)throw Failure(Code.COUNT_MISMATCH)
    }
    private val localWorker=Executors.newSingleThreadExecutor{r->Thread(r,"Nocturne-Local-Town").apply{isDaemon=true}}
    @Volatile private var changed:Runnable=Runnable{}
    override fun onChanged(callback:Runnable?){changed=callback?:Runnable{}}
    override fun createTownAsync(name:String?):CompletableFuture<TownCreated> = CompletableFuture.supplyAsync({createTown(name).also{changed.run()}},localWorker)
    override fun submitAsync(town:UUID,command:Command):CompletableFuture<Reply> = CompletableFuture.supplyAsync({submit(town,command).also{changed.run()}},localWorker)
    override fun claimAsync(town:UUID,game:UUID,token:UUID):CompletableFuture<ClaimOutcome>{val tap=System.nanoTime();return CompletableFuture.supplyAsync({claim(town,game,token).also{it.reveal().ifPresent{reveal->reveal.limitToLocalTap(tap)};changed.run()}},localWorker)}
    @Synchronized @Throws(IOException::class) override fun close(){if(!closed){clearVolatileReveal();closed=true;localWorker.shutdownNow();service.close()}}
    companion object{
        @JvmStatic @Throws(IOException::class) fun open(privateDir:File,initialDisplayName:String?)=LocalTownClient(privateDir,initialDisplayName,false)
        @JvmStatic @Throws(IOException::class) fun openDemo(privateDir:File,initialDisplayName:String?)=LocalTownClient(privateDir,initialDisplayName,true)
    }
}
