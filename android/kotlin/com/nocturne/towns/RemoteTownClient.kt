package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.*
import java.security.PublicKey
import java.util.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Authenticated friend/nearby bridge. A game host's private state never transfers to another authority. */
class RemoteTownClient private constructor(private val folder:File,displayName:String?,private val port:TownNetworkPort):TownClient {
    private val name=displayName?.trim{it<=' '}.orEmpty().ifEmpty{"Player"}
    private class HostAuth:AuthVerifier{
        private val sessions=HashMap<UUID,Peer>();private val byMember=HashMap<String,Session>()
        @Synchronized fun bind(member:String,name:String?):Session{val s=byMember.getOrPut(member){Session(UUID.randomUUID())};sessions[s.handle()!!]=Peer(peer(member),if(name.isNullOrEmpty()||name.trim{it<=' '}.isEmpty())"Member" else name);return s}
        @Synchronized fun retain(members:Set<String>){val it=byMember.entries.iterator();while(it.hasNext()){val e=it.next();if(e.key !in members){sessions.remove(e.value.handle());it.remove()}}}
        @Synchronized override fun require(s:Session?):Peer=s?.let{sessions[it.handle()]}?:throw Failure(Code.NOT_AUTHENTICATED)
    }
    private class Binding(val alias:UUID,val group:Long,@Volatile var name:String,@Volatile var own:String,@Volatile var owner:Boolean,val child:Boolean=false){
        @Volatile var ownerMember:String?=null;@Volatile var selected:UUID?=null;@Volatile var notice:RemoteWire.HostNotice?=null;@Volatile var noticedStamp:AuthorityStamp?=null
        var lastAnnounceNanos=0L;var lastDiscoverNanos=0L;var discoverTimerQueued=false;val discoveryReplies=HashMap<String,Long>();val archivesFlushing=AtomicBoolean()
        @Volatile var town:UUID?=null;@Volatile var active=false;@Volatile var members:Map<String,TownNetworkPort.Member> = emptyMap();@Volatile var cached:TownView?=null
        @Volatile var chat:List<TownClient.ChatLine> = emptyList();var chatLoaded=false;@Volatile var replica:PublicTownReplica?=null
        @Volatile var localClaim:Claimed?=null;@Volatile var localMembership:MembershipOverlay?=null
        var authority:DurableTownService?=null;var auth:HostAuth?=null;var ownSession:Session?=null
        @Volatile var stamp:AuthorityStamp?=null;var lastSyncNanos=0L;var needsSync=false;var syncTimerQueued=false;var syncAttempts=0;val pendingRoutes=HashSet<String>()
    }
    private data class MembershipOverlay(val receipt:Receipt,val joined:Boolean,val stamp:AuthorityStamp?)
    private class Pending(val binding:Binding,val request:UUID,val future:CompletableFuture<*>,val claim:ClaimRequest?,val key:RoleSeal.Recipient?,val revealGeneration:Long,val command:Command?=null){
        private val raw=binding.replica?.snapshot()?.orElse(null);val beforeSequence=raw?.sequence()?:0;val expectedEpoch=raw?.membershipEpoch()?:0;val sentStamp=binding.stamp
        fun clear(){key?.close()}
    }
    private val lease=AtomicTownFile.Lease(File(folder,"remote-index.lock"));private val index=AtomicTownFile(File(folder,"remote-index.bin"));private val socialArchives=SocialArchiveStore(folder)
    private class Job(private val priority:Int,private val run:Runnable):Runnable,Comparable<Job>{private val order=NEXT.getAndIncrement();override fun compareTo(other:Job):Int{val p=priority.compareTo(other.priority);return if(p==0)order.compareTo(other.order)else p};override fun run(){run.run()};companion object{private val NEXT=AtomicLong()}}
    private val worker=ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,PriorityBlockingQueue<Runnable>()){r->Thread(r,"Nocturne-Remote-Town").apply{isDaemon=true}}
    private val publicUpdates=Executors.newSingleThreadExecutor{r->Thread(r,"Nocturne-Public-Updates").apply{isDaemon=true}}
    private val revealKeys=Executors.newSingleThreadExecutor{r->Thread(r,"Nocturne-Role-Key").apply{isDaemon=true}}
    private var prepared:RoleSeal.Prepared?=null;private var inflightWarm:RoleSeal.Prepared?=null;private var preparing=-1L
    private val timers=Executors.newSingleThreadScheduledExecutor{r->Thread(r,"Nocturne-Remote-Town-Timeout").apply{isDaemon=true}}
    private val bindings=ConcurrentHashMap<UUID,Binding>();private val groups=ConcurrentHashMap<Long,Binding>();private val pending=ConcurrentHashMap<UUID,Pending>();private val assembler=RemoteWire.Assembler()
    @Volatile private var connected=false;@Volatile private var closed=false;@Volatile private var crypto=false;@Volatile private var state="Offline";@Volatile private var changed=Runnable{}
    private val refreshQueued=AtomicBoolean();@Volatile private var activeReveal:EphemeralReveal?=null;private val revealGeneration=AtomicLong();private val idlePeer=UUID.randomUUID()
    init{
        try{if(index.exists())index.read{i->
            val n=TownCodec.count(i);TownCodec.check(n<=200,"Too many local Towns");repeat(n){val b=Binding(TownCodec.id(i),i.readLong(),TownCodec.required(i),TownCodec.required(i),i.readBoolean());b.ownerMember=TownCodec.str(i);b.town=TownCodec.uuid(i);TownCodec.check(groups.put(b.group,b)==null&&bindings.put(b.alias,b)==null,"Duplicate Town binding")}
            if(i.available()>0){TownCodec.check(i.readInt()==0x544f574e,"Unknown Town index extension");val children=TownCodec.count(i);TownCodec.check(children<=256,"Too many local game hosts");repeat(children){val b=Binding(TownCodec.id(i),i.readLong(),TownCodec.required(i),TownCodec.required(i),i.readBoolean(),true);b.ownerMember=TownCodec.required(i);b.town=TownCodec.uuid(i);TownCodec.check(groups.containsKey(b.group)&&b.own==groups[b.group]?.own&&b.owner==(b.own==b.ownerMember)&&bindings.put(b.alias,b)==null,"Bad game authority binding")};val selections=TownCodec.count(i);TownCodec.check(selections<=200,"Too many selections");repeat(selections){val root=bindings[TownCodec.id(i)];val selected=TownCodec.uuid(i);TownCodec.check(root!=null&&!root.child&&(selected==null||bindings[selected]?.group==root.group),"Invalid game selection");root!!.selected=selected}}
            true
        }}catch(e:IOException){lease.close();throw e}catch(e:RuntimeException){lease.close();throw e}
        port.onMessage{incoming->enqueue(if(incoming!=null&&!incoming.group())0 else 1){receive(incoming)}};port.onGroupChanged{if(refreshQueued.compareAndSet(false,true))enqueue{try{refreshGroups(false)}finally{refreshQueued.set(false)}}};port.onStatus{state="${it.state()} · ${it.detail()}";notifyChanged()}
    }
    private fun writeBinding(o:DataOutputStream,b:Binding){TownCodec.uuid(o,b.alias);o.writeLong(b.group);TownCodec.str(o,b.name);TownCodec.str(o,b.own);o.writeBoolean(b.owner);TownCodec.str(o,b.ownerMember);TownCodec.uuid(o,b.town)}
    private fun persist(){index.write{o->TownCodec.rows(o,groups.size);for(b in groups.values)writeBinding(o,b);val children=bindings.values.filter{it.child};o.writeInt(0x544f574e);TownCodec.rows(o,children.size);for(b in children)writeBinding(o,b);TownCodec.rows(o,groups.size);for(b in groups.values){TownCodec.uuid(o,b.alias);TownCodec.uuid(o,b.selected)}}}
    private fun sessions(root:Binding):List<Binding> = listOf(root)+bindings.values.filter{it.child&&it.group==root.group}
    private fun root(b:Binding)=groups[b.group]
    private fun pinned(b:Binding):Optional<GameView> = b.cached?.pinnedGame()?:Optional.empty()
    private fun knownGame(b:Binding):UUID?=pinned(b).map{it.gameId()}.orElse(if(b.cached==null)b.notice?.gameId else null)
    private fun selected(root:Binding):Binding{val b=root.selected?.let{bindings[it]};if(b!=null&&b.active&&knownGame(b)!=null)return b;return sessions(root).filter{it.active&&knownGame(it)!=null}.minByOrNull{knownGame(it).toString()}?:root}
    private fun forGame(root:Binding,game:UUID?):Binding{if(game==null)return selected(root);var found:Binding?=null;for(b in sessions(root))if(b.active&&game==knownGame(b)){if(found!=null)throw Failure(Code.REPLICA_CONFLICT);found=b};return found?:throw Failure(Code.INVALID_INPUT)}
    private fun session(root:Binding,authorityTown:UUID?):Binding?=if(authorityTown==null)root else sessions(root).firstOrNull{authorityTown==it.town}
    private fun conflictingGame(b:Binding,game:UUID?):Boolean=game!=null&&sessions(root(b)!!).any{it!==b&&(game==knownGame(it)||it.cached?.archivedGames()?.any{a->a.gameId()==game}==true)}
    private fun hostSession(root:Binding,member:String)=if(member==root.ownerMember)root else sessions(root).firstOrNull{it.child&&member==it.ownerMember}
    private fun child(root:Binding,creator:String,town:UUID?):Binding{
        hostSession(root,creator)?.let{if(it.town!=null&&town!=null&&it.town!=town)throw IOException("Conflicting game authority");return it}
        if(!root.members.containsKey(creator)&&root.own!=creator)throw Failure(Code.NOT_AUTHORIZED);if(bindings.size>=456)throw IOException("Too many game authority bindings");if(town!=null&&session(root,town)!=null)throw Failure(Code.REPLICA_CONFLICT)
        val b=Binding(UUID.randomUUID(),root.group,root.name,root.own,root.own==creator,true);b.ownerMember=creator;b.town=town;b.active=root.active;b.members=root.members;bindings[b.alias]=b;persist();return b
    }
    private fun commandGame(c:Command?):UUID?=when(c){is JoinGame->c.gameId();is LeaveGame->c.gameId();is LockGame->c.gameId();is SetBag->c.gameId();is SetPrivateBag->c.gameId();is UpdatePrivateRole->c.gameId();is PublishBag->c.gameId();is ClaimToken->c.gameId();is StartGame->c.gameId();is ReorderSeats->c.gameId();is AdvancePhase->c.gameId();is SetPublicPhase->c.gameId();is SetPublicSeatName->c.gameId();is SetSeatStatus->c.gameId();is FinishGame->c.gameId();is CancelGame->c.gameId();else->null}
    private fun <T> task(work:()->T?)=task(1,work)
    private fun <T> task(priority:Int,work:()->T?):CompletableFuture<T>{val f=CompletableFuture<T>();if(closed){f.completeExceptionally(IllegalStateException("Town connection closed"));return f};worker.execute(Job(priority){try{f.complete(work())}catch(e:Exception){f.completeExceptionally(e)}});return f}
    private fun enqueue(priority:Int=1,work:()->Unit){if(!closed)worker.execute(Job(priority){try{work()}catch(_:Exception){state="Connected · game sync pending";notifyChanged()}})}
    private fun notifyChanged(){try{changed.run()}catch(_:RuntimeException){}}
    override fun onChanged(callback:Runnable?){changed=callback?:Runnable{}}
    fun connectAsync(consent:Boolean):CompletableFuture<Void> = task{port.connect(name,consent).get(90,TimeUnit.SECONDS);connected=true;crypto=port.supportsLiveGames()&&RoleSeal.providerAvailable();state=if(port.supportsLiveGames()){if(crypto)"Nearby game connected" else "Nearby game · physical role reveal only"}else "Private messaging ready";refreshGroups(true);notifyChanged();null}
    fun refreshAsync():CompletableFuture<Void> = task{if(connected)await(port.resume());refreshGroups(true);null}
    fun diagnostics():String=port.diagnostics()
    private fun binding(alias:UUID?):Binding=alias?.let{bindings[it]}?:throw Failure(Code.NOT_AUTHORIZED)
    private fun requireOnline(){if(!connected||closed)throw IllegalStateException("Connect to Town first")}
    private fun observe(group:TownNetworkPort.Group):Binding{
        if(group.ownMemberId().isNullOrEmpty())throw IOException("Missing trusted group identity")
        val b=groups[group.id()]?:Binding(UUID.randomUUID(),group.id(),group.name(),group.ownMemberId(),group.owner()).also{groups[it.group]=it;bindings[it.alias]=it;persist()}
        if(b.own!=group.ownMemberId()||b.owner!=group.owner())throw IOException("Group identity changed; explicit recovery required");b.name=group.name();b.active=true;return b
    }
    private fun refreshGroups(explicit:Boolean){
        if(closed||!connected)return;val active=HashSet<Long>()
        for(group in await(port.groups())){val b=observe(group);active.add(b.group);refreshMembers(b)
            if(!port.supportsLiveGames()){
                for(a in sessions(b))if(a.town!=null){a.members=b.members;a.active=b.active;if(a.owner)openAuthority(a,false)else openReplica(a)}
                if(explicit||!b.chatLoaded)refreshChat(b);flushArchives(b);continue
            }
            for(a in sessions(b)){a.members=b.members;a.active=b.active&&(a.owner||a.ownerMember==null||b.members.containsKey(a.ownerMember));if(!a.active)continue;if(a.owner){openAuthority(a,true);reconcileMembers(a);refreshHostView(a);if(explicit)announce(a,false)}else{if(a.town!=null)openReplica(a);if(a.cached==null||explicit&&(a.child||pinned(a).isPresent))requestSync(a)}}
            discover(b,explicit);if(explicit||!b.chatLoaded)refreshChat(b)
        }
        for(root in groups.values)if(root.group !in active)for(b in sessions(root)){val replica=b.replica;if(replica!=null&&replica.boundHost().isPresent)try{replica.revokeByAuthenticatedHost(replica.boundHost().get())}catch(_:RuntimeException){};b.active=false;b.cached=null};persist();notifyChanged()
    }
    private fun refreshMembers(binding:Binding){
        val b=root(binding)?:throw IOException("Unknown group");val map=LinkedHashMap<String,TownNetworkPort.Member>();var owner:String?=null
        for(m in await(port.members(b.group))){if(m.groupId()!=b.group||m.memberId().isNullOrEmpty()||!m.active())continue;if(map.put(m.memberId(),m)!=null)throw IOException("Duplicate member identity");if(m.owner()){if(owner!=null&&owner!=m.memberId())throw IOException("Ambiguous owner");owner=m.memberId()}}
        if(b.owner){if(owner!=null&&owner!=b.own)throw IOException("Owner mismatch");owner=b.own}else if(owner==null)throw IOException("Waiting for trusted owner membership")
        if(b.ownerMember!=null&&b.ownerMember!=owner)throw IOException("Host ownership changed; recovery required");b.ownerMember=owner;b.members=Collections.unmodifiableMap(map);for(a in sessions(b))if(a.child){a.members=b.members;a.active=b.active&&(a.owner||a.members.containsKey(a.ownerMember))}
    }
    private fun openAuthority(b:Binding,create:Boolean){
        if(b.authority!=null)return;val auth=HostAuth();b.auth=auth;b.ownSession=auth.bind(b.own,name);val authority=DurableTownService.open(File(folder,"host-${b.alias}"),auth);b.authority=authority
        if(b.town==null){val known=authority.listTowns(b.ownSession);if(known.size==1)b.town=known[0].townId()else if(known.isEmpty()&&create){val made=authority.submit(b.ownSession,Request(UUID.randomUUID(),null,0,CreateTown(b.name))) as TownCreated;b.town=made.townId()}else{authority.close();b.authority=null;throw IOException("Unknown or ambiguous host town")};persist()}
        b.stamp=authority.stamp();refreshHostView(b)
    }
    private fun membershipOverlay(b:Binding,base:TownView):TownView{
        val overlay=b.localMembership?:return base;val r=overlay.receipt;val g=base.pinnedGame().orElse(null)
        if(g==null||g.gameId()!=r.gameId()||g.stage()!=Stage.JOINING||base.membershipEpoch()!=r.membershipEpoch()||base.sequence()>=r.sequence()||overlay.stamp!=b.stamp){b.localMembership=null;return base}
        val own=peer(b.own);val seats=ArrayList(g.seats());val joined=seats.any{it.peerId()==own};if(joined==overlay.joined){b.localMembership=null;return base}
        if(overlay.joined){val display=base.members().firstOrNull{it.peerId()==own}?.displayName()?:name;seats.add(SeatView(own,display,true,false,false))}else seats.removeAll{it.peerId()==own}
        val visible=GameView(g.gameId(),g.storytellerId(),g.title(),g.script(),g.stage(),g.lockedCount(),g.revision(),g.phase(),g.cycle(),seats,g.availableTokens(),g.slots());return TownView(base.townId(),base.name(),base.membershipEpoch(),base.sequence(),base.members(),Optional.of(visible),base.archivedGames())
    }
    private fun confirmedMembership(b:Binding,command:Command,floor:Long,epoch:Long,stamp:AuthorityStamp?):Receipt?{
        if(command !is JoinGame&&command !is LeaveGame||b.replica==null||!b.active||stamp!=b.stamp)return null
        val base=b.replica?.snapshot()?.orElse(null)?:return null;if(base.sequence()<floor||base.membershipEpoch()!=epoch)return null;val g=base.pinnedGame().orElse(null);val game=commandGame(command);if(g==null||g.gameId()!=game)return null
        val joined=g.seats().any{it.peerId()==peer(b.own)};if(joined!=(command is JoinGame))return null;return Receipt(base.sequence(),base.membershipEpoch(),game,g.revision())
    }
    private fun reconcilePendingMembership(b:Binding){for(p in pending.values)if(p.binding===b&&p.command!=null){val confirmed=confirmedMembership(b,p.command,p.beforeSequence+1,p.expectedEpoch,p.sentStamp);if(confirmed!=null&&pending.remove(p.request,p)){complete(p.future,confirmed);p.clear()}}}
    private fun refreshGuestView(b:Binding){
        val snapshot=b.replica?.snapshot()?.orElse(null);val receipt=b.localClaim;if(snapshot==null){b.cached=null;b.localClaim=null;b.localMembership=null;return}
        val base=membershipOverlay(b,snapshot);if(receipt==null){b.cached=base;return};val g=base.pinnedGame().orElse(null)
        if(g==null||g.gameId()!=receipt.gameId()||g.stage()!=Stage.DRAWING||base.membershipEpoch()!=receipt.membershipEpoch()||base.sequence()>=receipt.sequence()){b.cached=base;b.localClaim=null;return}
        val slot=g.slots().firstOrNull{it.tokenId()==receipt.tokenId()};if(slot==null||slot.claimed()||g.seats().none{it.peerId()==peer(b.own)}){b.cached=base;b.localClaim=null;return}
        val slots=g.slots().map{if(it.tokenId()==receipt.tokenId())SlotView(it.number(),it.tokenId(),true)else it};val available=ArrayList(g.availableTokens());available.remove(receipt.tokenId());val seats=g.seats().map{if(it.peerId()==peer(b.own))SeatView(it.peerId(),it.displayName(),it.alive(),it.deadVoteAvailable(),true)else it}
        // Local consumption receipt only; never fabricate a durable revision or event.
        val visible=GameView(g.gameId(),g.storytellerId(),g.title(),g.script(),g.stage(),g.lockedCount(),g.revision(),g.phase(),g.cycle(),seats,available,slots);b.cached=TownView(base.townId(),base.name(),base.membershipEpoch(),base.sequence(),base.members(),Optional.of(visible),base.archivedGames())
    }
    private fun openReplica(b:Binding){
        val town=b.town?:return;if(b.replica!=null)return
        val replica=PublicTownReplica.open(File(folder,"player-${b.alias}"),town,peer(b.own)){t,local,authenticated->b.active&&t==b.town&&local==peer(b.own)&&b.ownerMember!=null&&authenticated.peerId==peer(b.ownerMember!!)&&b.members.containsKey(b.ownerMember)}
        b.replica=replica;refreshGuestView(b);b.stamp=replica.boundHost().map{it.stamp}.orElse(null)
    }
    private fun memberSession(b:Binding,member:String):Session{if(member==b.own)return b.ownSession!!;val m=b.members[member];if(m==null||!m.active())throw Failure(Code.NOT_AUTHORIZED);return b.auth!!.bind(member,m.name())}
    private fun reconcileMembers(b:Binding){
        val authority=b.authority?:return;if(!b.owner)return;val start=authority.snapshot(b.ownSession,b.town);val actual=HashSet(b.members.keys);actual.add(b.own);b.auth!!.retain(actual)
        val known=start.members().mapTo(HashSet()){it.peerId()}
        for(m in b.members.values)if(m.memberId()!=b.own&&peer(m.memberId()) !in known){val ms=memberSession(b,m.memberId());val epoch=authority.snapshot(b.ownSession,b.town).membershipEpoch();val inv=authority.submit(b.ownSession,Request(UUID.randomUUID(),b.town,epoch,InviteMember(peer(m.memberId())))) as Invitation;authority.submit(ms,Request(UUID.randomUUID(),b.town,0,AcceptInvite(inv.inviteId())));if(b.child&&pinned(b).isPresent){replyDiscovery(b,m.memberId());if(m.contactId()<=0)ensureRoute(b,m.memberId(),false)}}
        for(m in start.members())if(!m.owner()&&actual.none{peer(it)==m.peerId()})try{val epoch=authority.snapshot(b.ownSession,b.town).membershipEpoch();authority.submit(b.ownSession,Request(UUID.randomUUID(),b.town,epoch,RemoveMember(m.peerId())))}catch(f:Failure){if(f.code()!=Code.PARTICIPANT_ACTIVE)throw f}
        if(authority.snapshot(b.ownSession,b.town).sequence()>start.sequence()){refreshHostView(b);if(!b.child||pinned(b).isPresent||b.cached!!.archivedGames().isNotEmpty())broadcastNew(b,start.sequence());if(b.child&&pinned(b).isPresent)announce(b,false)}
    }
    private fun refreshHostView(b:Binding){val authority=b.authority!!;b.cached=authority.snapshot(b.ownSession,b.town);b.stamp=authority.stamp()}
    private fun refreshChat(b:Binding){
        val lines=ArrayList<TownClient.ChatLine>();for(item in await(port.history(b.group))){if(!item.group()||item.localGroupId()!=b.group||item.text()==null)continue
            if(item.text().startsWith(RemoteWire.PREFIX)){if(!port.supportsLiveGames())try{val who=if(item.incoming())item.memberId()else b.own;if(!who.isNullOrEmpty())acceptSocialArchivePacket(b,who,item.text(),"history")}catch(_:Exception){};continue}
            val member=if(item.incoming())item.memberId()else b.own;val id=if(member.isNullOrEmpty())null else peer(member);lines.add(TownClient.ChatLine(item.itemId(),id,if(item.incoming())item.peerName()else name,item.text(),!item.incoming(),item.timestampMillis(),item.deliveryState()))
        };lines.sortBy{it.itemId()};b.chat=TownProtocol.immutableList(lines);b.chatLoaded=true
    }
    private fun acceptSocialArchivePacket(b:Binding,sender:String,packet:String,lane:String){val m=assembler.accept("social:$lane:${b.group}:$sender",packet).orElse(null)?:return;if(m.kind!=RemoteWire.Kind.NEARBY_ARCHIVE||m.town!=null||m.stamp!=null||!m.target.isNullOrEmpty())return;socialArchives.accept(b.alias,peer(sender),m.mid,RemoteWire.completedArchive(m.body!!));notifyChanged()}
    private fun flushArchives(b:Binding){
        if(port.supportsLiveGames()||!connected||!b.active||!b.archivesFlushing.compareAndSet(false,true))return
        val pending=socialArchives.pending(b.alias,peer(b.own));if(pending.isEmpty()){b.archivesFlushing.set(false);return}
        publicUpdates.execute{try{for(e in pending){if(closed||!b.active)return@execute;val msg=RemoteWire.Message(RemoteWire.Kind.NEARBY_ARCHIVE,e.publication,null,null,null,RemoteWire.completedArchive(e.archive));send(b,msg,null);socialArchives.markSent(e);notifyChanged()}}catch(_:Exception){state="Game saved · archive sync pending";notifyChanged()}finally{b.archivesFlushing.set(false)}}
    }
    override fun queueCompletedArchive(socialTown:UUID,archive:ArchiveView):CompletableFuture<Void> = task{if(port.supportsLiveGames()||!port.supportsSocialChat())throw IllegalStateException("Publish only to a social Town");val b=binding(socialTown);socialArchives.queue(b.alias,peer(b.own),archive);flushArchives(b);notifyChanged();null}
    override fun pendingCompletedArchives(socialTown:UUID):Int{val b=binding(socialTown);return socialArchives.pending(b.alias,peer(b.own)).size}
    private fun contact(b:Binding,member:String?):Long{val m=b.members[member];if(m==null||!m.active()||m.contactId()<=0)throw IllegalStateException("Private peer route not ready");return m.contactId()}
    private fun send(b:Binding,msg:RemoteWire.Message,direct:String?){for(packet in RemoteWire.packets(msg)){if(direct==null)await(port.sendGroup(b.group,packet))else await(port.sendDirect(contact(b,direct),packet))}}
    private fun message(kind:RemoteWire.Kind,b:Binding,target:String?,payload:ByteArray)=RemoteWire.Message(kind,UUID.randomUUID(),b.town,b.stamp,target,payload)
    private fun sendPublic(b:Binding,msg:RemoteWire.Message){publicUpdates.execute{try{if(!closed&&b.active)send(b,msg,null)}catch(_:Exception){state="Connected · public update pending";notifyChanged()}}}
    private fun discover(b:Binding,explicit:Boolean){
        if(!b.active||closed)return;val now=System.nanoTime();val interval=15_000_000_000L
        if(b.lastDiscoverNanos!=0L&&now-b.lastDiscoverNanos<interval){if(!b.discoverTimerQueued){b.discoverTimerQueued=true;val delay=maxOf(1000L,(interval-(now-b.lastDiscoverNanos))/1_000_000L);timers.schedule({enqueue{b.discoverTimerQueued=false;if(b.active&&connected)discover(b,false)}},delay,TimeUnit.MILLISECONDS)};return}
        b.lastDiscoverNanos=now;sendPublic(b,RemoteWire.Message(RemoteWire.Kind.DISCOVER,UUID.randomUUID(),null,null,null,RemoteWire.sync(0)))
    }
    private fun ensureRoute(b:Binding,member:String,sync:Boolean){if(!b.active||!b.members.containsKey(member)||!b.pendingRoutes.add(member))return;port.ensureDirect(b.group,member).whenComplete{_,e->enqueue{b.pendingRoutes.remove(member);if(e==null&&b.active){refreshMembers(b);if(sync&&b.needsSync){b.lastSyncNanos=0;requestSync(b)};notifyChanged()}}}}
    private fun hasPublicGame(b:Binding)=b.cached!=null&&(pinned(b).isPresent||b.cached?.archivedGames()?.isNotEmpty()==true)
    private fun announce(b:Binding,force:Boolean){if(!b.owner||b.authority==null||!b.active||!force&&!hasPublicGame(b))return;val now=System.nanoTime();if(!force&&b.lastAnnounceNanos!=0L&&now-b.lastAnnounceNanos<30_000_000_000L)return;b.lastAnnounceNanos=now;sendPublic(b,message(RemoteWire.Kind.HOST,b,null,RemoteWire.hostNotice(pinned(b).orElse(null))));if(pinned(b).isPresent&&b.child)for(m in b.members.values)if(m.memberId()!=b.own&&m.active()&&m.contactId()<=0)ensureRoute(b,m.memberId(),false)}
    private fun replyDiscovery(b:Binding,member:String){if(!b.owner||b.authority==null||!b.active||!hasPublicGame(b))return;val now=System.nanoTime();val previous=b.discoveryReplies[member];if(previous!=null&&now-previous<2_000_000_000L)return;b.discoveryReplies[member]=now;sendPublic(b,message(RemoteWire.Kind.HOST,b,member,RemoteWire.hostNotice(pinned(b).orElse(null))))}
    private fun receiveNotice(root:Binding,sender:TownNetworkPort.Member,m:RemoteWire.Message){
        val town=m.town?:return;val stamp=m.stamp?:return;if(!m.target.isNullOrEmpty()&&m.target!=root.own||!sender.active()||sender.memberId()==root.own)return
        val notice=RemoteWire.hostNotice(m.body!!);if((notice.gameId==null)!=(notice.stage==null)||(notice.gameId==null)!=(notice.title==null))return
        val b=hostSession(root,sender.memberId())?:child(root,sender.memberId(),town);val existing=session(root,town)
        if(b.owner||b.town!=null&&b.town!=town||existing!=null&&existing!==b||conflictingGame(b,notice.gameId))return
        if(b.town==null){b.town=town;persist()}
        val old=b.stamp;val noticed=b.noticedStamp;val prior=if(old==null)noticed else if(noticed!=null&&noticed.generation()>old.generation())noticed else old
        if(prior!=null&&(prior.authorityId()!=stamp.authorityId()||stamp.generation()<prior.generation()||stamp.generation()==prior.generation()&&stamp!=prior))return
        val epochChanged=b.noticedStamp!=stamp;b.notice=notice;b.noticedStamp=stamp;openReplica(b);notifyChanged()
        if(b.cached==null||stamp!=b.stamp||pinned(b).map{it.gameId()}.orElse(null)!=notice.gameId){if(epochChanged){b.lastSyncNanos=0;b.syncAttempts=0};requestSync(b)}
    }
    private fun syncDelayMillis(b:Binding)=minOf(60_000L,15_000L shl minOf(2,maxOf(0,b.syncAttempts-1)))
    private fun scheduleSync(b:Binding,delay:Long){if(b.syncTimerQueued||closed)return;b.syncTimerQueued=true;timers.schedule({enqueue{b.syncTimerQueued=false;if(b.needsSync&&!closed&&connected&&b.active)requestSync(b)}},maxOf(1000L,delay),TimeUnit.MILLISECONDS)}
    private fun requestSync(b:Binding){
        val owner=b.ownerMember?:return;if(b.owner||!b.active)return;b.needsSync=true;val now=System.nanoTime();val delay=syncDelayMillis(b)
        if(b.lastSyncNanos!=0L&&now-b.lastSyncNanos<delay*1_000_000L){scheduleSync(b,delay-(now-b.lastSyncNanos)/1_000_000L);return}
        val route=b.members[owner];val privateReady=route!=null&&route.active()&&route.contactId()>0;if(b.child&&!privateReady){ensureRoute(b,owner,true);scheduleSync(b,15_000L);return}
        b.lastSyncNanos=now;b.syncAttempts=minOf(3,b.syncAttempts+1);val cursor=b.replica?.cursor()?:0L
        try{send(b,message(RemoteWire.Kind.SYNC,b,owner,RemoteWire.sync(cursor)),if(privateReady)owner else null)}finally{scheduleSync(b,syncDelayMillis(b))}
    }
    private fun broadcastNew(b:Binding,before:Long){
        refreshHostView(b);notifyChanged();try{var cursor=before;val events=ArrayList<RemoteWire.Message>();while(true){val c=b.authority!!.catchUp(b.ownSession,b.town,cursor,64);for(f in c.events())events.add(message(RemoteWire.Kind.EVENT,b,null,RemoteWire.event(f)));if(c.nextCursor()>=c.headSequence())break;cursor=c.nextCursor()}
            if(events.isNotEmpty())publicUpdates.execute{try{for(event in events){if(closed||!b.active)return@execute;send(b,event,null)}}catch(_:Exception){state="Connected · live update pending; peers can refresh";notifyChanged()}}
        }catch(_:Exception){state="Connected · live update pending; peers can refresh"};refreshHostView(b);notifyChanged()
    }
    private fun respond(b:Binding,recipient:String,req:UUID,receipt:Reply?,error:Code?,sealed:ByteArray?){val response=message(RemoteWire.Kind.REPLY,b,recipient,RemoteWire.reply(req,receipt,error,sealed,null));if(receipt is Claimed||receipt is Receipt){val packets=RemoteWire.packets(response);if(packets.size!=1)throw IOException("Compact direct reply is oversized");await(port.sendDirect(contact(b,recipient),packets[0]))}else send(b,response,recipient)}
    private fun receive(input:TownNetworkPort.Inbound?){
        if(input==null||!input.incoming()||input.text()==null)return;val text=input.text()
        if(!port.supportsLiveGames()&&text.startsWith(RemoteWire.PREFIX)){if(input.group()){val b=groups[input.localGroupId()];if(b!=null&&b.active){refreshMembers(b);val sender=b.members[input.memberId()];if(sender!=null&&sender.active())acceptSocialArchivePacket(b,sender.memberId(),text,"live")}};return}
        if(!text.startsWith(RemoteWire.PREFIX)){if(input.group()){val b=groups[input.localGroupId()];if(b!=null){refreshChat(b);notifyChanged()}};return}
        if(input.group()){
            val b=groups[input.localGroupId()]?:return;if(!b.active)return;if(b.owner||!b.members.containsKey(input.memberId()))refreshMembers(b);val sender=b.members[input.memberId()]?:return;if(!sender.active())return
            val m=assembler.accept("group:${b.group}:${sender.memberId()}",text).orElse(null)?:return
            if(m.kind==RemoteWire.Kind.DISCOVER&&m.town==null&&m.target.isNullOrEmpty()){for(a in sessions(b))if(a.owner)replyDiscovery(a,sender.memberId());return}
            if(m.kind==RemoteWire.Kind.HOST){if(!m.target.isNullOrEmpty()&&m.target!=b.own)return;refreshMembers(b);b.members[sender.memberId()]?.let{receiveNotice(b,it,m)};return};session(b,m.town)?.let{dispatch(it,sender,m,false)}
        }else{
            if(input.localContactId()<=0)return;val m=assembler.accept("direct:${input.localContactId()}",text).orElse(null)?:return;val candidates=ArrayList<Binding>()
            for(b in bindings.values)if(b.active&&b.own==m.target&&(if(m.town==null||b.town==null)!b.child else m.town==b.town)){
                if(b.owner||b.members.values.none{it.contactId()==input.localContactId()&&it.active()})refreshMembers(b)
                if(b.members.values.any{it.contactId()==input.localContactId()&&it.active()&&(b.owner||it.memberId()==b.ownerMember)})candidates.add(b)
            };if(candidates.size!=1)return;val b=candidates[0];val senders=b.members.values.filter{it.contactId()==input.localContactId()&&it.active()};if(senders.size!=1)return;dispatch(b,senders[0],m,true)
        }
    }
    private fun validHostView(b:Binding,view:TownView):Boolean{val host=peer(b.ownerMember!!);return view.members().any{it.owner()&&it.peerId()==host}&&view.pinnedGame().map{it.storytellerId()==host}.orElse(true)&&view.archivedGames().all{it.storytellerId()==host}}
    private fun validHostEvent(b:Binding,frame:EventFrame):Boolean{val host=peer(b.ownerMember!!);return when(val e=frame.payload()){is GameChanged->e.game().storytellerId()==host;is GameArchived->e.archive().storytellerId()==host;is GameCancelled->e.storytellerId()==host;else->true}}
    private fun dispatch(b:Binding,sender:TownNetworkPort.Member,m:RemoteWire.Message,direct:Boolean){
        if(!m.target.isNullOrEmpty()&&b.own!=m.target)return;if(b.town!=null&&m.town!=null&&b.town!=m.town)return
        if(b.owner){
            val authority=b.authority?:return;reconcileMembers(b);val s=memberSession(b,sender.memberId())
            if(m.kind==RemoteWire.Kind.SYNC){
                if(m.town!=null&&b.town!=m.town)return;var cursor=RemoteWire.sync(m.body!!);val view=authority.snapshot(s,b.town);if(cursor<0||cursor>view.sequence())cursor=0
                var page=8;var bytes:ByteArray?=null;while(page>=1){val c=authority.catchUp(s,b.town,cursor,page);try{bytes=RemoteWire.snapshot(view,c);break}catch(_:IOException){page/=2}};if(bytes==null)throw IOException("Public sync exceeds beta bound");send(b,message(RemoteWire.Kind.SNAPSHOT,b,sender.memberId(),bytes),sender.memberId());return
            }
            if(!direct||b.town!=m.town)return
            if(m.kind==RemoteWire.Kind.COMMAND){val r=RemoteWire.command(m.body!!);if(b.town!=r.townId())return;val before=authority.snapshot(b.ownSession,b.town).sequence();try{val reply=authority.submitStamped(s,m.stamp,r);try{respond(b,sender.memberId(),r.requestId() ?: return,reply,null,null)}finally{broadcastNew(b,before)}}catch(f:Failure){respond(b,sender.memberId(),r.requestId() ?: return,null,f.code(),null)};return}
            if(m.kind==RemoteWire.Kind.CLAIM){
                val claim=RemoteWire.claim(m.body!!);val r=claim.request;if(b.town!=r.townId())return
                val key=try{if(!crypto)throw IOException("Provider unavailable");val key=RoleSeal.validateRecipient(claim.recipientKey);val grim=authority.storytellerSnapshot(b.ownSession,b.town,r.gameId());for(shown in grim.shownBag())if(!RoleSeal.supportedRole(shown))throw IOException("Role not sealable");key}catch(_:Exception){respond(b,sender.memberId(),r.requestId() ?: return,null,Code.INVALID_INPUT,null);return}
                val before=authority.snapshot(b.ownSession,b.town).sequence();try{val result=authority.claimStamped(s,m.stamp,r);var sealed:ByteArray?=null;if(result.reveal().isPresent)try{sealed=RoleSeal.seal(key,result.reveal().get(),context(b,r,sender.memberId(),m.stamp))}catch(_:Exception){result.reveal().get().close()};try{respond(b,sender.memberId(),r.requestId() ?: return,result.receipt(),null,sealed)}finally{broadcastNew(b,before)}}catch(f:Failure){respond(b,sender.memberId(),r.requestId() ?: return,null,f.code(),null)};return
            };return
        }
        val stamp=m.stamp?:return;val town=m.town?:return;if(sender.memberId()!=b.ownerMember)return
        val announced=b.noticedStamp;if(announced!=null&&(announced.authorityId()!=stamp.authorityId()||stamp.generation()<announced.generation()||stamp.generation()==announced.generation()&&announced!=stamp))return
        if(m.kind==RemoteWire.Kind.SNAPSHOT&&direct){
            val snapshot=RemoteWire.snapshot(m.body!!);if(town!=snapshot.view.townId()||!validHostView(b,snapshot.view)||snapshot.events.any{!validHostEvent(b,it)}||snapshot.view.pinnedGame().map{conflictingGame(b,it.gameId())}.orElse(false)||snapshot.view.archivedGames().any{conflictingGame(b,it.gameId())})return
            if(b.town==null){b.town=town;persist()};openReplica(b);val replica=b.replica!!;val host=PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),stamp)
            if(b.stamp!=null&&b.stamp!=stamp){b.localClaim=null;b.localMembership=null};replica.bind(host,snapshot.view,snapshot.floor);b.stamp=stamp;for(f in snapshot.events)replica.ingest(host,f);refreshGuestView(b);reconcilePendingMembership(b);b.needsSync=replica.cursor()<snapshot.head;b.syncAttempts=0;b.lastSyncNanos=0;notifyChanged();if(b.needsSync)requestSync(b);return
        }
        if(m.kind==RemoteWire.Kind.EVENT&&!direct){
            val replica=b.replica;if(replica==null||stamp!=b.stamp){requestSync(b);return}
            try{val frame=RemoteWire.event(m.body!!);if(frame.sequence()<replica.earliestVisibleSequence())return;val payload=frame.payload();if(!validHostEvent(b,frame)||payload is GameChanged&&conflictingGame(b,payload.game().gameId()))return;val result=replica.ingest(PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),stamp),frame);refreshGuestView(b);reconcilePendingMembership(b);notifyChanged();if(result==PublicTownReplica.Ingest.BUFFERED_GAP)requestSync(b)}catch(_:Failure){requestSync(b)};return
        }
        if(m.kind==RemoteWire.Kind.REPLY&&direct){
            if(stamp!=b.stamp){requestSync(b);return};val response=RemoteWire.reply(m.body!!);val p=pending[response.request]?:return;if(p.binding!==b||!pending.remove(response.request,p))return
            try{
                if(response.error!=null){val confirmed=p.command?.let{confirmedMembership(b,it,p.beforeSequence+1,p.expectedEpoch,p.sentStamp)};if(confirmed!=null)complete(p.future,confirmed)else p.future.completeExceptionally(Failure(response.error));return}
                val update=response.update;val replica=b.replica;if(update!=null&&replica!=null&&validHostEvent(b,update))try{val ingested=replica.ingest(PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),stamp),update);refreshGuestView(b);if(ingested==PublicTownReplica.Ingest.BUFFERED_GAP)enqueue{requestSync(b)}}catch(_:Failure){enqueue{requestSync(b)}}
                if(p.claim==null){val receipt=response.receipt;if(receipt !is Receipt||p.command==null)throw IOException("Unexpected command reply");if(receipt.gameId()!=commandGame(p.command)||receipt.membershipEpoch()!=p.expectedEpoch||receipt.sequence()<p.beforeSequence||p.sentStamp!=stamp)throw IOException("Membership receipt mismatch");b.localMembership=MembershipOverlay(receipt,p.command is JoinGame,stamp);refreshGuestView(b);complete(p.future,receipt);timers.schedule({enqueue{if(b.localMembership!=null&&b.active&&!closed)requestSync(b)}},3,TimeUnit.SECONDS)}
                else{
                    val claim=response.receipt;if(claim !is Claimed)throw IOException("Unexpected claim receipt");if(claim.gameId()!=p.claim.gameId()||claim.tokenId()!=p.claim.tokenId())throw IOException("Claim receipt mismatch");b.localClaim=claim;refreshGuestView(b);timers.schedule({enqueue{if(b.localClaim===claim&&b.active&&!closed)requestSync(b)}},8,TimeUnit.SECONDS)
                    var reveal:EphemeralReveal?=null;if(response.sealed!=null&&p.key!=null&&p.key.remainingMillis()>0&&p.revealGeneration==revealGeneration.get()){val g=b.cached?.pinnedGame()?.orElse(null);if(g!=null&&g.gameId()==p.claim.gameId())try{reveal=p.key.open(response.sealed,context(b,p.claim,b.own,stamp),g.script())}catch(_:Exception){}}
                    if(reveal!=null)synchronized(this){if(p.revealGeneration!=revealGeneration.get()){reveal?.close();reveal=null}else{clearActiveReveal();activeReveal=reveal}};complete(p.future,ClaimOutcome(claim,Optional.ofNullable(reveal)))
                }
            }catch(error:Exception){p.future.completeExceptionally(error)}finally{p.clear();notifyChanged()};return
        }
    }
    override fun peerId():UUID=bindings.values.firstOrNull{it.active}?.let{peer(it.own)}?:idlePeer
    override fun peerId(town:UUID)=peer(binding(town).own)
    override fun displayName()=name
    override fun isRemote()=true
    override fun status()=state
    override fun isSynchronized(town:UUID):Boolean{val root=binding(town);val b=selected(root);return if(port.supportsLiveGames())b.active&&b.cached!=null else root.active&&root.members.isNotEmpty()}
    override fun canInvite(town:UUID):Boolean{val b=binding(town);return b.active&&b.owner}
    override fun isGameSynchronized(town:UUID,game:UUID):Boolean=try{val b=forGame(binding(town),game);b.active&&pinned(b).isPresent&&(b.owner||b.stamp!=null&&(b.noticedStamp==null||b.noticedStamp==b.stamp))}catch(_:Failure){false}
    override fun canCreateGame(town:UUID):Boolean{val root=binding(town);val host=hostSession(root,root.own);return port.supportsLiveGames()&&root.active&&(host==null||!pinned(host).isPresent)}
    override fun canHost(town:UUID):Boolean{val b=selected(binding(town));return port.supportsLiveGames()&&b.active&&b.owner&&b.authority!=null}
    override fun canHost(town:UUID,game:UUID):Boolean=try{val b=forGame(binding(town),game);port.supportsLiveGames()&&b.active&&b.owner&&b.authority!=null}catch(_:Failure){false}
    override fun game(town:UUID,game:UUID):Optional<GameView> = if(!port.supportsLiveGames())Optional.empty()else try{pinned(forGame(binding(town),game))}catch(_:Failure){Optional.empty()}
    override fun liveGames(town:UUID):List<TownClient.GameSummary>{if(!port.supportsLiveGames())return emptyList();val list=ArrayList<TownClient.GameSummary>();for(b in sessions(binding(town))){if(!b.active)continue;val g=pinned(b).orElse(null)?:continue;val m=b.members[b.ownerMember];list.add(TownClient.GameSummary(g.gameId(),g.title(),if(b.owner)name else m?.name()?:"Storyteller",g.stage(),b.owner))};list.sortWith(compareBy<TownClient.GameSummary>{it.title()}.thenBy{it.gameId().toString()});return TownProtocol.immutableList(list)}
    override fun selectGame(town:UUID,game:UUID){if(!port.supportsLiveGames())throw IllegalStateException("Games are nearby only");val root=binding(town);val b=forGame(root,game);root.selected=b.alias;clearVolatileReveal();enqueue{persist();if(!b.owner&&(b.cached==null||b.noticedStamp!=null&&b.noticedStamp!=b.stamp))requestSync(b);notifyChanged()};notifyChanged()}
    private fun digital(b:Binding):Boolean{
        if(!port.supportsLiveGames()||!crypto||!b.active||b.cached==null||!b.owner&&b.noticedStamp!=null&&b.noticedStamp!=b.stamp)return false
        if(!b.owner){val m=b.members[b.ownerMember];return m!=null&&m.active()&&m.contactId()>0}
        val g=b.cached?.pinnedGame()?.orElse(null)?:return false;return g.seats().all{seat->b.members.values.any{peer(it.memberId())==seat.peerId()&&it.active()&&it.contactId()>0}}
    }
    override fun digitalRevealAvailable(town:UUID)=digital(selected(binding(town)))
    override fun digitalRevealAvailable(town:UUID,game:UUID)=try{digital(forGame(binding(town),game))}catch(_:Failure){false}
    override fun listTowns():List<TownSummary>{val result=groups.values.map{b->val v=selected(b).cached;TownSummary(b.alias,b.name,v?.membershipEpoch()?:0L,v?.sequence()?:0L)}.sortedBy{it.name()};return TownProtocol.immutableList(result)}
    override fun snapshot(town:UUID):TownView{
        val root=binding(town);val b=selected(root);val cache=b.cached;val archives=ArrayList<ArchiveView>();val seen=HashSet<UUID>();for(a in sessions(root))for(archive in a.cached?.archivedGames().orEmpty())if(seen.add(archive.gameId()))archives.add(archive);for(a in socialArchives.archives(root.alias))if(seen.add(a.gameId()))archives.add(a)
        val members=ArrayList<MemberView>();for(m in root.members.values)members.add(MemberView(peer(m.memberId()),m.name(),m.owner()));if(root.owner&&members.none{it.peerId()==peer(root.own)})members.add(MemberView(peer(root.own),name,true))
        return if(cache!=null)TownView(cache.townId(),root.name,cache.membershipEpoch(),cache.sequence(),members,if(port.supportsLiveGames())cache.pinnedGame()else Optional.empty(),archives)else TownView(root.alias,root.name,0,0,members,Optional.empty(),archives)
    }
    override fun catchUp(town:UUID,after:Long,limit:Int):CatchUp{
        val b=selected(binding(town));val authority=b.authority;if(b.owner&&authority!=null)return authority.catchUp(b.ownSession,b.town,after,limit)
        val replica=b.replica?:return CatchUp(1,after,after,0,emptyList());val all=replica.history();val page=ArrayList<EventFrame>();for(f in all)if(f.sequence()>after&&page.size<limit)page.add(f);val floor=all.firstOrNull()?.sequence()?:1;val next=page.lastOrNull()?.sequence()?:after;return CatchUp(floor,next,replica.cursor(),b.cached?.membershipEpoch()?:0,page)
    }
    override fun storytellerSnapshot(town:UUID,game:UUID):PrivateGrim{if(!port.supportsLiveGames())throw Failure(Code.NOT_AUTHORIZED);val b=forGame(binding(town),game);val authority=b.authority;if(!b.owner||authority==null)throw Failure(Code.NOT_AUTHORIZED);return authority.storytellerSnapshot(b.ownSession,b.town,game)}
    override fun chatHistory(town:UUID)=binding(town).chat
    override fun createTownAsync(title:String?):CompletableFuture<TownCreated> = task{requireOnline();val group=await(port.createTown(title));if(!group.owner())throw IOException("Core did not return owner");val b=observe(group);refreshMembers(b);if(port.supportsLiveGames()){openAuthority(b,true);reconcileMembers(b)};refreshChat(b);notifyChanged();TownCreated(b.alias,b.cached?.sequence()?:0,b.cached?.membershipEpoch()?:0)}
    override fun inviteAsync(town:UUID):CompletableFuture<String> = task{requireOnline();val b=binding(town);if(!b.owner)throw Failure(Code.NOT_AUTHORIZED);port.createJoinInvite(b.group).get(110,TimeUnit.SECONDS)}
    override fun joinInviteAsync(link:String?):CompletableFuture<Void> = task{requireOnline();port.joinInvite(link).get(110,TimeUnit.SECONDS);refreshGroups(true);null}
    override fun sendChatAsync(town:UUID,text:String?):CompletableFuture<Void> = sendChatTrackedAsync(town,text).thenApply{null}
    override fun sendChatTrackedAsync(town:UUID,text:String?):CompletableFuture<Long> = task{
        requireOnline();if(!port.supportsSocialChat())throw IllegalStateException("Use the social Town chat");val b=binding(town);if(!b.active)throw Failure(Code.NOT_AUTHORIZED);if(text==null||text.trim{it<=' '}.isEmpty()||text.startsWith(RemoteWire.PREFIX)||text.toByteArray(Charsets.UTF_8).size>3000)throw Failure(Code.INVALID_INPUT)
        val id=await(port.sendGroupTracked(b.group,text));try{refreshChat(b)}catch(_:Exception){};notifyChanged();id
    }
    override fun submitAsync(town:UUID,command:Command):CompletableFuture<Reply>{
        if(command is SendChat)return sendChatAsync(town,command.text()).thenApply{Receipt(0,0,null,0)}
        if(!port.supportsLiveGames())return denied()
        val result=CompletableFuture<Reply>();task<Void>{
            requireOnline();val root=binding(town);if(!root.active)throw Failure(Code.NOT_AUTHORIZED);refreshMembers(root)
            val b=if(command is CreateGame){val host=hostSession(root,root.own)?:child(root,root.own,null);openAuthority(host,true);reconcileMembers(host);if(pinned(host).isPresent)throw Failure(Code.INVALID_INPUT);host}else forGame(root,commandGame(command))
            val cached=b.cached?:throw IllegalStateException("Waiting for Storyteller sync");if(!b.owner&&b.noticedStamp!=null&&b.noticedStamp!=b.stamp)throw IllegalStateException("Waiting for Storyteller sync")
            if(b.owner){reconcileMembers(b);val authority=b.authority!!;val before=authority.snapshot(b.ownSession,b.town).sequence();val reply=authority.submit(b.ownSession,Request(UUID.randomUUID(),b.town,b.cached!!.membershipEpoch(),command));if(command is CreateGame){root.selected=b.alias;persist();refreshHostView(b);announce(b,true)};broadcastNew(b,before);if(command is FinishGame||command is CancelGame)announce(b,true);result.complete(reply)}
            else{
                if(command !is JoinGame&&command !is LeaveGame)throw Failure(Code.NOT_AUTHORIZED);val owner=b.ownerMember
                if(b.members[owner]?.contactId()?.let{it<=0}!=false){await(port.ensureDirect(b.group,owner));refreshMembers(b)}
                val already=confirmedMembership(b,command,0,b.cached!!.membershipEpoch(),b.stamp);if(already!=null){result.complete(already);return@task null}
                val overlay=b.localMembership;if(overlay!=null&&overlay.receipt.gameId()==commandGame(command)&&overlay.joined==(command is JoinGame)&&overlay.stamp==b.stamp){result.complete(overlay.receipt);return@task null}
                for(previous in pending.values)if(previous.binding===b&&command==previous.command&&previous.sentStamp==b.stamp){previous.future.whenComplete{v,e->if(e!=null)result.completeExceptionally(e)else result.complete(v as Reply)};return@task null}
                val req=UUID.randomUUID();val r=Request(req,b.town,b.cached!!.membershipEpoch(),command);val p=Pending(b,req,result,null,null,0,command);pending[req]=p;timers.schedule({timeout(p)},40,TimeUnit.SECONDS)
                try{send(b,message(RemoteWire.Kind.COMMAND,b,owner,RemoteWire.command(r)),owner)}catch(e:Exception){pending.remove(req,p);p.future.completeExceptionally(e)}
            };null
        }.exceptionally{e->result.completeExceptionally(e);null};return result
    }
    @Synchronized override fun isVolatileRevealPrepared()=!closed&&connected&&crypto&&prepared!=null
    @Synchronized override fun prepareVolatileReveal(){
        if(closed||!connected||!crypto||prepared!=null||preparing==revealGeneration.get())return;val generation=revealGeneration.get();preparing=generation
        revealKeys.execute{var made:RoleSeal.Prepared?=null;var ready=false;try{made=RoleSeal.prepare();synchronized(this){if(!closed&&generation==revealGeneration.get()&&prepared==null){prepared=made;made=null;ready=true}}}catch(_:Exception){}finally{made?.close();synchronized(this){if(preparing==generation)preparing=-1};if(ready)notifyChanged()}}
    }
    override fun claimAsync(town:UUID,game:UUID,token:UUID):CompletableFuture<ClaimOutcome>{
        if(!port.supportsLiveGames())return denied();val tap=System.nanoTime();val warm:RoleSeal.Prepared?;val generation:Long
        synchronized(this){warm=prepared;prepared=null;clearVolatileReveal();generation=revealGeneration.get();inflightWarm=warm}
        val result=CompletableFuture<ClaimOutcome>();task<Void>(0){
            requireOnline();val b=forGame(binding(town),game);if(!digital(b))throw IllegalStateException("Private digital reveal unavailable; ask Storyteller");if(generation!=revealGeneration.get())throw IllegalStateException("Reveal cancelled")
            val key=if(warm==null)RoleSeal.begin(tap)else warm.activate(tap);if(generation!=revealGeneration.get()){key.close();throw IllegalStateException("Reveal cancelled")};val req=UUID.randomUUID();val claim=ClaimRequest(req,b.town,b.cached!!.membershipEpoch(),game,token);val p=Pending(b,req,result,claim,key,generation)
            synchronized(this){if(generation!=revealGeneration.get()){key.close();throw IllegalStateException("Reveal cancelled")};pending[req]=p};val remaining=key.remainingMillis();if(remaining<=0){timeout(p);return@task null};timers.schedule({timeout(p)},remaining,TimeUnit.MILLISECONDS)
            try{val packets=RemoteWire.packets(message(RemoteWire.Kind.CLAIM,b,b.ownerMember,RemoteWire.claim(claim,key.publicKey())));val target=contact(b,b.ownerMember);if(packets.size!=1)throw IOException("Claim unexpectedly multi-packet");val sent=synchronized(this){if(generation!=revealGeneration.get()||key.remainingMillis()==0L)throw IllegalStateException("Reveal cancelled");port.sendDirect(target,packets[0])};await(sent)}catch(e:Exception){if(pending.remove(req,p)){p.clear();p.future.completeExceptionally(e)}};null
        }.exceptionally{e->result.completeExceptionally(e);null}.whenComplete{_,_->warm?.close();synchronized(this){if(inflightWarm===warm)inflightWarm=null}};return result
    }
    private fun timeout(p:Pending){if(pending.remove(p.request,p)){p.clear();p.future.completeExceptionally(TimeoutException(if(p.claim==null)"Storyteller not responding; refresh" else "Reveal window closed. If slot was chosen, ask Storyteller."))}}
    @Synchronized private fun clearActiveReveal(){activeReveal?.close();activeReveal=null}
    @Synchronized override fun clearVolatileReveal(){revealGeneration.incrementAndGet();prepared?.close();prepared=null;inflightWarm?.close();inflightWarm=null;clearActiveReveal();for(p in pending.values)if(p.claim!=null&&pending.remove(p.request,p)){p.clear();p.future.completeExceptionally(IllegalStateException("Reveal hidden; ask Storyteller if issued"))}}
    @Throws(IOException::class) override fun close(){if(closed)return;closed=true;clearVolatileReveal();for(p in pending.values){p.clear();p.future.completeExceptionally(IllegalStateException("Town connection closed"))};pending.clear();worker.shutdownNow();timers.shutdownNow();publicUpdates.shutdownNow();revealKeys.shutdownNow();for(b in bindings.values){b.authority?.close();b.replica?.close()};port.close();lease.close()}
    companion object {
        private const val IO_TIMEOUT=20L
        private fun peer(memberId:String)=UUID.nameUUIDFromBytes(("Nocturne verified SimpleX member v1:"+memberId).toByteArray(Charsets.UTF_8))
        private fun <T> await(future:CompletableFuture<T>):T=future.get(IO_TIMEOUT,TimeUnit.SECONDS)
        @Suppress("UNCHECKED_CAST")private fun <T> complete(result:CompletableFuture<*>,value:T){(result as CompletableFuture<T>).complete(value)}
        private fun context(b:Binding,request:ClaimRequest,recipient:String,stamp:AuthorityStamp?)=RoleSeal.Context(b.town,request.gameId(),request.tokenId(),request.requestId(),stamp,recipient)
        private fun <T> denied()=CompletableFuture<T>().also{it.completeExceptionally(IllegalStateException("Live games are nearby only"))}
        @JvmStatic @Throws(IOException::class) fun open(privateDir:File,displayName:String?,transport:TownNetworkPort)=RemoteTownClient(privateDir,displayName,transport)
    }
}
