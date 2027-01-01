package com.nocturne.towns

import java.io.*
import java.security.SecureRandom
import java.util.*
import com.nocturne.towns.TownProtocol.*
import com.nocturne.towns.TownProtocol.Companion.immutableList
import com.nocturne.towns.TownProtocol.Companion.standardSplit

/** Serialized Storyteller authority. The durable wrapper commits before returning targeted reveals. */
class TownAuthority private constructor(private val auth:AuthVerifier, input:DataInputStream?):TownTransport {
    constructor(auth:AuthVerifier):this(auth,null)
    private val randomness=SecureRandom()
    private val towns=LinkedHashMap<UUID,Town>()
    private val createReplays=HashMap<Key,Replay>()
    init { if(input!=null) restoreBody(input) }
    // Record-compatible hash ordering for durable maps (Java record combines without initial +31).
    private data class Key(val peer:UUID,val request:UUID)
    private data class Replay(val digest:String,val reply:Reply?,val error:Code?)
    private data class Member(val peer:Peer,val joinedAt:Long)
    private data class Invite(val intendedPeer:UUID)
    private data class StoredArchive(val sequence:Long,val archive:ArchiveView)
    private data class Assignment(val token:UUID,val initial:RoleSpec,val role:RoleSpec,val shown:RoleSpec)
    private class Seat(val peer:UUID) {var alive=true;var deadVoteAvailable=false;var nameOverride:String?=null}
    private class Game(val id:UUID,val storyteller:UUID,val title:String,val script:ScriptRef) {
        constructor(storyteller:UUID,title:String,script:ScriptRef):this(UUID.randomUUID(),storyteller,title,script)
        var stage=Stage.JOINING;var revision=1L;var lockedCount=0;var cycle=0;var phase:Phase?=null
        val seats=ArrayList<Seat>();var standard:Distribution?=null
        var bag:List<RoleSpec> = emptyList();var shownBag:List<RoleSpec> = emptyList();var adjustmentReason=""
        val slotOrder=ArrayList<UUID>();val available=LinkedHashMap<UUID,RoleSpec>();val shownAvailable=LinkedHashMap<UUID,RoleSpec>()
        val travellers=LinkedHashMap<UUID,TravellerInfo>();val assigned=HashMap<UUID,Assignment>()
        val reserved=LinkedHashMap<UUID,UUID>() // private gardener peer -> currently reserved concealed slot
    }
    private class Town(val id:UUID,val owner:UUID,val name:String) {
        var epoch=1L;var seq=0L
        val members=LinkedHashMap<UUID,Member>();val invites=HashMap<UUID,Invite>();val replay=HashMap<Key,Replay>()
        val events=ArrayList<EventFrame>();val archives=ArrayList<StoredArchive>();var game:Game?=null
        constructor(owner:Peer,name:String):this(UUID.randomUUID(),owner.id(),name){members[owner.id()]=Member(owner,1)}
    }
    private fun townFor(id:UUID?,actor:UUID):Town {
        val t=towns[id];check(t!=null && t.members.containsKey(actor),Code.NOT_AUTHORIZED);return t!!
    }
    @Synchronized override fun submit(session:Session?,request:Request?):Reply {
        val peer=auth.require(session);check(request!=null && request.command()!=null,Code.INVALID_INPUT);val r=request!!
        val key=Key(peer.id(),requireRequestId(r.requestId()));val actor=peer.id();val cmd=r.command()!!;val digest=fingerprint(r)
        if(cmd is CreateTown){
            check(r.townId()==null && r.membershipEpoch()==0L,Code.INVALID_INPUT)
            return dedup(createReplays,key,digest){
                val t=Town(peer,text(cmd.name(),80));towns[t.id]=t
                append(t,TownOpened(t.name,memberView(t,t.members.getValue(actor))));TownCreated(t.id,t.seq,t.epoch)
            }
        }
        if(cmd is AcceptInvite){
            val t=towns[r.townId()];check(t!=null && r.membershipEpoch()==0L,Code.NOT_AUTHORIZED);t!!
            existing(t.replay,key,digest)?.let {check(t.members.containsKey(actor),Code.NOT_AUTHORIZED);return it.reply!!}
            val invite=t.invites[cmd.inviteId()];check(invite!=null && actor==invite.intendedPeer,Code.INVITE_INVALID)
            return dedup(t.replay,key,digest){
                check(!t.members.containsKey(actor),Code.ALREADY_MEMBER);t.invites.remove(cmd.inviteId());t.epoch++
                val m=Member(peer,t.seq+1);t.members[actor]=m;append(t,MemberJoined(memberView(t,m)));townReceipt(t)
            }
        }
        val t=townFor(r.townId(),actor)
        if(cmd is ClaimToken)throw Failure(Code.INVALID_INPUT)
        return dedup(t.replay,key,digest){epoch(t,r.membershipEpoch());apply(t,actor,cmd)}
    }
    private fun apply(t:Town,actor:UUID,cmd:Command):Reply = when(cmd){
        is InviteMember->{
            check(actor==t.owner,Code.NOT_AUTHORIZED);check(cmd.peerId()!=null && !t.members.containsKey(cmd.peerId()),Code.INVALID_INPUT)
            val id=UUID.randomUUID();t.invites[id]=Invite(cmd.peerId()!!);Invitation(t.id,id,cmd.peerId()!!)
        }
        is RemoveMember->{
            check(actor==t.owner,Code.NOT_AUTHORIZED);check(cmd.peerId()!=null && cmd.peerId()!=t.owner,Code.INVALID_INPUT)
            check(t.members.containsKey(cmd.peerId()),Code.INVALID_INPUT)
            t.game?.let {g->check(g.storyteller!=cmd.peerId() && g.seats.none{it.peer==cmd.peerId()},Code.PARTICIPANT_ACTIVE)}
            t.members.remove(cmd.peerId());t.invites.entries.removeIf{it.value.intendedPeer==cmd.peerId()}
            t.epoch++;append(t,MemberRemoved(cmd.peerId()!!));townReceipt(t)
        }
        is SendChat->{append(t,ChatPosted(actor,text(cmd.text(),4000)));townReceipt(t)}
        is CreateGame->{
            check(t.game==null,Code.GAME_PINNED);val source=cmd.script();check(source!=null && source.kind()!=null,Code.INVALID_INPUT)
            val g=Game(actor,text(cmd.title(),120),validateScript(source));t.game=g
            append(t,GameChanged(Change.GAME_CREATED,gameView(t,g)));Receipt(t.seq,t.epoch,g.id,g.revision)
        }
        is JoinGame->{
            val g=active(t,cmd.gameId());stage(g,Stage.JOINING);check(g.storyteller!=actor,Code.NOT_PLAYER)
            check(g.seats.none{it.peer==actor},Code.INVALID_INPUT)
            check(g.seats.size < if(g.script.kind()==ScriptKind.TEENSYVILLE) 7 else 20,Code.PLAYER_LIMIT)
            g.seats.add(Seat(actor));changed(t,g,Change.JOINED)
        }
        is LeaveGame->{val g=active(t,cmd.gameId());stage(g,Stage.JOINING);g.seats.remove(seat(g,actor));changed(t,g,Change.LEFT)}
        is LockGame->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.JOINING)
            val split=standardSplit(cmd.count(),g.script.kind());check(g.seats.size==cmd.count(),Code.COUNT_MISMATCH)
            g.lockedCount=cmd.count();g.standard=split;g.stage=Stage.LOCKED;changed(t,g,Change.LOCKED)
        }
        is SetBag->prepareBag(t,actor,cmd.gameId(),cmd.expectedRevision(),cmd.roles()?.map{BagEntry(it,it)},cmd.adjustmentReason())
        is SetPrivateBag->prepareBag(t,actor,cmd.gameId(),cmd.expectedRevision(),cmd.entries(),cmd.adjustmentReason())
        is UpdatePrivateRole->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING);val old=g.assigned[cmd.peerId()];check(old!=null,Code.NOT_PLAYER)
            val role=validateRole(cmd.actual());g.assigned[cmd.peerId()!!]=Assignment(old!!.token,old.initial,role,old.shown)
            Receipt(t.seq,t.epoch,g.id,g.revision)
        }
        is PublishBag->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.LOCKED)
            check(g.bag.size==g.lockedCount,Code.BAG_INVALID)
            publish(t,g,null)
        }
        is PublishGardenedBag->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.LOCKED)
            val seats=cmd.seats();check(seats!=null&&seats.size==g.lockedCount&&seats.toSet()==g.seats.map{it.peer}.toSet(),Code.BAG_INVALID)
            prepareBag(t,actor,g.id,g.revision,cmd.entries(),cmd.adjustmentReason())
            publish(t,g,seats)
        }
        is StartGame->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.DRAWING)
            check(g.assigned.size==g.lockedCount && g.available.isEmpty(),Code.UNCLAIMED)
            g.stage=Stage.PLAYING;g.phase=Phase.NIGHT;g.cycle=1;changed(t,g,Change.PLAY_STARTED)
        }
        is ReorderSeats->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());check(g.stage!=Stage.JOINING,Code.WRONG_STAGE)
            val order=cmd.seatOrder();check(order!=null && order.size==g.seats.size && HashSet(order).size==order.size,Code.INVALID_INPUT)
            val sorted=order!!.map{seat(g,it)};g.seats.clear();g.seats.addAll(sorted);changed(t,g,Change.SEATING)
        }
        is SetPublicPhase->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING);check(cmd.phase()!=null && cmd.cycle() in 1..10000,Code.INVALID_INPUT)
            g.phase=cmd.phase();g.cycle=cmd.cycle();changed(t,g,Change.PHASE)
        }
        is SetPublicSeatName->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());check(g.stage!=Stage.JOINING,Code.WRONG_STAGE)
            seat(g,cmd.peerId()).nameOverride=text(cmd.name(),60);changed(t,g,Change.STATUS)
        }
        is AdvancePhase->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING)
            if(g.phase==Phase.NIGHT)g.phase=Phase.DAY else{g.phase=Phase.NIGHT;g.cycle++}
            changed(t,g,Change.PHASE)
        }
        is AddTraveller->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING)
            check(cmd.peerId()!=null && cmd.peerId()!=g.storyteller && t.members.containsKey(cmd.peerId()),Code.NOT_PLAYER)
            check(g.seats.none{it.peer==cmd.peerId()},Code.INVALID_INPUT);check(g.seats.size<20 && g.travellers.size<5,Code.PLAYER_LIMIT)
            val role=travellerRole(cmd.character());g.travellers[cmd.peerId()!!]=TravellerInfo(cmd.peerId()!!,role,cmd.evil());g.seats.add(Seat(cmd.peerId()!!));changed(t,g,Change.JOINED)
        }
        is UpdateTraveller->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING)
            val old=g.travellers[cmd.peerId()];check(old!=null,Code.NOT_PLAYER)
            val role=travellerRole(cmd.character());g.travellers[cmd.peerId()!!]=TravellerInfo(cmd.peerId()!!,role,cmd.evil())
            if(old!!.character()!=role)changed(t,g,Change.STATUS)else Receipt(t.seq,t.epoch,g.id,g.revision)
        }
        is RemoveTraveller->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING)
            check(g.travellers.containsKey(cmd.peerId()),Code.NOT_PLAYER);g.travellers.remove(cmd.peerId());g.seats.remove(seat(g,cmd.peerId()));changed(t,g,Change.LEFT)
        }
        is SetSeatStatus->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING)
            check(!cmd.alive() || !cmd.deadVoteAvailable(),Code.INVALID_INPUT);val s=seat(g,cmd.peerId());s.alive=cmd.alive();s.deadVoteAvailable=cmd.deadVoteAvailable();changed(t,g,Change.STATUS)
        }
        is CancelGame->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());check(g.stage!=Stage.PLAYING,Code.WRONG_STAGE)
            append(t,GameCancelled(g.id,g.storyteller,g.title,g.script,g.seats.size));clearGame(t,g);Receipt(t.seq,t.epoch,g.id,g.revision+1)
        }
        is FinishGame->{
            val g=storyteller(t,actor,cmd.gameId(),cmd.expectedRevision());stage(g,Stage.PLAYING);check(cmd.winner()!=null,Code.INVALID_INPUT)
            val published=if(cmd.publishGrim())Optional.of(immutableList(g.seats.map{s->val tr=g.travellers[s.peer];val role=if(tr==null)g.assigned.getValue(s.peer).role else RoleSpec(tr.character().id(),tr.character().name(),Team.TRAVELLER);PublishedRole(s.peer,role.id()!!,role.label()!!,role.team()!!)}))else Optional.empty()
            val archive=ArchiveView(g.id,g.storyteller,g.title,g.script,g.lockedCount,g.cycle,cmd.winner()!!,seats(t,g),published)
            append(t,GameArchived(archive));t.archives.add(StoredArchive(t.seq,archive));clearGame(t,g);Receipt(t.seq,t.epoch,g.id,g.revision+1)
        }
        else->throw Failure(Code.INVALID_INPUT)
    }
    private fun prepareBag(t:Town,actor:UUID,game:UUID?,revision:Long,entries:List<BagEntry>?,adjustmentReason:String?):Reply {
        val g=storyteller(t,actor,game,revision);stage(g,Stage.LOCKED);check(entries!=null && entries.size==g.lockedCount,Code.BAG_INVALID)
        val actual=ArrayList<RoleSpec>();val shown=ArrayList<RoleSpec>();val byId=HashMap<String,RoleSpec>();val totals=IntArray(Team.values().size)
        entries!!.forEach{entry->val role=validateRole(entry.actual());val display=validateRole(entry.shown());val old=byId.putIfAbsent(role.id()!!,role);check(old==null || old==role,Code.BAG_INVALID)
            actual.add(role);shown.add(display);totals[role.team()!!.ordinal]++}
        val distribution=Distribution(totals[0],totals[1],totals[2],totals[3],totals[4]);val reason=javaTrim(adjustmentReason);check(reason.length<=400,Code.BAG_INVALID);check(distribution==g.standard || reason.isNotEmpty(),Code.BAG_INVALID)
        g.bag=immutableList(actual);g.shownBag=immutableList(shown);g.adjustmentReason=reason;return changed(t,g,Change.PREPARING)
    }
    /** Public slots remain identical for gardened or shuffled draws. The reserved mapping is never a public view field. */
    private fun publish(t:Town,g:Game,seats:List<UUID>?):Receipt {
        val indices=g.bag.indices.toMutableList();Collections.shuffle(indices,randomness)
        indices.forEach{index->val token=UUID.randomUUID();g.slotOrder.add(token);g.available[token]=g.bag[index];g.shownAvailable[token]=g.shownBag[index];if(seats!=null)g.reserved[seats[index]]=token}
        g.stage=Stage.DRAWING;return changed(t,g,Change.BAG_PUBLISHED)
    }
    @Synchronized override fun claimAndReveal(session:Session?,request:ClaimRequest?):ClaimOutcome {
        val peer=auth.require(session);check(request!=null,Code.INVALID_INPUT);val r=request!!;requireRequestId(r.requestId())
        val t=townFor(r.townId(),peer.id());active(t,r.gameId());val key=Key(peer.id(),r.requestId()!!);val digest=fingerprint(r)
        existing(t.replay,key,digest)?.let {check(it.reply is Claimed,Code.REQUEST_CONFLICT);return ClaimOutcome(it.reply as Claimed,Optional.empty())}
        try {
            epoch(t,r.membershipEpoch());val g=active(t,r.gameId());stage(g,Stage.DRAWING);seat(g,peer.id());check(!g.assigned.containsKey(peer.id()),Code.ALREADY_CLAIMED)
            check(g.available.containsKey(r.tokenId()),Code.TOKEN_UNAVAILABLE)
            // A gardened guest may tap any still-free slot. Swap its private payload
            // with their reserved payload and update the other reservation atomically.
            if(g.reserved.isNotEmpty()){
                val own=g.reserved[peer.id()];check(own!=null,Code.BAG_INVALID)
                val clicked=r.tokenId()!!
                if(own!=clicked){
                    val owner=g.reserved.entries.firstOrNull{it.value==clicked};check(owner!=null,Code.BAG_INVALID)
                    val source=own!!;val actual=g.available.getValue(source);val shown=g.shownAvailable.getValue(source)
                    g.available[source]=g.available.getValue(clicked);g.shownAvailable[source]=g.shownAvailable.getValue(clicked)
                    g.available[clicked]=actual;g.shownAvailable[clicked]=shown;owner!!.setValue(source)
                }
                g.reserved.remove(peer.id())
            }
            val role=g.available[r.tokenId()];check(role!=null,Code.TOKEN_UNAVAILABLE)
            // Claim and issuance are one serialized operation; cache only role-free receipt.
            val shown=g.shownAvailable.remove(r.tokenId());check(shown!=null,Code.BAG_INVALID);g.available.remove(r.tokenId());g.assigned[peer.id()]=Assignment(r.tokenId()!!,role!!,role,shown!!)
            val result=changed(t,g,Change.CLAIMED);val claim=Claimed(g.id,r.tokenId()!!,result.sequence(),t.epoch,g.revision);t.replay[key]=Replay(digest,claim,null)
            return ClaimOutcome(claim,Optional.of(EphemeralReveal(shown)))
        }catch(failure:Failure){t.replay[key]=Replay(digest,null,failure.code());throw failure}
    }
    @Synchronized override fun listTowns(session:Session?):List<TownSummary>{
        val p=auth.require(session);return immutableList(towns.values.filter{it.members.containsKey(p.id())}.map{TownSummary(it.id,it.name,it.epoch,it.seq)})
    }
    @Synchronized override fun snapshot(session:Session?,town:UUID?):TownView{
        val p=auth.require(session);val t=townFor(town,p.id());val m=t.members.getValue(p.id())
        return TownView(t.id,t.name,t.epoch,t.seq,t.members.values.map{memberView(t,it)},Optional.ofNullable(t.game?.let{gameView(t,it)}),t.archives.filter{it.sequence>=m.joinedAt}.map{it.archive})
    }
    @Synchronized override fun catchUp(session:Session?,town:UUID?,after:Long,limit:Int):CatchUp{
        val p=auth.require(session);val t=townFor(town,p.id());val floor=t.members.getValue(p.id()).joinedAt
        check(after>=0 && after<=t.seq,Code.STALE_CURSOR);check(limit in 1..256,Code.INVALID_INPUT)
        val cursor=maxOf(after,floor-1);val events=t.events.asSequence().filter{it.sequence()>cursor}.take(limit).toList()
        return CatchUp(floor,events.lastOrNull()?.sequence()?:cursor,t.seq,t.epoch,events)
    }
    @Synchronized override fun storytellerSnapshot(session:Session?,town:UUID?,game:UUID?):PrivateGrim{
        val p=auth.require(session);val t=townFor(town,p.id());val g=active(t,game);check(g.storyteller==p.id(),Code.NOT_AUTHORIZED)
        val assignments=g.seats.mapNotNull{s->val a=g.assigned[s.peer];if(a!=null)PrivateSeat(s.peer,a.token,a.role,a.shown,true) else g.travellers[s.peer]?.let{tr->val role=RoleSpec(tr.character().id(),tr.character().name(),Team.TRAVELLER);PrivateSeat(s.peer,s.peer,role,role,true)}}
        return PrivateGrim(t.id,g.id,g.revision,g.standard,g.bag,g.shownBag,g.adjustmentReason,assignments)
    }
    @Synchronized fun storytellerTravellers(session:Session?,town:UUID?,game:UUID?):List<TravellerInfo>{
        val p=auth.require(session);val t=townFor(town,p.id());val g=active(t,game);check(g.storyteller==p.id(),Code.NOT_AUTHORIZED);return immutableList(ArrayList(g.travellers.values))
    }
    /** Authority-only storage. Never public sync or chat. */
    @Synchronized @Throws(IOException::class)
    fun writeBody(o:DataOutputStream){
        val schema=if(towns.values.any{it.game?.reserved?.isNotEmpty()==true})4 else 3
        o.writeInt(-202612);o.writeInt(schema);writeReplays(o,createReplays);TownCodec.rows(o,towns.size)
        towns.values.forEach{t->
            TownCodec.uuid(o,t.id);TownCodec.uuid(o,t.owner);TownCodec.str(o,t.name);o.writeLong(t.epoch);o.writeLong(t.seq)
            TownCodec.rows(o,t.members.size);t.members.values.forEach{m->TownCodec.peer(o,m.peer);o.writeLong(m.joinedAt)}
            TownCodec.rows(o,t.invites.size);t.invites.forEach{(key,invite)->TownCodec.uuid(o,key);TownCodec.uuid(o,invite.intendedPeer)}
            writeReplays(o,t.replay);TownCodec.rows(o,t.events.size);t.events.forEach{TownCodec.event(o,it)}
            o.writeBoolean(t.game!=null);t.game?.let{writePrivateGame(o,it,schema)}
        }
    }
    private fun restoreBody(i:DataInputStream){
        i.mark(8);val marker=i.readInt();val schema=if(marker== -202612)i.readInt().also{TownCodec.check(it in 2..4,"Invalid private schema")}else{i.reset();1}
        readReplays(i,createReplays)
        repeat(TownCodec.count(i)){
            val id=TownCodec.id(i);val owner=TownCodec.id(i);val t=Town(id,owner,TownCodec.required(i));t.epoch=i.readLong();t.seq=i.readLong()
            TownCodec.check(t.epoch>=1 && t.seq>=1,"Invalid authority town counters")
            repeat(TownCodec.count(i)){val p=TownCodec.peer(i);val joined=i.readLong();TownCodec.check(joined>=1 && joined<=t.seq && t.members.put(p.id(),Member(p,joined))==null,"Invalid membership")}
            TownCodec.check(t.members.containsKey(owner),"Missing owner")
            repeat(TownCodec.count(i)){val key=TownCodec.id(i);val peer=TownCodec.id(i);TownCodec.check(t.invites.put(key,Invite(peer))==null,"Duplicate invite")}
            readReplays(i,t.replay);val n=TownCodec.count(i);TownCodec.check(t.seq==n.toLong(),"Authority stream head mismatch")
            var previousEpoch=0L;repeat(n){k->val e=TownCodec.event(i);TownCodec.check(e.townId()==id && e.sequence()==k+1L && e.membershipEpoch()>=previousEpoch && e.membershipEpoch()<=t.epoch,"Invalid event order");previousEpoch=e.membershipEpoch();t.events.add(e);val a=e.payload();if(a is GameArchived)t.archives.add(StoredArchive(e.sequence(),a.archive()))}
            TownCodec.check(previousEpoch==t.epoch,"Membership epoch inconsistent")
            if(i.readBoolean()){val g=readPrivateGame(i,schema);t.game=g;validatePrivateGame(t,g)}
            TownCodec.check(towns.put(id,t)==null,"Duplicate town")
        }
    }
    companion object {
        private fun check(cond:Boolean,err:Code){if(!cond)throw Failure(err)}
        // Java String.trim() semantics, not Kotlin's wider Unicode whitespace set.
        private fun javaTrim(value:String?):String=value?.trim {it.code<=32}?:""
        private fun text(value:String?,max:Int):String=javaTrim(value).also{check(it.isNotEmpty() && it.length<=max,Code.INVALID_INPUT)}
        private fun requireRequestId(id:UUID?):UUID=id?:throw Failure(Code.INVALID_INPUT)
        private fun epoch(t:Town,expected:Long)=check(expected==t.epoch,Code.STALE_MEMBERSHIP)
        private fun active(t:Town,id:UUID?):Game {val g=t.game;check(g!=null && g.id==id,Code.STALE_GAME);return g!!}
        private fun storyteller(t:Town,actor:UUID,id:UUID?,revision:Long):Game=active(t,id).also{check(it.storyteller==actor,Code.NOT_AUTHORIZED);check(it.revision==revision,Code.STALE_REVISION)}
        private fun stage(g:Game,required:Stage)=check(g.stage==required,Code.WRONG_STAGE)
        private fun seat(g:Game,peer:UUID?):Seat=g.seats.firstOrNull{it.peer==peer}?:throw Failure(Code.NOT_PLAYER)
        private fun memberView(t:Town,m:Member)=MemberView(m.peer.id(),m.peer.displayName(),m.peer.id()==t.owner)
        private fun seats(t:Town,g:Game):List<SeatView> = immutableList(g.seats.map{s->SeatView(s.peer,s.nameOverride?:t.members.getValue(s.peer).peer.displayName(),s.alive,s.deadVoteAvailable,g.assigned.containsKey(s.peer)||g.travellers.containsKey(s.peer))})
        private fun gameView(t:Town,g:Game)=GameView(g.id,g.storyteller,g.title,g.script,g.stage,g.lockedCount,g.revision,g.phase,g.cycle,seats(t,g),ArrayList(g.available.keys),g.slotOrder.mapIndexed{k,token->SlotView(k+1,token,!g.available.containsKey(token))})
        private fun validateScript(source:ScriptRef?):ScriptRef{
            check(source!=null && source.kind()!=null && source.roster().size<=120,Code.INVALID_INPUT);source!!
            val ids=HashSet<String>();val roster=source.roster().map{c->check(c!=null,Code.INVALID_INPUT);val id=text(c.id(),120);check(ids.add(id),Code.INVALID_INPUT)
                val name=text(c.name(),160);val team=text(c.team(),40).lowercase(Locale.ROOT);check(team in listOf("townsfolk","outsider","minion","demon","traveller","fabled","loric"),Code.INVALID_INPUT)
                val ability=javaTrim(c.ability());check(ability.length<=2000,Code.INVALID_INPUT);PublicCharacter(id,name,team,ability)}
            return ScriptRef(text(source.id(),120),text(source.title(),160),source.kind(),roster)
        }
        private fun append(t:Town,payload:DurableEvent):EventFrame=EventFrame(t.id,++t.seq,t.epoch,payload).also{t.events.add(it)}
        private fun townReceipt(t:Town)=Receipt(t.seq,t.epoch,null,0)
        private fun changed(t:Town,g:Game,kind:Change):Receipt {g.revision++;append(t,GameChanged(kind,gameView(t,g)));return Receipt(t.seq,t.epoch,g.id,g.revision)}
        private fun existing(cache:Map<Key,Replay>,key:Key,digest:String):Replay?=cache[key]?.also{check(it.digest==digest,Code.REQUEST_CONFLICT);it.error?.let{err->throw Failure(err)}}
        private inline fun dedup(cache:MutableMap<Key,Replay>,key:Key,digest:String,operation:()->Reply):Reply{
            existing(cache,key,digest)?.let{return it.reply!!}
            try{return operation().also{cache[key]=Replay(digest,it,null)}}catch(failure:Failure){cache[key]=Replay(digest,null,failure.code());throw failure}
        }
        private fun validateRole(r:RoleSpec?):RoleSpec{check(r!=null && r.team()!=null,Code.BAG_INVALID);return RoleSpec(text(r!!.id(),120),text(r.label(),160),r.team())}
        private fun travellerRole(c:PublicCharacter?):PublicCharacter{
            check(c!=null && "traveller".equals(c.team(),ignoreCase=true),Code.INVALID_INPUT);c!!
            val ability=javaTrim(c.ability());check(ability.length<=2000,Code.INVALID_INPUT);return PublicCharacter(text(c.id(),120),text(c.name(),160),"traveller",ability)
        }
        private fun clearGame(t:Town,g:Game){g.travellers.clear();g.assigned.clear();g.reserved.clear();g.available.clear();g.shownAvailable.clear();g.slotOrder.clear();g.bag=emptyList();g.shownBag=emptyList();g.adjustmentReason="";t.game=null}
        @JvmStatic @Throws(IOException::class)
        fun readBody(i:DataInputStream,auth:AuthVerifier):TownAuthority=TownAuthority(auth,i)
        private fun writeReplays(o:DataOutputStream,m:Map<Key,Replay>){
            TownCodec.rows(o,m.size);m.forEach{(k,v)->TownCodec.uuid(o,k.peer);TownCodec.uuid(o,k.request);TownCodec.str(o,v.digest);TownCodec.reply(o,v.reply);TownCodec.en(o,v.error)}
        }
        private fun readReplays(i:DataInputStream,m:MutableMap<Key,Replay>){
            repeat(TownCodec.count(i)){val key=Key(TownCodec.id(i),TownCodec.id(i));val digest=TownCodec.required(i);val reply=TownCodec.reply(i);val error=TownCodec.en(i,Code::class.java)
                TownCodec.check(digest.matches(Regex("[0-9a-f]{64}")) && ((reply==null)!=(error==null)) && m.put(key,Replay(digest,reply,error))==null,"Invalid replay cache")}
        }
        private fun writePrivateGame(o:DataOutputStream,g:Game,schema:Int){
            TownCodec.uuid(o,g.id);TownCodec.uuid(o,g.storyteller);TownCodec.str(o,g.title);TownCodec.script(o,g.script)
            TownCodec.en(o,g.stage);o.writeLong(g.revision);o.writeInt(g.lockedCount);o.writeInt(g.cycle);TownCodec.en(o,g.phase);TownCodec.split(o,g.standard)
            TownCodec.rows(o,g.seats.size);g.seats.forEach{s->TownCodec.uuid(o,s.peer);o.writeBoolean(s.alive);o.writeBoolean(s.deadVoteAvailable);TownCodec.str(o,s.nameOverride)}
            TownCodec.rows(o,g.bag.size);g.bag.forEach{TownCodec.role(o,it)};TownCodec.str(o,g.adjustmentReason);TownCodec.uuids(o,g.slotOrder)
            TownCodec.rows(o,g.available.size);g.available.forEach{(key,value)->TownCodec.uuid(o,key);TownCodec.role(o,value)}
            TownCodec.rows(o,g.assigned.size);g.assigned.forEach{(key,a)->TownCodec.uuid(o,key);TownCodec.uuid(o,a.token);TownCodec.role(o,a.initial);TownCodec.role(o,a.role);TownCodec.role(o,a.shown)}
            TownCodec.rows(o,g.travellers.size);g.travellers.values.forEach{tr->TownCodec.uuid(o,tr.peerId());TownCodec.str(o,tr.character().id());TownCodec.str(o,tr.character().name());TownCodec.str(o,tr.character().ability());o.writeBoolean(tr.evil())}
            TownCodec.rows(o,g.shownBag.size);g.shownBag.forEach{TownCodec.role(o,it)};TownCodec.rows(o,g.shownAvailable.size);g.shownAvailable.forEach{(key,value)->TownCodec.uuid(o,key);TownCodec.role(o,value)}
            if(schema>=4){TownCodec.rows(o,g.reserved.size);g.reserved.forEach{(peer,slot)->TownCodec.uuid(o,peer);TownCodec.uuid(o,slot)}}
        }
        private fun readPrivateGame(i:DataInputStream,schema:Int):Game{
            val g=Game(TownCodec.id(i),TownCodec.id(i),TownCodec.required(i),TownCodec.script(i));g.stage=TownCodec.er(i,Stage::class.java);g.revision=i.readLong();g.lockedCount=i.readInt();g.cycle=i.readInt();g.phase=TownCodec.en(i,Phase::class.java);g.standard=TownCodec.split(i)
            var n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid private seats");repeat(n){val s=Seat(TownCodec.id(i));s.alive=i.readBoolean();s.deadVoteAvailable=i.readBoolean();if(schema>=2)s.nameOverride=TownCodec.str(i);g.seats.add(s)}
            n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid bag size");g.bag=immutableList(List(n){TownCodec.role(i)});g.adjustmentReason=TownCodec.required(i);g.slotOrder.addAll(TownCodec.uuids(i))
            n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid available count");repeat(n){TownCodec.check(g.available.put(TownCodec.id(i),TownCodec.role(i))==null,"Duplicate token")}
            n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid claims");repeat(n){val peer=TownCodec.id(i);val token=TownCodec.id(i);val initial=TownCodec.role(i);val role=if(schema>=2)TownCodec.role(i)else initial;val shown=if(schema>=2)TownCodec.role(i)else initial;TownCodec.check(g.assigned.put(peer,Assignment(token,initial,role,shown))==null,"Duplicate claimant")}
            if(schema>=3){n=TownCodec.count(i);TownCodec.check(n<=5,"Invalid Traveller count");repeat(n){val peer=TownCodec.id(i);val role=PublicCharacter(TownCodec.required(i),TownCodec.required(i),"traveller",TownCodec.required(i));TownCodec.check(g.travellers.put(peer,TravellerInfo(peer,role,i.readBoolean()))==null,"Duplicate Traveller")}}
            if(schema>=2){n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid shown bag");g.shownBag=immutableList(List(n){TownCodec.role(i)});n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid shown slots");repeat(n){TownCodec.check(g.shownAvailable.put(TownCodec.id(i),TownCodec.role(i))==null,"Duplicate shown slot")}}
            else{g.shownBag=g.bag;g.shownAvailable.putAll(g.available)}
            if(schema>=4){n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid gardened reservation count");repeat(n){TownCodec.check(g.reserved.put(TownCodec.id(i),TownCodec.id(i))==null,"Duplicate gardened seat")}}
            return g
        }
        private fun validatePrivateGame(t:Town,g:Game){
            TownCodec.check(t.members.containsKey(g.storyteller)&&g.revision>=1&&g.seats.size<=20&&g.seats.size-g.travellers.size<=(if(g.script.kind()==ScriptKind.TEENSYVILLE)7 else 20),"Invalid active game")
            val participants=HashSet<UUID>();g.seats.forEach{s->TownCodec.check(t.members.containsKey(s.peer)&&s.peer!=g.storyteller&&participants.add(s.peer)&&(!s.alive||!s.deadVoteAvailable),"Invalid seat")}
            TownCodec.check(g.stage==Stage.PLAYING||g.travellers.isEmpty(),"Premature Travellers");g.travellers.keys.forEach{TownCodec.check(participants.contains(it)&&!g.assigned.containsKey(it),"Invalid Traveller seat")}
            if(g.stage==Stage.JOINING)TownCodec.check(g.lockedCount==0&&g.standard==null&&g.bag.isEmpty()&&g.available.isEmpty()&&g.assigned.isEmpty(),"Invalid joining state")
            else {TownCodec.check(g.lockedCount==g.seats.size-g.travellers.size&&g.lockedCount>=5,"Invalid locked count");try{TownCodec.check(standardSplit(g.lockedCount,g.script.kind())==g.standard,"Invalid split")}catch(_:Failure){throw IOException("Invalid split")}}
            if(g.stage==Stage.LOCKED)TownCodec.check((g.bag.isEmpty()||g.bag.size==g.lockedCount)&&g.available.isEmpty()&&g.assigned.isEmpty(),"Invalid locked bag")
            if(g.stage==Stage.DRAWING||g.stage==Stage.PLAYING){
                TownCodec.check(g.bag.size==g.lockedCount&&g.available.size+g.assigned.size==g.lockedCount,"Incomplete private token state");val remaining=ArrayList(g.bag);val tokens=HashSet(g.available.keys)
                g.available.values.forEach{TownCodec.check(remaining.remove(it),"Available role not in bag")}
                g.assigned.forEach{(peer,a)->TownCodec.check(participants.contains(peer)&&tokens.add(a.token)&&remaining.remove(a.initial),"Invalid issued role")}
                TownCodec.check(remaining.isEmpty()&&g.slotOrder.size==g.lockedCount&&HashSet(g.slotOrder)==tokens,"Private role/slot multiset mismatch")
            }
            TownCodec.check(g.shownBag.size==g.bag.size&&g.shownAvailable.keys==g.available.keys,"Invalid shown state")
            if(g.reserved.isNotEmpty())TownCodec.check(g.stage==Stage.DRAWING&&g.reserved.keys==participants-g.assigned.keys&&g.reserved.values.toSet()==g.available.keys&&g.reserved.size==g.available.size,"Invalid gardened reservations")
            if(g.stage==Stage.JOINING||g.stage==Stage.LOCKED)TownCodec.check(g.slotOrder.isEmpty(),"Premature slots")
            if(g.stage==Stage.PLAYING)TownCodec.check(g.available.isEmpty()&&g.phase!=null&&g.cycle>=1,"Invalid playing stage")else TownCodec.check(g.phase==null&&g.cycle==0,"Unexpected phase")
        }
        private fun fingerprint(envelope:Any):String=try{TownCodec.digest(envelope)}catch(_:IllegalStateException){throw Failure(Code.INVALID_INPUT)}
    }
}
