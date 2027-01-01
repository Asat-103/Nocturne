package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.*
import java.util.*

/** Role-free authenticated public replica and chat-only outbox; private assignments are never persisted here. */
class PublicTownReplica private constructor(privateFolder:File,private val townId:UUID,private val localPeer:UUID,private val verifier:HostVerifier):AutoCloseable {
    @JvmRecord data class AuthenticatedHost(val peerId:UUID?,val stamp:AuthorityStamp?)
    fun interface HostVerifier { fun trusted(town:UUID,localPeer:UUID,authenticatedHost:AuthenticatedHost):Boolean }
    enum class Ingest { APPLIED, BUFFERED_GAP, DUPLICATE, REVOKED }
    private val lease=AtomicTownFile.Lease(File(privateFolder,"public-replica.lock"))
    private val file=AtomicTownFile(File(privateFolder,"public-replica.bin"))
    private var host:AuthenticatedHost?=null
    private var projection:TownView?=null
    private var floor=1L;private var cursor=0L
    private var revoked=false;private var closed=false;private var failed=false
    private val history=TreeMap<Long,EventFrame>();private val pending=TreeMap<Long,EventFrame>()
    private val outbox=LinkedHashMap<UUID,Request>()
    init { try{if(file.exists())file.read{read(it);true}}catch(err:IOException){lease.close();throw err}catch(err:RuntimeException){lease.close();throw err} }
    private fun ready(){check(!closed&&!failed){"Public replica closed or uncertain state"}}
    private fun visible():TownView{ready();require(!revoked,Code.REPLICA_REVOKED);return projection?:throw Failure(Code.STALE_AUTHORITY)}
    private fun trusted(source:AuthenticatedHost?):AuthenticatedHost {
        ready();val stamp=source?.stamp
        require(source!=null&&source.peerId!=null&&stamp!=null&&stamp.authorityId()!=null&&stamp.hostSession()!=null&&stamp.generation()>=1&&verifier.trusted(townId,localPeer,source),Code.NOT_AUTHORIZED)
        return source!!
    }
    private fun current(source:AuthenticatedHost?){trusted(source);require(host!=null&&host==source,Code.STALE_AUTHORITY)}
    private fun save(){try{file.write(::write)}catch(err:IOException){failed=true;throw IllegalStateException("Public replica storage unavailable",err)}catch(err:RuntimeException){failed=true;throw IllegalStateException("Public replica storage unavailable",err)}}
    /** Authenticated snapshots can only rebind the same persistent authority at a nondecreasing generation. */
    @Synchronized fun bind(source:AuthenticatedHost?,snapshot:TownView?,earliestVisibleSequence:Long){
        val authenticated=trusted(source)
        require(snapshot!=null&&snapshot.townId()==townId&&snapshot.members().any{it.peerId()==localPeer},Code.NOT_AUTHORIZED)
        val view=snapshot!!;validateTown(view);require(earliestVisibleSequence>=1&&earliestVisibleSequence<=view.sequence(),Code.STALE_CURSOR)
        val existing=host
        if(existing!=null){
            val old=existing.stamp!!;val next=authenticated.stamp!!
            require(old.authorityId()==next.authorityId()&&next.generation()>=old.generation(),Code.STALE_AUTHORITY)
            require(next.generation()>old.generation()||existing==authenticated,Code.STALE_AUTHORITY)
            projection?.let{require(view.sequence()>=it.sequence()&&view.membershipEpoch()>=it.membershipEpoch(),Code.STALE_CURSOR)}
            require(earliestVisibleSequence>=floor,Code.STALE_MEMBERSHIP)
            if(revoked)require(earliestVisibleSequence>floor,Code.REPLICA_REVOKED)
        }
        if(projection==null||earliestVisibleSequence>floor){history.clear();pending.clear();outbox.clear();cursor=earliestVisibleSequence-1}
        if(existing!=null&&existing!=authenticated)pending.clear()
        floor=earliestVisibleSequence;projection=view;host=authenticated;revoked=false;save()
    }
    @Synchronized fun snapshot():Optional<TownView>{ready();return if(revoked)Optional.empty()else Optional.ofNullable(projection)}
    @Synchronized fun history():List<EventFrame>{ready();return if(revoked)emptyList()else TownProtocol.immutableList(ArrayList(history.values))}
    @Synchronized fun cursor():Long{ready();return cursor}
    @Synchronized fun earliestVisibleSequence():Long{ready();return floor}
    @Synchronized fun revoked():Boolean{ready();return revoked}
    @Synchronized fun boundHost():Optional<AuthenticatedHost>{ready();return Optional.ofNullable(host)}
    @Synchronized fun ingest(source:AuthenticatedHost?,event:EventFrame?):Ingest {
        current(source);visible();require(event!=null&&event.townId()==townId&&event.sequence()>=floor&&event.membershipEpoch()>=1,Code.REPLICA_CONFLICT)
        val frame=event!!;validateEvent(frame);val seq=frame.sequence()
        if(seq<=cursor){require(frame==history[seq],Code.REPLICA_CONFLICT);return Ingest.DUPLICATE}
        if(seq>cursor+1){
            val old=pending[seq];if(old!=null){require(old==frame,Code.REPLICA_CONFLICT);return Ingest.DUPLICATE}
            require(pending.size<MAX_GAPS&&seq-cursor<=MAX_GAP_DISTANCE,Code.STALE_CURSOR);pending[seq]=frame;save();return Ingest.BUFFERED_GAP
        }
        val oldHistory=TreeMap(history);val oldPending=TreeMap(pending);val oldOutbox=LinkedHashMap(outbox)
        val prior=projection;val oldRevoked=revoked;val oldCursor=cursor
        try{
            append(frame)
            while(!revoked&&pending.containsKey(cursor+1))append(pending.remove(cursor+1)!!)
        }catch(e:RuntimeException){history.clear();history.putAll(oldHistory);pending.clear();pending.putAll(oldPending);outbox.clear();outbox.putAll(oldOutbox);projection=prior;revoked=oldRevoked;cursor=oldCursor;throw e}
        save();return if(revoked)Ingest.REVOKED else Ingest.APPLIED
    }
    private fun append(event:EventFrame){
        require(event.sequence()==cursor+1,Code.REPLICA_CONFLICT)
        if(history.isNotEmpty()){
            val previous=history.lastEntry().value.membershipEpoch();val member=event.payload() is MemberJoined||event.payload() is MemberRemoved
            require(event.membershipEpoch()==previous+(if(member)1 else 0),Code.REPLICA_CONFLICT)
        }
        cursor=event.sequence();history[cursor]=event
        val d=event.payload()
        if(d is MemberRemoved&&d.peerId()==localPeer){revokeInternal();return}
        val view=projection!!
        if(event.sequence()<=view.sequence())return
        require(event.sequence()==view.sequence()+1,Code.REPLICA_CONFLICT)
        val changesMembership=d is MemberJoined||d is MemberRemoved;val nextEpoch=view.membershipEpoch()+(if(changesMembership)1 else 0)
        require(event.membershipEpoch()==nextEpoch,Code.REPLICA_CONFLICT)
        val members=ArrayList(view.members());var pin=view.pinnedGame();val archives=ArrayList(view.archivedGames())
        when(d){
            is MemberJoined->{require(!d.member().owner()&&members.none{it.peerId()==d.member().peerId()},Code.REPLICA_CONFLICT);members.add(d.member())}
            is MemberRemoved->{require(members.any{it.peerId()==d.peerId()&&!it.owner()},Code.REPLICA_CONFLICT);members.removeAll{it.peerId()==d.peerId()}}
            is ChatPosted->require(members.any{it.peerId()==d.author()},Code.REPLICA_CONFLICT)
            is GameChanged->{
                val g=d.game();validateGame(g)
                if(d.kind()==Change.GAME_CREATED)require(!pin.isPresent&&g.stage()==Stage.JOINING&&g.revision()==1L,Code.REPLICA_CONFLICT)
                else{
                    require(pin.isPresent,Code.REPLICA_CONFLICT);val previous=pin.get()
                    require(previous.gameId()==g.gameId()&&previous.storytellerId()==g.storytellerId()&&previous.script()==g.script()&&g.revision()==previous.revision()+1,Code.REPLICA_CONFLICT)
                    if(previous.slots().isNotEmpty()){
                        require(g.slots().size==previous.slots().size,Code.REPLICA_CONFLICT)
                        for(k in g.slots().indices){val old=previous.slots()[k];val next=g.slots()[k];require(old.number()==next.number()&&old.tokenId()==next.tokenId()&&(!old.claimed()||next.claimed()),Code.REPLICA_CONFLICT)}
                    }
                };pin=Optional.of(g)
            }
            is GameArchived->{require(pin.isPresent&&pin.get().gameId()==d.archive().gameId()&&pin.get().stage()==Stage.PLAYING,Code.REPLICA_CONFLICT);validateArchive(d.archive());archives.add(d.archive());pin=Optional.empty()}
            is GameCancelled->{require(pin.isPresent&&pin.get().gameId()==d.gameId()&&pin.get().stage()!=Stage.PLAYING,Code.REPLICA_CONFLICT);pin=Optional.empty()}
            else->throw Failure(Code.REPLICA_CONFLICT)
        }
        val next=TownView(townId,view.name(),nextEpoch,event.sequence(),members,pin,archives);validateTown(next);projection=next
    }
    private fun revokeInternal(){revoked=true;projection=null;history.clear();pending.clear();outbox.clear()}
    @Synchronized fun revokeByAuthenticatedHost(source:AuthenticatedHost?){current(source);revokeInternal();save()}
    @Synchronized fun queueChat(requestId:UUID?,text:String?):Request {
        val view=visible();val trimmed=text?.trim{it<=' '}
        require(requestId!=null&&trimmed!=null&&trimmed.isNotEmpty()&&trimmed.length<=4000,Code.INVALID_INPUT)
        val id=requestId!!;val command=SendChat(trimmed!!)
        outbox[id]?.let{require(it.command()==command,Code.REQUEST_CONFLICT);return it}
        require(outbox.size<1000,Code.INVALID_INPUT);val request=Request(id,townId,view.membershipEpoch(),command);outbox[id]=request;save();return request
    }
    @Synchronized fun queuedChat():List<Request>{ready();return if(revoked)emptyList()else TownProtocol.immutableList(ArrayList(outbox.values))}
    @Synchronized fun acknowledgeChat(source:AuthenticatedHost?,requestId:UUID?,receipt:Receipt?):Boolean {
        current(source);visible();require(receipt!=null&&receipt.sequence()>=1&&receipt.gameId()==null,Code.REPLICA_CONFLICT)
        if(outbox.remove(requestId)==null)return false;save();return true
    }
    @Synchronized fun cancelQueuedChat(requestId:UUID?){visible();if(outbox.remove(requestId)!=null)save()}
    private fun write(out:DataOutputStream){
        TownCodec.uuid(out,townId);TownCodec.uuid(out,localPeer);out.writeBoolean(revoked);out.writeLong(floor);out.writeLong(cursor)
        out.writeBoolean(host!=null);host?.let{TownCodec.uuid(out,it.peerId);TownCodec.stamp(out,it.stamp!!)}
        out.writeBoolean(projection!=null);projection?.let{TownCodec.town(out,it)}
        TownCodec.rows(out,history.size);for(e in history.values)TownCodec.event(out,e)
        TownCodec.rows(out,pending.size);for(e in pending.values)TownCodec.event(out,e)
        TownCodec.rows(out,outbox.size);for(r in outbox.values)TownCodec.outgoingChat(out,r)
    }
    private fun read(input:DataInputStream){
        TownCodec.check(townId==TownCodec.id(input)&&localPeer==TownCodec.id(input),"Replica ownership mismatch");revoked=input.readBoolean();floor=input.readLong();cursor=input.readLong();TownCodec.check(floor>=1&&cursor>=floor-1,"Invalid cursor")
        if(input.readBoolean())host=AuthenticatedHost(TownCodec.id(input),TownCodec.stamp(input));if(input.readBoolean())projection=TownCodec.town(input)
        var n=TownCodec.count(input);repeat(n){k->val e=TownCodec.event(input);TownCodec.check(e.townId()==townId&&e.sequence()==floor+k&&history.put(e.sequence(),e)==null,"Invalid history")}
        n=TownCodec.count(input);TownCodec.check(n<=MAX_GAPS,"Too many buffered gaps");repeat(n){val e=TownCodec.event(input);TownCodec.check(e.townId()==townId&&e.sequence()>cursor+1&&pending.put(e.sequence(),e)==null,"Invalid pending event")}
        n=TownCodec.count(input);TownCodec.check(n<=1000,"Too many outbox messages");repeat(n){val r=TownCodec.outgoingChat(input);TownCodec.check(r.townId()==townId&&outbox.put(r.requestId() ?: throw IOException("Invalid request ID"),r)==null,"Invalid outbox")}
        if(revoked)TownCodec.check(projection==null&&history.isEmpty()&&pending.isEmpty()&&outbox.isEmpty(),"Revoked replica contains data")
        else{
            val view=projection;TownCodec.check(view!=null&&host!=null&&view.townId()==townId&&cursor==floor+history.size-1L,"Invalid bound replica")
            try{validateTown(view!!);for(e in history.values)validateEvent(e);for(e in pending.values)validateEvent(e)}catch(_:Failure){throw IOException("Invalid stored public projection")}
        }
    }
    @Synchronized @Throws(IOException::class) override fun close(){if(!closed){closed=true;lease.close()}}
    companion object {
        private const val MAX_GAPS=256;private const val MAX_GAP_DISTANCE=4096L
        private fun require(cond:Boolean,code:Code){if(!cond)throw Failure(code)}
        @JvmStatic @Throws(IOException::class) fun open(privatePlayerFolder:File,town:UUID,localPeer:UUID,verifier:HostVerifier)=PublicTownReplica(privatePlayerFolder,town,localPeer,verifier)
        private fun validateEvent(event:EventFrame){val p=event.payload();require(p!=null,Code.REPLICA_CONFLICT);if(p is GameChanged)validateGame(p.game());if(p is GameArchived)validateArchive(p.archive())}
        private fun validateTown(t:TownView){
            require(t.sequence()>=1&&t.membershipEpoch()>=1&&t.name()!=null,Code.REPLICA_CONFLICT)
            val members=HashSet<UUID>();var owners=0;for(m in t.members()){require(m.peerId()!=null&&m.displayName()!=null&&members.add(m.peerId()),Code.REPLICA_CONFLICT);if(m.owner())owners++}
            require(owners==1,Code.REPLICA_CONFLICT)
            if(t.pinnedGame().isPresent){val g=t.pinnedGame().get();validateGame(g);require(members.contains(g.storytellerId()),Code.REPLICA_CONFLICT);for(seat in g.seats())require(members.contains(seat.peerId()),Code.REPLICA_CONFLICT)}
            val archived=HashSet<UUID>();for(a in t.archivedGames()){validateArchive(a);require(archived.add(a.gameId()),Code.REPLICA_CONFLICT)}
        }
        private fun validateGame(game:GameView?){
            require(game!=null&&game.gameId()!=null&&game.storytellerId()!=null&&game.script()!=null&&game.script().kind()!=null&&game.stage()!=null&&game.revision()>=1,Code.REPLICA_CONFLICT)
            val g=game!!;val seats=HashSet<UUID>();var claimed=0
            for(seat in g.seats()){require(seat.peerId()!=null&&seat.peerId()!=g.storytellerId()&&seats.add(seat.peerId())&&(!seat.alive()||!seat.deadVoteAvailable()),Code.REPLICA_CONFLICT);if(seat.claimed())claimed++}
            require(seats.size<=20&&(if(g.stage()==Stage.PLAYING)g.lockedCount()else seats.size)<=(if(g.script().kind()==ScriptKind.TEENSYVILLE)7 else 20),Code.REPLICA_CONFLICT)
            val tokens=HashSet<UUID>();val free=HashSet<UUID>();var picked=0
            for(k in g.slots().indices){val slot=g.slots()[k];require(slot.number()==k+1&&slot.tokenId()!=null&&tokens.add(slot.tokenId()),Code.REPLICA_CONFLICT);if(slot.claimed())picked++ else free.add(slot.tokenId())}
            val available=HashSet(g.availableTokens());require(available.size==g.availableTokens().size&&free==available&&(if(g.stage()==Stage.PLAYING)claimed==seats.size&&picked==g.lockedCount()else picked==claimed),Code.REPLICA_CONFLICT)
            if(g.stage()==Stage.JOINING||g.stage()==Stage.LOCKED)require(g.slots().isEmpty()&&claimed==0,Code.REPLICA_CONFLICT)else require(g.slots().size==g.lockedCount(),Code.REPLICA_CONFLICT)
            if(g.stage()!=Stage.JOINING)require(g.lockedCount()>=5&&(if(g.stage()==Stage.PLAYING)seats.size>=g.lockedCount()&&seats.size-g.lockedCount()<=5 else g.lockedCount()==seats.size),Code.REPLICA_CONFLICT)
            if(g.stage()==Stage.PLAYING)require(g.phase()!=null&&g.cycle()>=1&&free.isEmpty(),Code.REPLICA_CONFLICT)else require(g.phase()==null&&g.cycle()==0,Code.REPLICA_CONFLICT)
        }
        private fun validateArchive(archive:ArchiveView?){
            require(archive!=null&&archive.gameId()!=null&&archive.storytellerId()!=null&&archive.script()!=null&&archive.winner()!=null&&archive.playerCount()>=5&&archive.seats().size>=archive.playerCount()&&archive.seats().size-archive.playerCount()<=5&&archive.finalCycle()>=1,Code.REPLICA_CONFLICT)
            val a=archive!!
            if(a.publishedGrim().isPresent){val seats=HashSet<UUID>();val roles=HashSet<UUID>();for(seat in a.seats())seats.add(seat.peerId());for(r in a.publishedGrim().get())require(r.peerId()!=null&&r.roleId()!=null&&r.roleLabel()!=null&&r.team()!=null&&roles.add(r.peerId()),Code.REPLICA_CONFLICT);require(roles==seats,Code.REPLICA_CONFLICT)}
        }
    }
}
