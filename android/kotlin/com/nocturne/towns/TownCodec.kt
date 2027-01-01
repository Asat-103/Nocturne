package com.nocturne.towns

import java.io.*
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.*
import com.nocturne.towns.TownProtocol.*

/** Explicit bounded local binary schema; not a network decoder or encryption. */
internal object TownCodec {
    const val MAX_ROWS = 200_000
    const val MAX_TEXT = 1_048_576
    @JvmStatic @Throws(IOException::class)
    fun check(condition:Boolean, message:String) { if(!condition) throw IOException(message) }
    @JvmStatic @Throws(IOException::class)
    fun str(o:DataOutputStream, s:String?) {
        if(s==null) { o.writeInt(-1); return }
        val b=s.toByteArray(StandardCharsets.UTF_8)
        check(b.size<=MAX_TEXT,"Text too large"); o.writeInt(b.size); o.write(b)
    }
    @JvmStatic @Throws(IOException::class)
    fun str(i:DataInputStream):String? {
        val n=i.readInt(); if(n == -1) return null
        check(n>=0 && n<=MAX_TEXT,"Invalid string length")
        return String(ByteArray(n).also { i.readFully(it) },StandardCharsets.UTF_8)
    }
    @JvmStatic @Throws(IOException::class)
    fun required(i:DataInputStream):String = str(i) ?: throw IOException("Missing required string")
    @JvmStatic @Throws(IOException::class)
    fun uuid(o:DataOutputStream,id:UUID?) { o.writeBoolean(id!=null); if(id!=null) {o.writeLong(id.mostSignificantBits);o.writeLong(id.leastSignificantBits)} }
    @JvmStatic @Throws(IOException::class)
    fun uuid(i:DataInputStream):UUID? = if(i.readBoolean()) UUID(i.readLong(),i.readLong()) else null
    @JvmStatic @Throws(IOException::class)
    fun id(i:DataInputStream):UUID = uuid(i) ?: throw IOException("Missing required UUID")
    @JvmStatic @Throws(IOException::class)
    fun en(o:DataOutputStream,e:Enum<*>?) = str(o,e?.name)
    @JvmStatic @Throws(IOException::class)
    fun <E:Enum<E>> en(i:DataInputStream,type:Class<E>):E? {
        val name=str(i) ?: return null
        return try { java.lang.Enum.valueOf(type,name) } catch(_:IllegalArgumentException) { throw IOException("Invalid ${type.simpleName}") }
    }
    @JvmStatic @Throws(IOException::class)
    fun <E:Enum<E>> er(i:DataInputStream,type:Class<E>):E = en(i,type) ?: throw IOException("Missing enum")
    @JvmStatic @Throws(IOException::class)
    fun count(i:DataInputStream):Int = i.readInt().also {check(it>=0 && it<=MAX_ROWS,"Invalid row count")}
    @JvmStatic @Throws(IOException::class)
    fun rows(o:DataOutputStream,n:Int) {check(n>=0 && n<=MAX_ROWS,"Too many rows");o.writeInt(n)}
    @JvmStatic @Throws(IOException::class)
    fun peer(o:DataOutputStream,p:Peer) {uuid(o,p.id());str(o,p.displayName())}
    @JvmStatic @Throws(IOException::class)
    fun peer(i:DataInputStream):Peer = Peer(id(i),required(i))
    private fun character(o:DataOutputStream,c:PublicCharacter) {str(o,c.id());str(o,c.name());str(o,c.team());str(o,c.ability())}
    private fun character(i:DataInputStream):PublicCharacter = PublicCharacter(required(i),required(i),required(i),required(i))
    @JvmStatic @Throws(IOException::class)
    fun script(o:DataOutputStream,s:ScriptRef) {str(o,s.id());str(o,s.title());en(o,s.kind());rows(o,s.roster().size);s.roster().forEach {character(o,it)}}
    @JvmStatic @Throws(IOException::class)
    fun script(i:DataInputStream):ScriptRef {
        val id=required(i);val name=required(i);val kind=er(i,ScriptKind::class.java);val n=count(i)
        check(n<=120,"Invalid public roster");return ScriptRef(id,name,kind,List(n){character(i)})
    }
    @JvmStatic @Throws(IOException::class)
    fun role(o:DataOutputStream,r:RoleSpec) {str(o,r.id());str(o,r.label());en(o,r.team())}
    @JvmStatic @Throws(IOException::class)
    fun role(i:DataInputStream):RoleSpec = RoleSpec(required(i),required(i),er(i,Team::class.java))
    @JvmStatic @Throws(IOException::class)
    fun split(o:DataOutputStream,d:Distribution?) {o.writeBoolean(d!=null);if(d!=null){o.writeInt(d.townsfolk());o.writeInt(d.outsiders());o.writeInt(d.minions());o.writeInt(d.demons());o.writeInt(d.travellers())}}
    @JvmStatic @Throws(IOException::class)
    fun split(i:DataInputStream):Distribution? = if(i.readBoolean()) Distribution(i.readInt(),i.readInt(),i.readInt(),i.readInt(),i.readInt()) else null
    @JvmStatic @Throws(IOException::class)
    fun member(o:DataOutputStream,m:MemberView) {uuid(o,m.peerId());str(o,m.displayName());o.writeBoolean(m.owner())}
    @JvmStatic @Throws(IOException::class)
    fun member(i:DataInputStream):MemberView = MemberView(id(i),required(i),i.readBoolean())
    @JvmStatic @Throws(IOException::class)
    fun seats(o:DataOutputStream,ss:List<SeatView>) {rows(o,ss.size);ss.forEach {s->uuid(o,s.peerId());str(o,s.displayName());o.writeBoolean(s.alive());o.writeBoolean(s.deadVoteAvailable());o.writeBoolean(s.claimed())}}
    @JvmStatic @Throws(IOException::class)
    fun seats(i:DataInputStream):MutableList<SeatView> {val n=count(i);check(n<=20,"Too many seats");return MutableList(n){SeatView(id(i),required(i),i.readBoolean(),i.readBoolean(),i.readBoolean())}}
    @JvmStatic @Throws(IOException::class)
    fun uuids(o:DataOutputStream,ids:List<UUID>) {rows(o,ids.size);ids.forEach {uuid(o,it)}}
    @JvmStatic @Throws(IOException::class)
    fun uuids(i:DataInputStream):MutableList<UUID> = MutableList(count(i)){id(i)}
    @JvmStatic @Throws(IOException::class)
    fun game(o:DataOutputStream,g:GameView) {
        uuid(o,g.gameId());uuid(o,g.storytellerId());str(o,g.title());script(o,g.script());en(o,g.stage());o.writeInt(g.lockedCount());o.writeLong(g.revision());en(o,g.phase());o.writeInt(g.cycle());seats(o,g.seats());uuids(o,g.availableTokens());rows(o,g.slots().size)
        g.slots().forEach {o.writeInt(it.number());uuid(o,it.tokenId());o.writeBoolean(it.claimed())}
    }
    @JvmStatic @Throws(IOException::class)
    fun game(i:DataInputStream):GameView {
        val game=id(i);val st=id(i);val title=required(i);val script=script(i);val stage=er(i,Stage::class.java);val locked=i.readInt();val rev=i.readLong();val phase=en(i,Phase::class.java);val cycle=i.readInt();val seats=seats(i);val available=uuids(i);val n=count(i);check(n<=20,"Too many slots")
        return GameView(game,st,title,script,stage,locked,rev,phase,cycle,seats,available,List(n){SlotView(i.readInt(),id(i),i.readBoolean())})
    }
    @JvmStatic @Throws(IOException::class)
    fun archive(o:DataOutputStream,a:ArchiveView) {
        uuid(o,a.gameId());uuid(o,a.storytellerId());str(o,a.title());script(o,a.script());o.writeInt(a.playerCount());o.writeInt(a.finalCycle());en(o,a.winner());seats(o,a.seats())
        o.writeBoolean(a.publishedGrim().isPresent);a.publishedGrim().ifPresent {roles->rows(o,roles.size);roles.forEach {r->uuid(o,r.peerId());str(o,r.roleId());str(o,r.roleLabel());en(o,r.team())}}
    }
    @JvmStatic @Throws(IOException::class)
    fun archive(i:DataInputStream):ArchiveView {
        val game=id(i);val st=id(i);val title=required(i);val script=script(i);val players=i.readInt();val cycle=i.readInt();val winner=er(i,Winner::class.java);val seats=seats(i)
        val roles:Optional<List<PublishedRole>> = if(i.readBoolean()){val n=count(i);check(n<=20,"Invalid published role count");Optional.of(List(n){PublishedRole(id(i),required(i),required(i),er(i,Team::class.java))})} else Optional.empty()
        return ArchiveView(game,st,title,script,players,cycle,winner,seats,roles)
    }
    @JvmStatic @Throws(IOException::class)
    fun event(o:DataOutputStream,e:EventFrame) {
        uuid(o,e.townId());o.writeLong(e.sequence());o.writeLong(e.membershipEpoch())
        when(val d=e.payload()){
            is TownOpened->{o.writeByte(1);str(o,d.name());member(o,d.owner())}
            is MemberJoined->{o.writeByte(2);member(o,d.member())}
            is MemberRemoved->{o.writeByte(3);uuid(o,d.peerId())}
            is ChatPosted->{o.writeByte(4);uuid(o,d.author());str(o,d.text())}
            is GameChanged->{o.writeByte(5);en(o,d.kind());game(o,d.game())}
            is GameArchived->{o.writeByte(6);archive(o,d.archive())}
            is GameCancelled->{o.writeByte(7);uuid(o,d.gameId());uuid(o,d.storytellerId());str(o,d.title());script(o,d.script());o.writeInt(d.joinedCount())}
            else->throw IOException("Not a durable public event")
        }
    }
    @JvmStatic @Throws(IOException::class)
    fun event(i:DataInputStream):EventFrame {
        val town=id(i);val seq=i.readLong();val epoch=i.readLong()
        val payload:DurableEvent=when(i.readUnsignedByte()){
            1->TownOpened(required(i),member(i));2->MemberJoined(member(i));3->MemberRemoved(id(i));4->ChatPosted(id(i),required(i));5->GameChanged(er(i,Change::class.java),game(i));6->GameArchived(archive(i));7->GameCancelled(id(i),id(i),required(i),script(i),i.readInt())
            else->throw IOException("Unknown durable event")
        }
        return EventFrame(town,seq,epoch,payload)
    }
    @JvmStatic @Throws(IOException::class)
    fun town(o:DataOutputStream,t:TownView){
        uuid(o,t.townId());str(o,t.name());o.writeLong(t.membershipEpoch());o.writeLong(t.sequence());rows(o,t.members().size);t.members().forEach {member(o,it)}
        o.writeBoolean(t.pinnedGame().isPresent);t.pinnedGame().ifPresent {game(o,it)};rows(o,t.archivedGames().size);t.archivedGames().forEach {archive(o,it)}
    }
    @JvmStatic @Throws(IOException::class)
    fun town(i:DataInputStream):TownView {
        val id=id(i);val name=required(i);val epoch=i.readLong();val seq=i.readLong();val members=List(count(i)){member(i)}
        val game=if(i.readBoolean()) Optional.of(game(i)) else Optional.empty()
        return TownView(id,name,epoch,seq,members,game,List(count(i)){archive(i)})
    }
    @JvmStatic @Throws(IOException::class)
    fun reply(o:DataOutputStream,r:Reply?) {
        when(r){
            null->o.writeByte(0)
            is TownCreated->{o.writeByte(1);uuid(o,r.townId());o.writeLong(r.sequence());o.writeLong(r.membershipEpoch())}
            is Invitation->{o.writeByte(2);uuid(o,r.townId());uuid(o,r.inviteId());uuid(o,r.intendedPeer())}
            is Receipt->{o.writeByte(3);o.writeLong(r.sequence());o.writeLong(r.membershipEpoch());uuid(o,r.gameId());o.writeLong(r.revision())}
            is Claimed->{o.writeByte(4);uuid(o,r.gameId());uuid(o,r.tokenId());o.writeLong(r.sequence());o.writeLong(r.membershipEpoch());o.writeLong(r.revision())}
            else->throw IOException("Unexpected replay reply")
        }
    }
    @JvmStatic @Throws(IOException::class)
    fun reply(i:DataInputStream):Reply?=when(i.readUnsignedByte()){
        0->null;1->TownCreated(id(i),i.readLong(),i.readLong());2->Invitation(id(i),id(i),id(i));3->Receipt(i.readLong(),i.readLong(),uuid(i),i.readLong());4->Claimed(id(i),id(i),i.readLong(),i.readLong(),i.readLong())
        else->throw IOException("Unknown replay reply")
    }
    @JvmStatic @Throws(IOException::class)
    fun stamp(o:DataOutputStream,s:AuthorityStamp) {uuid(o,s.authorityId());o.writeLong(s.generation());uuid(o,s.hostSession())}
    @JvmStatic @Throws(IOException::class)
    fun stamp(i:DataInputStream):AuthorityStamp=AuthorityStamp(id(i),i.readLong(),id(i))
    @JvmStatic @Throws(IOException::class)
    fun outgoingChat(o:DataOutputStream,r:Request) {
        check(r.command() is SendChat,"Only chat may be queued");uuid(o,r.requestId());uuid(o,r.townId());o.writeLong(r.membershipEpoch());str(o,(r.command() as SendChat).text())
    }
    @JvmStatic @Throws(IOException::class)
    fun outgoingChat(i:DataInputStream):Request=Request(id(i),id(i),i.readLong(),SendChat(required(i)))
    @JvmStatic
    fun digest(envelope:Any?):String {
        try {
            val b=ByteArrayOutputStream()
            DataOutputStream(b).use {o->
                when(envelope){
                    is Request->{o.writeByte(1);uuid(o,envelope.requestId());uuid(o,envelope.townId());o.writeLong(envelope.membershipEpoch());command(o,envelope.command())}
                    is ClaimRequest->{o.writeByte(2);uuid(o,envelope.requestId());uuid(o,envelope.townId());o.writeLong(envelope.membershipEpoch());uuid(o,envelope.gameId());uuid(o,envelope.tokenId())}
                    else->throw IOException("Unexpected request")
                }
            }
            return hex(MessageDigest.getInstance("SHA-256").digest(b.toByteArray()))
        } catch(e:Exception){throw IllegalStateException("Unable to fingerprint typed request",e)}
    }
    @JvmStatic
    fun hex(data:ByteArray):String = buildString(data.size*2){data.forEach {b->append(Character.forDigit((b.toInt() ushr 4) and 15,16));append(Character.forDigit(b.toInt() and 15,16))}}
    private fun command(o:DataOutputStream,c:Command?) {
        when(c){
            is CreateTown->{o.writeByte(1);str(o,c.name())}
            is InviteMember->{o.writeByte(2);uuid(o,c.peerId())}
            is AcceptInvite->{o.writeByte(3);uuid(o,c.inviteId())}
            is RemoveMember->{o.writeByte(4);uuid(o,c.peerId())}
            is SendChat->{o.writeByte(5);str(o,c.text())}
            is CreateGame->{o.writeByte(6);str(o,c.title());o.writeBoolean(c.script()!=null);c.script()?.let {script(o,it)}}
            is JoinGame->{o.writeByte(7);uuid(o,c.gameId())}
            is LeaveGame->{o.writeByte(8);uuid(o,c.gameId())}
            is LockGame->{o.writeByte(9);uuid(o,c.gameId());o.writeLong(c.expectedRevision());o.writeInt(c.count())}
            is SetBag->{o.writeByte(10);uuid(o,c.gameId());o.writeLong(c.expectedRevision());val roles=c.roles();if(roles==null)o.writeInt(-1) else{rows(o,roles.size);roles.forEach {role(o,it)}};str(o,c.adjustmentReason())}
            is PublishBag->{o.writeByte(11);uuid(o,c.gameId());o.writeLong(c.expectedRevision())}
            is ClaimToken->{o.writeByte(12);uuid(o,c.gameId());uuid(o,c.tokenId())}
            is StartGame->{o.writeByte(13);uuid(o,c.gameId());o.writeLong(c.expectedRevision())}
            is ReorderSeats->{o.writeByte(14);uuid(o,c.gameId());o.writeLong(c.expectedRevision());val order=c.seatOrder();if(order==null)o.writeInt(-1)else uuids(o,order)}
            is AdvancePhase->{o.writeByte(15);uuid(o,c.gameId());o.writeLong(c.expectedRevision())}
            is SetSeatStatus->{o.writeByte(16);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId());o.writeBoolean(c.alive());o.writeBoolean(c.deadVoteAvailable())}
            is FinishGame->{o.writeByte(17);uuid(o,c.gameId());o.writeLong(c.expectedRevision());en(o,c.winner());o.writeBoolean(c.publishGrim())}
            is CancelGame->{o.writeByte(18);uuid(o,c.gameId());o.writeLong(c.expectedRevision())}
            is SetPrivateBag->{o.writeByte(19);uuid(o,c.gameId());o.writeLong(c.expectedRevision());val entries=c.entries();if(entries==null)o.writeInt(-1)else{rows(o,entries.size);entries.forEach {role(o,it.actual() ?: throw IOException("Missing role"));role(o,it.shown() ?: throw IOException("Missing shown role"))}};str(o,c.adjustmentReason())}
            is UpdatePrivateRole->{o.writeByte(20);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId());role(o,c.actual() ?: throw IOException("Missing role"))}
            is SetPublicPhase->{o.writeByte(21);uuid(o,c.gameId());o.writeLong(c.expectedRevision());en(o,c.phase());o.writeInt(c.cycle())}
            is SetPublicSeatName->{o.writeByte(22);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId());str(o,c.name())}
            is AddTraveller->{o.writeByte(23);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId());o.writeBoolean(c.character()!=null);c.character()?.let {character(o,it)};o.writeBoolean(c.evil())}
            is RemoveTraveller->{o.writeByte(24);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId())}
            is UpdateTraveller->{o.writeByte(25);uuid(o,c.gameId());o.writeLong(c.expectedRevision());uuid(o,c.peerId());o.writeBoolean(c.character()!=null);c.character()?.let {character(o,it)};o.writeBoolean(c.evil())}
            is PublishGardenedBag->{o.writeByte(26);uuid(o,c.gameId());o.writeLong(c.expectedRevision());val seats=c.seats();if(seats==null)o.writeInt(-1)else uuids(o,seats);val entries=c.entries();if(entries==null)o.writeInt(-1)else{rows(o,entries.size);entries.forEach{role(o,it.actual() ?: throw IOException("Missing role"));role(o,it.shown() ?: throw IOException("Missing shown role"))}};str(o,c.adjustmentReason())}
            else->throw IOException("Unknown command")
        }
    }
}
