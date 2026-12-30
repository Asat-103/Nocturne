package com.nocturne.towns;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.*;
import java.util.concurrent.*;
import static com.nocturne.towns.TownProtocol.*;

/**
 * Live friend-beta bridge. Actual SimpleX group/chat/invite transport is injected. Each game authority is bound to its authenticated creator member; no owner-to-other-ST private-map transfer or election.
 * Group chat remains independent of owner's live game; remote commands and sealed roles use verified
 * direct contacts. Public event gaps resync via directed authenticated catch-up.
 */
public final class RemoteTownClient implements TownClient {
    private static final long IO_TIMEOUT=20;
    private static UUID peer(String memberId){return UUID.nameUUIDFromBytes(("Nocturne verified SimpleX member v1:"+memberId).getBytes(StandardCharsets.UTF_8));}
    private static final class HostAuth implements AuthVerifier {
        final Map<UUID,Peer> sessions=new HashMap<>();final Map<String,Session> byMember=new HashMap<>();
        synchronized Session bind(String member,String name){Session s=byMember.get(member);if(s==null){s=new Session(UUID.randomUUID());byMember.put(member,s);}sessions.put(s.handle(),new Peer(peer(member),name==null||name.trim().isEmpty()?"Member":name));return s;}
        synchronized void retain(Set<String> members){Iterator<Map.Entry<String,Session>> it=byMember.entrySet().iterator();while(it.hasNext()){Map.Entry<String,Session> e=it.next();if(!members.contains(e.getKey())){sessions.remove(e.getValue().handle());it.remove();}}}
        @Override public synchronized Peer require(Session s){Peer p=s==null?null:sessions.get(s.handle());if(p==null)throw new Failure(Code.NOT_AUTHENTICATED);return p;}
    }
    private static final class Binding {
        final UUID alias;final long group;
        volatile String name,own,ownerMember;
        final boolean child;volatile UUID selected;volatile RemoteWire.HostNotice notice;volatile AuthorityStamp noticedStamp;long lastAnnounceNanos,lastDiscoverNanos;boolean discoverTimerQueued;final Map<String,Long> discoveryReplies=new HashMap<>();final java.util.concurrent.atomic.AtomicBoolean archivesFlushing=new java.util.concurrent.atomic.AtomicBoolean();
        volatile UUID town;
        volatile boolean owner,active;
        volatile Map<String,TownNetworkPort.Member> members=Collections.emptyMap();
        volatile TownView cached;
        volatile List<ChatLine> chat=Collections.emptyList();boolean chatLoaded;
        volatile PublicTownReplica replica;
        volatile Claimed localClaim; // role-free, session-only receipt overlay until durable public event arrives
        volatile MembershipOverlay localMembership;
        DurableTownService authority;HostAuth auth;Session ownSession;
        volatile AuthorityStamp stamp;long lastSyncNanos;boolean needsSync,syncTimerQueued;int syncAttempts;final Set<String> pendingRoutes=new HashSet<>();
        Binding(UUID alias,long group,String name,String own,boolean owner){this(alias,group,name,own,owner,false);}
        Binding(UUID alias,long group,String name,String own,boolean owner,boolean child){this.alias=alias;this.group=group;this.name=name;this.own=own;this.owner=owner;this.child=child;}
    }
    private record MembershipOverlay(Receipt receipt,boolean joined,AuthorityStamp stamp){}
    private static final class Pending {
        final Binding binding;final UUID request;final CompletableFuture<?> future;
        final ClaimRequest claim;final RoleSeal.Recipient key;final long revealGeneration;final Command command;final long beforeSequence,expectedEpoch;final AuthorityStamp sentStamp;
        Pending(Binding b,UUID req,CompletableFuture<?> f,ClaimRequest c,RoleSeal.Recipient k,long generation){this(b,req,f,c,k,generation,null);}
        Pending(Binding b,UUID req,CompletableFuture<?> f,ClaimRequest c,RoleSeal.Recipient k,long generation,Command command){binding=b;request=req;future=f;claim=c;key=k;revealGeneration=generation;this.command=command;TownView raw=b.replica==null?null:b.replica.snapshot().orElse(null);beforeSequence=raw==null?0:raw.sequence();expectedEpoch=raw==null?0:raw.membershipEpoch();sentStamp=b.stamp;}
        void clear(){if(key!=null)key.close();}
    }
    private final File folder;private final String name;private final TownNetworkPort port;
    private final AtomicTownFile index;private final AtomicTownFile.Lease lease;private final SocialArchiveStore socialArchives;
    private static final class Job implements Runnable,Comparable<Job>{
        static final java.util.concurrent.atomic.AtomicLong NEXT=new java.util.concurrent.atomic.AtomicLong();final long order=NEXT.getAndIncrement();final int priority;final Runnable run;
        Job(int priority,Runnable run){this.priority=priority;this.run=run;}public int compareTo(Job other){int p=Integer.compare(priority,other.priority);return p==0?Long.compare(order,other.order):p;}public void run(){run.run();}
    }
    private final ExecutorService worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,new PriorityBlockingQueue<Runnable>(),r->{Thread t=new Thread(r,"Nocturne-Remote-Town");t.setDaemon(true);return t;});
    private final ExecutorService publicUpdates=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Nocturne-Public-Updates");t.setDaemon(true);return t;});
    private final ExecutorService revealKeys=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Nocturne-Role-Key");t.setDaemon(true);return t;});
    private RoleSeal.Prepared prepared,inflightWarm;private long preparing=-1;
    private final ScheduledExecutorService timers=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"Nocturne-Remote-Town-Timeout");t.setDaemon(true);return t;});
    private final Map<UUID,Binding> bindings=new ConcurrentHashMap<>();
    private final Map<Long,Binding> groups=new ConcurrentHashMap<>();
    private final Map<UUID,Pending> pending=new ConcurrentHashMap<>();
    private final RemoteWire.Assembler assembler=new RemoteWire.Assembler();
    private volatile boolean connected,closed,crypto;
    private volatile String state="Offline";
    private volatile Runnable changed=()->{};
    private final java.util.concurrent.atomic.AtomicBoolean refreshQueued=new java.util.concurrent.atomic.AtomicBoolean();
    private volatile EphemeralReveal activeReveal;private final java.util.concurrent.atomic.AtomicLong revealGeneration=new java.util.concurrent.atomic.AtomicLong();
    private final UUID idlePeer=UUID.randomUUID();

    private RemoteTownClient(File folder,String name,TownNetworkPort port)throws IOException{
        this.folder=folder;this.name=name==null||name.trim().isEmpty()?"Player":name.trim();this.port=Objects.requireNonNull(port);
        lease=new AtomicTownFile.Lease(new File(folder,"remote-index.lock"));index=new AtomicTownFile(new File(folder,"remote-index.bin"));socialArchives=new SocialArchiveStore(folder);
        try{if(index.exists())index.read(i->{
            int n=TownCodec.count(i);TownCodec.check(n<=200,"Too many local Towns");
            for(int k=0;k<n;k++){Binding b=new Binding(TownCodec.id(i),i.readLong(),TownCodec.required(i),TownCodec.required(i),i.readBoolean());b.ownerMember=TownCodec.str(i);b.town=TownCodec.uuid(i);TownCodec.check(groups.put(b.group,b)==null&&bindings.put(b.alias,b)==null,"Duplicate Town binding");}
            if(i.available()>0){
                TownCodec.check(i.readInt()==0x544f574e,"Unknown Town index extension");int children=TownCodec.count(i);TownCodec.check(children<=256,"Too many local game hosts");
                for(int k=0;k<children;k++){Binding b=new Binding(TownCodec.id(i),i.readLong(),TownCodec.required(i),TownCodec.required(i),i.readBoolean(),true);b.ownerMember=TownCodec.required(i);b.town=TownCodec.uuid(i);TownCodec.check(groups.containsKey(b.group)&&b.own.equals(groups.get(b.group).own)&&b.owner==b.own.equals(b.ownerMember)&&bindings.put(b.alias,b)==null,"Bad game authority binding");}
                int selections=TownCodec.count(i);TownCodec.check(selections<=200,"Too many selections");for(int k=0;k<selections;k++){Binding root=bindings.get(TownCodec.id(i));UUID selected=TownCodec.uuid(i);TownCodec.check(root!=null&&!root.child&&(selected==null||bindings.containsKey(selected)&&bindings.get(selected).group==root.group),"Invalid game selection");root.selected=selected;}
            }
            return true;
        });}catch(IOException|RuntimeException e){lease.close();throw e;}
        port.onMessage(in->enqueue(in!=null&&!in.group()?0:1,()->receive(in)));port.onGroupChanged(()->{if(refreshQueued.compareAndSet(false,true))enqueue(()->{try{return refreshGroups(false);}finally{refreshQueued.set(false);}});});port.onStatus(s->{state=s.state()+" · "+s.detail();notifyChanged();});
    }
    public static RemoteTownClient open(File privateDir,String displayName,TownNetworkPort transport)throws IOException{return new RemoteTownClient(privateDir,displayName,transport);}
    private void writeBinding(DataOutputStream o,Binding b)throws IOException{TownCodec.uuid(o,b.alias);o.writeLong(b.group);TownCodec.str(o,b.name);TownCodec.str(o,b.own);o.writeBoolean(b.owner);TownCodec.str(o,b.ownerMember);TownCodec.uuid(o,b.town);}
    private void persist()throws IOException{index.write(o->{TownCodec.rows(o,groups.size());for(Binding b:groups.values())writeBinding(o,b);List<Binding> children=new ArrayList<>();for(Binding b:bindings.values())if(b.child)children.add(b);o.writeInt(0x544f574e);TownCodec.rows(o,children.size());for(Binding b:children)writeBinding(o,b);TownCodec.rows(o,groups.size());for(Binding b:groups.values()){TownCodec.uuid(o,b.alias);TownCodec.uuid(o,b.selected);}});}
    private List<Binding> sessions(Binding root){List<Binding> result=new ArrayList<>();result.add(root);for(Binding b:bindings.values())if(b.child&&b.group==root.group)result.add(b);return result;}
    private Binding root(Binding b){return groups.get(b.group);}
    private Optional<GameView> pinned(Binding b){return b.cached==null?Optional.empty():b.cached.pinnedGame();}
    private UUID knownGame(Binding b){return pinned(b).map(GameView::gameId).orElse(b.cached==null&&b.notice!=null?b.notice.gameId():null);}
    private Binding selected(Binding root){Binding b=root.selected==null?null:bindings.get(root.selected);if(b!=null&&b.active&&knownGame(b)!=null)return b;return sessions(root).stream().filter(x->x.active&&knownGame(x)!=null).min(Comparator.comparing(x->knownGame(x).toString())).orElse(root);}
    private Binding forGame(Binding root,UUID game){if(game==null)return selected(root);Binding found=null;for(Binding b:sessions(root))if(b.active&&game.equals(knownGame(b))){if(found!=null)throw new Failure(Code.REPLICA_CONFLICT);found=b;}if(found==null)throw new Failure(Code.INVALID_INPUT);return found;}
    private Binding session(Binding root,UUID authorityTown){if(authorityTown==null)return root;for(Binding b:sessions(root))if(authorityTown.equals(b.town))return b;return null;}
    private boolean conflictingGame(Binding b,UUID game){if(game==null)return false;for(Binding a:sessions(root(b)))if(a!=b){if(game.equals(knownGame(a)))return true;if(a.cached!=null&&a.cached.archivedGames().stream().anyMatch(x->x.gameId().equals(game)))return true;}return false;}
    private Binding hostSession(Binding root,String member){if(member.equals(root.ownerMember))return root;for(Binding b:sessions(root))if(b.child&&member.equals(b.ownerMember))return b;return null;}
    private Binding child(Binding root,String creator,UUID town)throws IOException{
        Binding old=hostSession(root,creator);if(old!=null){if(old.town!=null&&town!=null&&!old.town.equals(town))throw new IOException("Conflicting game authority");return old;}
        if(!root.members.containsKey(creator)&&!root.own.equals(creator))throw new Failure(Code.NOT_AUTHORIZED);
        if(bindings.size()>=456)throw new IOException("Too many game authority bindings");
        if(town!=null&&session(root,town)!=null)throw new Failure(Code.REPLICA_CONFLICT);
        Binding b=new Binding(UUID.randomUUID(),root.group,root.name,root.own,root.own.equals(creator),true);b.ownerMember=creator;b.town=town;b.active=root.active;b.members=root.members;bindings.put(b.alias,b);persist();return b;
    }
    private UUID commandGame(Command c){
        if(c instanceof JoinGame x)return x.gameId();if(c instanceof LeaveGame x)return x.gameId();if(c instanceof LockGame x)return x.gameId();if(c instanceof SetBag x)return x.gameId();if(c instanceof SetPrivateBag x)return x.gameId();if(c instanceof UpdatePrivateRole x)return x.gameId();if(c instanceof PublishBag x)return x.gameId();if(c instanceof ClaimToken x)return x.gameId();if(c instanceof StartGame x)return x.gameId();if(c instanceof ReorderSeats x)return x.gameId();if(c instanceof AdvancePhase x)return x.gameId();if(c instanceof SetPublicPhase x)return x.gameId();if(c instanceof SetPublicSeatName x)return x.gameId();if(c instanceof SetSeatStatus x)return x.gameId();if(c instanceof FinishGame x)return x.gameId();if(c instanceof CancelGame x)return x.gameId();return null;
    }
    private interface Work<T>{T run()throws Exception;}
    private <T> CompletableFuture<T> task(Work<T> work){return task(1,work);}
    private <T> CompletableFuture<T> task(int priority,Work<T> work){CompletableFuture<T> f=new CompletableFuture<>();if(closed){f.completeExceptionally(new IllegalStateException("Towns closed"));return f;}worker.execute(new Job(priority,()->{try{f.complete(work.run());}catch(Exception e){f.completeExceptionally(e);}}));return f;}
    private void enqueue(Work<Void> work){enqueue(1,work);}
    private void enqueue(int priority,Work<Void> work){if(!closed)worker.execute(new Job(priority,()->{try{work.run();}catch(Exception ignored){state="Connected · game sync pending";notifyChanged();}}));}
    private static <T>T await(CompletableFuture<T> future)throws Exception{return future.get(IO_TIMEOUT,TimeUnit.SECONDS);}
    private void notifyChanged(){try{changed.run();}catch(RuntimeException ignored){}}
    @Override public void onChanged(Runnable callback){changed=callback==null?()->{}:callback;}
    public CompletableFuture<Void> connectAsync(boolean consent){return task(()->{
        port.connect(name,consent).get(90,TimeUnit.SECONDS);connected=true;crypto=port.supportsLiveGames()&&RoleSeal.providerAvailable();state=port.supportsLiveGames()?(crypto?"Nearby game connected":"Nearby game · physical role reveal only"):"Private messaging ready";
        refreshGroups(true);notifyChanged();return null;
    });}
    public CompletableFuture<Void> refreshAsync(){return task(()->{if(connected)await(port.resume());refreshGroups(true);return null;});}
    public String diagnostics(){return port.diagnostics();}
    private Binding binding(UUID alias){Binding b=bindings.get(alias);if(b==null)throw new Failure(Code.NOT_AUTHORIZED);return b;}
    private void requireOnline(){if(!connected||closed)throw new IllegalStateException("Connect Towns first");}
    private Binding observe(TownNetworkPort.Group group)throws IOException{
        if(group.ownMemberId()==null||group.ownMemberId().isEmpty())throw new IOException("Missing trusted group identity");
        Binding b=groups.get(group.id());if(b==null){b=new Binding(UUID.randomUUID(),group.id(),group.name(),group.ownMemberId(),group.owner());groups.put(b.group,b);bindings.put(b.alias,b);persist();}
        else{if(!b.own.equals(group.ownMemberId())||b.owner!=group.owner())throw new IOException("Group identity changed; explicit recovery required");b.name=group.name();}
        b.active=true;return b;
    }
    private Void refreshGroups(boolean explicit)throws Exception{
        if(closed||!connected)return null;
        Set<Long> active=new HashSet<>();for(TownNetworkPort.Group group:await(port.groups())){
            Binding b=observe(group);active.add(b.group);refreshMembers(b);
            if(!port.supportsLiveGames()){
                // Existing legacy relay authority/replica remains on disk and exposes completed
                // archives, but never announces or accepts live gameplay over this social port.
                for(Binding a:sessions(b))if(a.town!=null){a.members=b.members;a.active=b.active;if(a.owner)openAuthority(a,false);else openReplica(a);}
                if(explicit||!b.chatLoaded)refreshChat(b);flushArchives(b);continue;
            }
            for(Binding a:sessions(b)){
                a.members=b.members;a.active=b.active&&(a.owner||a.ownerMember==null||b.members.containsKey(a.ownerMember));
                if(!a.active)continue;
                if(a.owner){openAuthority(a,true);reconcileMembers(a);refreshHostView(a);if(explicit)announce(a,false);}
                else {if(a.town!=null)openReplica(a);if(a.cached==null||explicit&&(a.child||pinned(a).isPresent()))requestSync(a);}
            }
            discover(b,explicit);if(explicit||!b.chatLoaded)refreshChat(b);
        }
        for(Binding root:groups.values())if(!active.contains(root.group))for(Binding b:sessions(root)){if(b.replica!=null&&b.replica.boundHost().isPresent())try{b.replica.revokeByAuthenticatedHost(b.replica.boundHost().get());}catch(RuntimeException ignored){}b.active=false;b.cached=null;}
        persist();notifyChanged();return null;
    }
    private void refreshMembers(Binding b)throws Exception{
        Binding root=root(b);if(root==null)throw new IOException("Unknown group");b=root;
        Map<String,TownNetworkPort.Member> map=new LinkedHashMap<>();String owner=null;
        for(TownNetworkPort.Member m:await(port.members(b.group))){
            if(m.groupId()!=b.group||m.memberId()==null||m.memberId().isEmpty()||!m.active())continue;
            if(map.put(m.memberId(),m)!=null)throw new IOException("Duplicate member identity");
            if(m.owner()){if(owner!=null&&!owner.equals(m.memberId()))throw new IOException("Ambiguous owner");owner=m.memberId();}
        }
        if(b.owner){if(owner!=null&&!owner.equals(b.own))throw new IOException("Owner mismatch");owner=b.own;}
        else if(owner==null)throw new IOException("Waiting for trusted owner membership");
        if(b.ownerMember!=null&&!b.ownerMember.equals(owner))throw new IOException("Host ownership changed; recovery required");
        b.ownerMember=owner;b.members=Collections.unmodifiableMap(map);for(Binding a:sessions(b))if(a.child){a.members=b.members;a.active=b.active&&(a.owner||a.members.containsKey(a.ownerMember));}
    }
    private void openAuthority(Binding b,boolean create)throws Exception{
        if(b.authority!=null)return;
        b.auth=new HostAuth();b.ownSession=b.auth.bind(b.own,name);
        b.authority=DurableTownService.open(new File(folder,"host-"+b.alias),b.auth);
        if(b.town==null){List<TownSummary> known=b.authority.listTowns(b.ownSession);if(known.size()==1)b.town=known.get(0).townId();else if(known.isEmpty()&&create){TownCreated made=(TownCreated)b.authority.submit(b.ownSession,new Request(UUID.randomUUID(),null,0,new CreateTown(b.name)));b.town=made.townId();}else{b.authority.close();b.authority=null;throw new IOException("Unknown or ambiguous host town");}persist();}
        b.stamp=b.authority.stamp();refreshHostView(b);
    }
    private TownView membershipOverlay(Binding b,TownView base){
        MembershipOverlay overlay=b.localMembership;if(overlay==null)return base;
        Receipt r=overlay.receipt();GameView g=base.pinnedGame().orElse(null);if(g==null||!g.gameId().equals(r.gameId())||g.stage()!=Stage.JOINING||base.membershipEpoch()!=r.membershipEpoch()||base.sequence()>=r.sequence()||!Objects.equals(overlay.stamp(),b.stamp)){b.localMembership=null;return base;}
        UUID own=peer(b.own);List<SeatView> seats=new ArrayList<>(g.seats());boolean joined=seats.stream().anyMatch(x->x.peerId().equals(own));
        if(joined==overlay.joined()){b.localMembership=null;return base;}
        if(overlay.joined()){String display=base.members().stream().filter(x->x.peerId().equals(own)).map(MemberView::displayName).findFirst().orElse(name);seats.add(new SeatView(own,display,true,false,false));}
        else seats.removeIf(x->x.peerId().equals(own));
        GameView visible=new GameView(g.gameId(),g.storytellerId(),g.title(),g.script(),g.stage(),g.lockedCount(),g.revision(),g.phase(),g.cycle(),seats,g.availableTokens(),g.slots());
        return new TownView(base.townId(),base.name(),base.membershipEpoch(),base.sequence(),base.members(),Optional.of(visible),base.archivedGames());
    }
    private Receipt confirmedMembership(Binding b,Command command,long floor,long epoch,AuthorityStamp stamp){
        if(!(command instanceof JoinGame)&&!(command instanceof LeaveGame)||b.replica==null||!b.active||!Objects.equals(stamp,b.stamp))return null;
        TownView base=b.replica.snapshot().orElse(null);if(base==null||base.sequence()<floor||base.membershipEpoch()!=epoch)return null;
        GameView g=base.pinnedGame().orElse(null);UUID game=commandGame(command);if(g==null||!g.gameId().equals(game))return null;
        boolean joined=g.seats().stream().anyMatch(x->x.peerId().equals(peer(b.own)));if(joined!=(command instanceof JoinGame))return null;
        return new Receipt(base.sequence(),base.membershipEpoch(),game,g.revision());
    }
    private void reconcilePendingMembership(Binding b){
        for(Pending p:pending.values())if(p.binding==b&&p.command!=null){Receipt confirmed=confirmedMembership(b,p.command,p.beforeSequence+1,p.expectedEpoch,p.sentStamp);if(confirmed!=null&&pending.remove(p.request,p)){complete(p.future,confirmed);p.clear();}}
    }
    private void refreshGuestView(Binding b){
        TownView base=b.replica==null?null:b.replica.snapshot().orElse(null);Claimed receipt=b.localClaim;
        if(base==null){b.cached=null;b.localClaim=null;b.localMembership=null;return;}
        base=membershipOverlay(b,base);
        if(receipt==null){b.cached=base;return;}
        GameView g=base.pinnedGame().orElse(null);
        if(g==null||!g.gameId().equals(receipt.gameId())||g.stage()!=Stage.DRAWING||base.membershipEpoch()!=receipt.membershipEpoch()||base.sequence()>=receipt.sequence()){
            b.cached=base;b.localClaim=null;return;
        }
        SlotView slot=g.slots().stream().filter(x->x.tokenId().equals(receipt.tokenId())).findFirst().orElse(null);
        if(slot==null||slot.claimed()||g.seats().stream().noneMatch(x->x.peerId().equals(peer(b.own)))){b.cached=base;b.localClaim=null;return;}
        List<SlotView> slots=new ArrayList<>();for(SlotView x:g.slots())slots.add(x.tokenId().equals(receipt.tokenId())?new SlotView(x.number(),x.tokenId(),true):x);
        List<UUID> available=new ArrayList<>(g.availableTokens());available.remove(receipt.tokenId());List<SeatView> seats=new ArrayList<>();
        for(SeatView x:g.seats())seats.add(x.peerId().equals(peer(b.own))?new SeatView(x.peerId(),x.displayName(),x.alive(),x.deadVoteAvailable(),true):x);
        // Do not manufacture sequence/revision or persist an event: actual host's authenticated
        // compact receipt marks only the local consumed slot until full public replication catches up.
        GameView visible=new GameView(g.gameId(),g.storytellerId(),g.title(),g.script(),g.stage(),g.lockedCount(),g.revision(),g.phase(),g.cycle(),seats,available,slots);
        b.cached=new TownView(base.townId(),base.name(),base.membershipEpoch(),base.sequence(),base.members(),Optional.of(visible),base.archivedGames());
    }
    private void openReplica(Binding b)throws Exception{
        if(b.replica!=null||b.town==null)return;
        b.replica=PublicTownReplica.open(new File(folder,"player-"+b.alias),b.town,peer(b.own),
            (town,local,authenticated)->b.active&&town.equals(b.town)&&local.equals(peer(b.own))&&b.ownerMember!=null&&authenticated.peerId().equals(peer(b.ownerMember))&&b.members.containsKey(b.ownerMember));
        refreshGuestView(b);b.stamp=b.replica.boundHost().map(x->x.stamp()).orElse(null);
    }
    private Session memberSession(Binding b,String member){
        if(member.equals(b.own))return b.ownSession;TownNetworkPort.Member m=b.members.get(member);if(m==null||!m.active())throw new Failure(Code.NOT_AUTHORIZED);
        return b.auth.bind(member,m.name());
    }
    private void reconcileMembers(Binding b)throws Exception{
        if(!b.owner||b.authority==null)return;
        TownView start=b.authority.snapshot(b.ownSession,b.town);Set<String> actual=new HashSet<>(b.members.keySet());actual.add(b.own);b.auth.retain(actual);
        Set<UUID> known=new HashSet<>();for(MemberView member:start.members())known.add(member.peerId());
        for(TownNetworkPort.Member m:b.members.values())if(!m.memberId().equals(b.own)&&!known.contains(peer(m.memberId()))){
            // Transport membership acceptance is already verified by the core. Admit actual group peer
            // into the domain membership, not into a game seat; explicit join command still required.
            Session ms=memberSession(b,m.memberId());long epoch=b.authority.snapshot(b.ownSession,b.town).membershipEpoch();
            Invitation inv=(Invitation)b.authority.submit(b.ownSession,new Request(UUID.randomUUID(),b.town,epoch,new InviteMember(peer(m.memberId()))));
            b.authority.submit(ms,new Request(UUID.randomUUID(),b.town,0,new AcceptInvite(inv.inviteId())));
            if(b.child&&pinned(b).isPresent()){replyDiscovery(b,m.memberId());if(m.contactId()<=0)ensureRoute(b,m.memberId(),false);}
        }
        for(MemberView m:start.members())if(!m.owner()&&actual.stream().noneMatch(x->peer(x).equals(m.peerId()))){
            try{long epoch=b.authority.snapshot(b.ownSession,b.town).membershipEpoch();b.authority.submit(b.ownSession,new Request(UUID.randomUUID(),b.town,epoch,new RemoveMember(m.peerId())));}
            catch(Failure failure){if(failure.code()!=Code.PARTICIPANT_ACTIVE)throw failure;/* transport revokes access immediately; old public seat can remain until game end */}
        }
        if(b.authority.snapshot(b.ownSession,b.town).sequence()>start.sequence()){
            refreshHostView(b);
            // A new creator's private virtual authority has not been announced yet. Its initial
            // membership floor is delivered in the recipient-specific snapshot, not a burst of
            // group events that recipients cannot route before the first game announcement.
            if(!b.child||pinned(b).isPresent()||!b.cached.archivedGames().isEmpty())broadcastNew(b,start.sequence());
            if(b.child&&pinned(b).isPresent())announce(b,false);
        }
    }
    private void refreshHostView(Binding b){b.cached=b.authority.snapshot(b.ownSession,b.town);b.stamp=b.authority.stamp();}
    private void refreshChat(Binding b)throws Exception{
        List<ChatLine> lines=new ArrayList<>();for(TownNetworkPort.Inbound item:await(port.history(b.group))){
            if(!item.group()||item.localGroupId()!=b.group||item.text()==null)continue;
            if(item.text().startsWith(RemoteWire.PREFIX)){if(!port.supportsLiveGames())try{String who=item.incoming()?item.memberId():b.own;if(who!=null&&!who.isEmpty())acceptSocialArchivePacket(b,who,item.text(),"history");}catch(Exception invalid){}continue;}
            String member=item.incoming()?item.memberId():b.own;UUID id=member==null||member.isEmpty()?null:peer(member);
            lines.add(new ChatLine(item.itemId(),id,item.incoming()?item.peerName():name,item.text(),!item.incoming(),item.timestampMillis(),item.deliveryState()));
        }
        lines.sort(Comparator.comparingLong(ChatLine::itemId));b.chat=immutableList(lines);b.chatLoaded=true;
    }
    private void acceptSocialArchivePacket(Binding b,String sender,String packet,String lane)throws Exception{
        Optional<RemoteWire.Message> message=assembler.accept("social:"+lane+":"+b.group+":"+sender,packet);if(!message.isPresent())return;RemoteWire.Message m=message.get();
        if(m.kind()!=RemoteWire.Kind.NEARBY_ARCHIVE||m.town()!=null||m.stamp()!=null||!m.target().isEmpty())return;
        socialArchives.accept(b.alias,peer(sender),m.mid(),RemoteWire.completedArchive(m.body()));notifyChanged();
    }
    private void flushArchives(Binding b){
        if(port.supportsLiveGames()||!connected||!b.active||!b.archivesFlushing.compareAndSet(false,true))return;
        List<SocialArchiveStore.Entry> pending=socialArchives.pending(b.alias,peer(b.own));if(pending.isEmpty()){b.archivesFlushing.set(false);return;}
        publicUpdates.execute(()->{try{for(SocialArchiveStore.Entry e:pending){if(closed||!b.active)return;RemoteWire.Message message=new RemoteWire.Message(RemoteWire.Kind.NEARBY_ARCHIVE,e.publication(),null,null,null,RemoteWire.completedArchive(e.archive()));send(b,message,null);socialArchives.markSent(e);notifyChanged();}}
            catch(Exception unavailable){state="Game saved · archive sync pending";notifyChanged();}finally{b.archivesFlushing.set(false);}});
    }
    @Override public CompletableFuture<Void> queueCompletedArchive(UUID socialTown,ArchiveView archive){return task(()->{
        if(port.supportsLiveGames()||!port.supportsSocialChat())throw new IllegalStateException("Publish only to a social Town");
        Binding b=binding(socialTown);socialArchives.queue(b.alias,peer(b.own),archive);flushArchives(b);notifyChanged();return null;
    });}
    @Override public int pendingCompletedArchives(UUID socialTown){Binding b=binding(socialTown);return socialArchives.pending(b.alias,peer(b.own)).size();}
    private long contact(Binding b,String member){TownNetworkPort.Member m=b.members.get(member);if(m==null||!m.active()||m.contactId()<=0)throw new IllegalStateException("Private peer route not ready");return m.contactId();}
    private void send(Binding b,RemoteWire.Message msg,String direct)throws Exception{
        for(String packet:RemoteWire.packets(msg)){if(direct==null)await(port.sendGroup(b.group,packet));else await(port.sendDirect(contact(b,direct),packet));}
    }
    private RemoteWire.Message message(RemoteWire.Kind kind,Binding b,String target,byte[] payload){return new RemoteWire.Message(kind,UUID.randomUUID(),b.town,b.stamp,target,payload);}
    private void sendPublic(Binding b,RemoteWire.Message message){publicUpdates.execute(()->{try{if(!closed&&b.active)send(b,message,null);}catch(Exception failure){state="Connected · public update pending";notifyChanged();}});}
    private void discover(Binding b,boolean explicit)throws Exception{
        if(!b.active||closed)return;long now=System.nanoTime(),interval=15_000_000_000L;
        if(b.lastDiscoverNanos!=0&&now-b.lastDiscoverNanos<interval){
            if(!b.discoverTimerQueued){b.discoverTimerQueued=true;long delay=Math.max(1000L,(interval-(now-b.lastDiscoverNanos))/1_000_000L);timers.schedule(()->enqueue(()->{b.discoverTimerQueued=false;if(b.active&&connected)discover(b,false);return null;}),delay,TimeUnit.MILLISECONDS);}return;
        }
        b.lastDiscoverNanos=now;sendPublic(b,new RemoteWire.Message(RemoteWire.Kind.DISCOVER,UUID.randomUUID(),null,null,null,RemoteWire.sync(0)));
    }
    private void ensureRoute(Binding b,String member,boolean sync){
        if(!b.active||!b.members.containsKey(member)||!b.pendingRoutes.add(member))return;
        port.ensureDirect(b.group,member).whenComplete((v,e)->enqueue(()->{b.pendingRoutes.remove(member);if(e==null&&b.active){refreshMembers(b);if(sync&&b.needsSync){b.lastSyncNanos=0;requestSync(b);}notifyChanged();}return null;}));
    }
    private boolean hasPublicGame(Binding b){return b.cached!=null&&(pinned(b).isPresent()||!b.cached.archivedGames().isEmpty());}
    private void announce(Binding b,boolean force)throws Exception{
        if(!b.owner||b.authority==null||!b.active||!force&&!hasPublicGame(b))return;long now=System.nanoTime();if(!force&&b.lastAnnounceNanos!=0&&now-b.lastAnnounceNanos<30_000_000_000L)return;
        b.lastAnnounceNanos=now;sendPublic(b,message(RemoteWire.Kind.HOST,b,null,RemoteWire.hostNotice(pinned(b).orElse(null))));
        if(pinned(b).isPresent()&&b.child)for(TownNetworkPort.Member m:b.members.values())if(!m.memberId().equals(b.own)&&m.active()&&m.contactId()<=0)ensureRoute(b,m.memberId(),false);
    }
    private void replyDiscovery(Binding b,String member)throws Exception{
        if(!b.owner||b.authority==null||!b.active||!hasPublicGame(b))return;long now=System.nanoTime();Long previous=b.discoveryReplies.get(member);if(previous!=null&&now-previous<2_000_000_000L)return;b.discoveryReplies.put(member,now);
        sendPublic(b,message(RemoteWire.Kind.HOST,b,member,RemoteWire.hostNotice(pinned(b).orElse(null))));
    }
    private void receiveNotice(Binding root,TownNetworkPort.Member sender,RemoteWire.Message m)throws Exception{
        if(m.town()==null||m.stamp()==null||!m.target().isEmpty()&&!m.target().equals(root.own)||!sender.active()||sender.memberId().equals(root.own))return;
        RemoteWire.HostNotice notice=RemoteWire.hostNotice(m.body());if((notice.gameId()==null)!=(notice.stage()==null)||(notice.gameId()==null)!=(notice.title()==null))return;
        Binding b=hostSession(root,sender.memberId());if(b==null)b=child(root,sender.memberId(),m.town());
        if(b.owner||b.town!=null&&!b.town.equals(m.town())||session(root,m.town())!=null&&session(root,m.town())!=b)return;
        if(conflictingGame(b,notice.gameId()))return;
        if(b.town==null){b.town=m.town();persist();}
        AuthorityStamp old=b.stamp==null?b.noticedStamp:b.noticedStamp!=null&&b.noticedStamp.generation()>b.stamp.generation()?b.noticedStamp:b.stamp;if(old!=null&&(!old.authorityId().equals(m.stamp().authorityId())||m.stamp().generation()<old.generation()||m.stamp().generation()==old.generation()&&!m.stamp().equals(old)))return;
        boolean epochChanged=b.noticedStamp==null||!b.noticedStamp.equals(m.stamp());b.notice=notice;b.noticedStamp=m.stamp();openReplica(b);notifyChanged();
        if(b.cached==null||!m.stamp().equals(b.stamp)||!Objects.equals(pinned(b).map(GameView::gameId).orElse(null),notice.gameId())){if(epochChanged){b.lastSyncNanos=0;b.syncAttempts=0;}requestSync(b);}
    }
    /** One outstanding public catch-up per authority. Backoff avoids saturating queued SMP
     * messages when a phone is slow or the storyteller is offline. No secret role is retried. */
    private long syncDelayMillis(Binding b){return Math.min(60_000L,15_000L<<Math.min(2,Math.max(0,b.syncAttempts-1)));}
    private void scheduleSync(Binding b,long delay){if(b.syncTimerQueued||closed)return;b.syncTimerQueued=true;timers.schedule(()->enqueue(()->{b.syncTimerQueued=false;if(b.needsSync&&!closed&&connected&&b.active)requestSync(b);return null;}),Math.max(1000L,delay),TimeUnit.MILLISECONDS);}
    private void requestSync(Binding b)throws Exception{
        if(b.owner||b.ownerMember==null||!b.active)return;b.needsSync=true;long now=System.nanoTime(),delay=syncDelayMillis(b);
        if(b.lastSyncNanos!=0&&now-b.lastSyncNanos<delay*1_000_000L){scheduleSync(b,delay-(now-b.lastSyncNanos)/1_000_000L);return;}
        TownNetworkPort.Member route=b.members.get(b.ownerMember);boolean privateReady=route!=null&&route.active()&&route.contactId()>0;
        if(b.child&&!privateReady){ensureRoute(b,b.ownerMember,true);scheduleSync(b,15_000L);return;}
        b.lastSyncNanos=now;b.syncAttempts=Math.min(3,b.syncAttempts+1);long cursor=b.replica==null?0:b.replica.cursor();
        try{send(b,message(RemoteWire.Kind.SYNC,b,b.ownerMember,RemoteWire.sync(cursor)),privateReady?b.ownerMember:null);}
        finally{scheduleSync(b,syncDelayMillis(b));}
    }
    private void broadcastNew(Binding b,long before){
        refreshHostView(b);notifyChanged();try{long cursor=before;List<RemoteWire.Message> events=new ArrayList<>();while(true){CatchUp c=b.authority.catchUp(b.ownSession,b.town,cursor,64);for(EventFrame f:c.events())events.add(message(RemoteWire.Kind.EVENT,b,null,RemoteWire.event(f)));if(c.nextCursor()>=c.headSequence())break;cursor=c.nextCursor();}
            if(!events.isEmpty())publicUpdates.execute(()->{try{for(RemoteWire.Message event:events){if(closed||!b.active)return;send(b,event,null);}}catch(Exception pendingSync){state="Connected · live update pending; peers can refresh";notifyChanged();}});}
        catch(Exception pendingSync){state="Connected · live update pending; peers can refresh";}
        refreshHostView(b);notifyChanged();
    }
    private void respond(Binding b,String recipient,UUID req,Reply receipt,Code error,byte[] sealed)throws Exception{
        EventFrame update=null; // Both role-free ACK and sealed claim are compact; full event follows ordered fanout.
        RemoteWire.Message response=message(RemoteWire.Kind.REPLY,b,recipient,RemoteWire.reply(req,receipt,error,sealed,update));
        if(receipt instanceof Claimed||receipt instanceof Receipt){List<String> packets=RemoteWire.packets(response);if(packets.size()!=1)throw new IOException("Compact direct reply is oversized");await(port.sendDirect(contact(b,recipient),packets.get(0)));}
        else send(b,response,recipient);
    }

    /**
     * Incoming text from verified SimpleX metadata. For group direction groupId+memberId are trusted;
     * direct messages must correspond to a verified contact route. No JSON claimed sender.
     */
    private Void receive(TownNetworkPort.Inbound in)throws Exception{
        if(in==null||!in.incoming()||in.text()==null)return null;
        if(!port.supportsLiveGames()&&in.text().startsWith(RemoteWire.PREFIX)){
            if(in.group()){Binding b=groups.get(in.localGroupId());if(b!=null&&b.active){refreshMembers(b);TownNetworkPort.Member sender=b.members.get(in.memberId());if(sender!=null&&sender.active())acceptSocialArchivePacket(b,sender.memberId(),in.text(),"live");}}return null;
        }
        if(!in.text().startsWith(RemoteWire.PREFIX)){if(in.group()){Binding b=groups.get(in.localGroupId());if(b!=null){refreshChat(b);notifyChanged();}}return null;}
        if(in.group()){
            Binding b=groups.get(in.localGroupId());if(b==null||!b.active)return null;if(b.owner||!b.members.containsKey(in.memberId()))refreshMembers(b);
            TownNetworkPort.Member sender=b.members.get(in.memberId());if(sender==null||!sender.active())return null;
            Optional<RemoteWire.Message> msg=assembler.accept("group:"+b.group+":"+sender.memberId(),in.text());if(msg.isPresent()){
                RemoteWire.Message m=msg.get();if(m.kind()==RemoteWire.Kind.DISCOVER&&m.town()==null&&m.target().isEmpty()){for(Binding a:sessions(b))if(a.owner)replyDiscovery(a,sender.memberId());return null;}
                if(m.kind()==RemoteWire.Kind.HOST){if(!m.target().isEmpty()&&!m.target().equals(b.own))return null;refreshMembers(b);TownNetworkPort.Member verified=b.members.get(sender.memberId());if(verified!=null)receiveNotice(b,verified,m);return null;}
                Binding a=session(b,m.town());if(a!=null)dispatch(a,sender,m,false);
            }
        }else{
            if(in.localContactId()<=0)return null;
            // A direct contact can be shared by multiple groups; assemble by trusted contact, then
            // select exactly one group using recipient member id plus bound Town id and live roster.
            Optional<RemoteWire.Message> msg=assembler.accept("direct:"+in.localContactId(),in.text());if(!msg.isPresent())return null;
            RemoteWire.Message m=msg.get();List<Binding> candidates=new ArrayList<>();
            for(Binding b:bindings.values())if(b.active&&b.own.equals(m.target())&&(m.town()==null?!b.child:b.town==null?!b.child:m.town().equals(b.town))){
                if(b.owner||b.members.values().stream().noneMatch(x->x.contactId()==in.localContactId()&&x.active()))refreshMembers(b);if(b.members.values().stream().anyMatch(x->x.contactId()==in.localContactId()&&x.active()&&(b.owner||x.memberId().equals(b.ownerMember))))candidates.add(b);
            }
            if(candidates.size()!=1)return null;Binding b=candidates.get(0);
            List<TownNetworkPort.Member> senders=new ArrayList<>();for(TownNetworkPort.Member x:b.members.values())if(x.contactId()==in.localContactId()&&x.active())senders.add(x);
            if(senders.size()!=1)return null;dispatch(b,senders.get(0),m,true);
        }return null;
    }
    private boolean validHostView(Binding b,TownView view){UUID host=peer(b.ownerMember);return view.members().stream().anyMatch(x->x.owner()&&x.peerId().equals(host))&&view.pinnedGame().map(g->g.storytellerId().equals(host)).orElse(true)&&view.archivedGames().stream().allMatch(g->g.storytellerId().equals(host));}
    private boolean validHostEvent(Binding b,EventFrame frame){UUID host=peer(b.ownerMember);DurableEvent e=frame.payload();if(e instanceof GameChanged x)return x.game().storytellerId().equals(host);if(e instanceof GameArchived x)return x.archive().storytellerId().equals(host);if(e instanceof GameCancelled x)return x.storytellerId().equals(host);return true;}
    private void dispatch(Binding b,TownNetworkPort.Member sender,RemoteWire.Message m,boolean direct)throws Exception{
        if(!m.target().isEmpty()&&!b.own.equals(m.target()))return;
        if(b.town!=null&&m.town()!=null&&!b.town.equals(m.town()))return;
        if(b.owner){
            if(b.authority==null)return;reconcileMembers(b);Session s=memberSession(b,sender.memberId());
            if(m.kind()==RemoteWire.Kind.SYNC){
                if(m.town()!=null&&!b.town.equals(m.town()))return;long cursor=RemoteWire.sync(m.body());TownView view=b.authority.snapshot(s,b.town);
                if(cursor<0||cursor>view.sequence())cursor=0;
                int page=8;byte[] bytes=null;while(page>=1){CatchUp c=b.authority.catchUp(s,b.town,cursor,page);try{bytes=RemoteWire.snapshot(view,c);break;}catch(IOException oversized){page/=2;}}if(bytes==null)throw new IOException("Public sync exceeds beta bound");
                send(b,message(RemoteWire.Kind.SNAPSHOT,b,sender.memberId(),bytes),sender.memberId());return;
            }
            if(!direct||!b.town.equals(m.town()))return;
            if(m.kind()==RemoteWire.Kind.COMMAND){
                Request r=RemoteWire.command(m.body());if(!b.town.equals(r.townId()))return;long before=b.authority.snapshot(b.ownSession,b.town).sequence();
                try{Reply reply=b.authority.submitStamped(s,m.stamp(),r);try{respond(b,sender.memberId(),r.requestId(),reply,null,null);}finally{broadcastNew(b,before);}}
                catch(Failure f){respond(b,sender.memberId(),r.requestId(),null,f.code(),null);}return;
            }
            if(m.kind()==RemoteWire.Kind.CLAIM){
                RemoteWire.Claim claim=RemoteWire.claim(m.body());ClaimRequest r=claim.request();if(!b.town.equals(r.townId()))return;
                PublicKey key;try{
                    if(!crypto)throw new IOException("Provider unavailable");
                    key=RoleSeal.validateRecipient(claim.recipientKey());
                    PrivateGrim grim=b.authority.storytellerSnapshot(b.ownSession,b.town,r.gameId());for(RoleSpec shown:grim.shownBag())if(!RoleSeal.supportedRole(shown))throw new IOException("Role not sealable");
                }catch(Exception unavailable){respond(b,sender.memberId(),r.requestId(),null,Code.INVALID_INPUT,null);return;}
                long before=b.authority.snapshot(b.ownSession,b.town).sequence();
                try{
                    ClaimOutcome result=b.authority.claimStamped(s,m.stamp(),r);byte[] sealed=null;
                    if(result.reveal().isPresent())try{
                        sealed=RoleSeal.seal(key,result.reveal().get(),context(b,r,sender.memberId(),m.stamp()));
                    }catch(Exception deliveryFailure){result.reveal().get().close();/* commit remains consumed; do not reissue */}
                    try{respond(b,sender.memberId(),r.requestId(),result.receipt(),null,sealed);}finally{broadcastNew(b,before);}
                }catch(Failure f){respond(b,sender.memberId(),r.requestId(),null,f.code(),null);}return;
            }
            return;
        }
        // Guest accepts authority messages only from verified active owner, never a body-provided identity.
        if(!sender.memberId().equals(b.ownerMember)||m.town()==null||m.stamp()==null)return;
        AuthorityStamp announced=b.noticedStamp;if(announced!=null&&(!announced.authorityId().equals(m.stamp().authorityId())||m.stamp().generation()<announced.generation()||m.stamp().generation()==announced.generation()&&!announced.equals(m.stamp())))return;
        if(m.kind()==RemoteWire.Kind.SNAPSHOT&&direct){
            RemoteWire.Snapshot snapshot=RemoteWire.snapshot(m.body());if(!m.town().equals(snapshot.view().townId())||!validHostView(b,snapshot.view())||snapshot.events().stream().anyMatch(f->!validHostEvent(b,f))||snapshot.view().pinnedGame().map(g->conflictingGame(b,g.gameId())).orElse(false)||snapshot.view().archivedGames().stream().anyMatch(g->conflictingGame(b,g.gameId())))return;
            if(b.town==null){b.town=m.town();persist();}openReplica(b);
            PublicTownReplica.AuthenticatedHost host=new PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),m.stamp());
            if(b.stamp!=null&&!b.stamp.equals(m.stamp())){b.localClaim=null;b.localMembership=null;}b.replica.bind(host,snapshot.view(),snapshot.floor());b.stamp=m.stamp();
            for(EventFrame f:snapshot.events())b.replica.ingest(host,f);
            refreshGuestView(b);reconcilePendingMembership(b);b.needsSync=b.replica.cursor()<snapshot.head();b.syncAttempts=0;b.lastSyncNanos=0;notifyChanged();if(b.needsSync)requestSync(b);return;
        }
        if(m.kind()==RemoteWire.Kind.EVENT&&!direct){
            if(b.replica==null||!m.stamp().equals(b.stamp)){requestSync(b);return;}
            try{
                EventFrame frame=RemoteWire.event(m.body());if(frame.sequence()<b.replica.earliestVisibleSequence())return;if(!validHostEvent(b,frame)||frame.payload() instanceof GameChanged change&&conflictingGame(b,change.game().gameId()))return;PublicTownReplica.Ingest result=b.replica.ingest(new PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),m.stamp()),frame);
                refreshGuestView(b);reconcilePendingMembership(b);notifyChanged();if(result==PublicTownReplica.Ingest.BUFFERED_GAP)requestSync(b);
            }catch(Failure invalid){requestSync(b);}return;
        }
        if(m.kind()==RemoteWire.Kind.REPLY&&direct){
            if(!m.stamp().equals(b.stamp)){requestSync(b);return;}
            RemoteWire.Response response=RemoteWire.reply(m.body());Pending p=pending.get(response.request());
            if(p==null||p.binding!=b||!pending.remove(response.request(),p))return;
            try{
                if(response.error()!=null){Receipt confirmed=p.command==null?null:confirmedMembership(b,p.command,p.beforeSequence+1,p.expectedEpoch,p.sentStamp);if(confirmed!=null)complete(p.future,confirmed);else p.future.completeExceptionally(new Failure(response.error()));return;}
                if(response.update()!=null&&b.replica!=null&&validHostEvent(b,response.update())){
                    try{PublicTownReplica.Ingest ingested=b.replica.ingest(new PublicTownReplica.AuthenticatedHost(peer(sender.memberId()),m.stamp()),response.update());refreshGuestView(b);
                        if(ingested==PublicTownReplica.Ingest.BUFFERED_GAP)enqueue(()->{requestSync(b);return null;});}
                    catch(Failure invalid){enqueue(()->{requestSync(b);return null;});}
                }
                if(p.claim==null){if(!(response.receipt() instanceof Receipt)||p.command==null)throw new IOException("Unexpected command reply");Receipt receipt=(Receipt)response.receipt();if(!Objects.equals(receipt.gameId(),commandGame(p.command))||receipt.membershipEpoch()!=p.expectedEpoch||receipt.sequence()<p.beforeSequence||!Objects.equals(p.sentStamp,m.stamp()))throw new IOException("Membership receipt mismatch");b.localMembership=new MembershipOverlay(receipt,p.command instanceof JoinGame,m.stamp());refreshGuestView(b);complete(p.future,receipt);
                    timers.schedule(()->enqueue(()->{if(b.localMembership!=null&&b.active&&!closed)requestSync(b);return null;}),3,TimeUnit.SECONDS);
                }
                else{
                    if(!(response.receipt() instanceof Claimed))throw new IOException("Unexpected claim receipt");
                    Claimed claim=(Claimed)response.receipt();if(!claim.gameId().equals(p.claim.gameId())||!claim.tokenId().equals(p.claim.tokenId()))throw new IOException("Claim receipt mismatch");
                    b.localClaim=claim;refreshGuestView(b);
                    // If the full public event is lost, request durable catch-up after the
                    // role window, never contend with the private reveal lane.
                    timers.schedule(()->enqueue(()->{if(b.localClaim==claim&&b.active&&!closed)requestSync(b);return null;}),8,TimeUnit.SECONDS);
                    EphemeralReveal reveal=null;
                    if(response.sealed()!=null&&p.key!=null&&p.key.remainingMillis()>0&&p.revealGeneration==revealGeneration.get()){
                        GameView g=b.cached==null?null:b.cached.pinnedGame().orElse(null);
                        if(g!=null&&g.gameId().equals(p.claim.gameId()))try{reveal=p.key.open(response.sealed(),context(b,p.claim,b.own,m.stamp()),g.script());}catch(Exception expired){/* ST physically re-shows */}
                    }
                    if(reveal!=null){synchronized(this){if(p.revealGeneration!=revealGeneration.get()){reveal.close();reveal=null;}else{clearActiveReveal();activeReveal=reveal;}}}
                    complete(p.future,new ClaimOutcome(claim,Optional.ofNullable(reveal)));
                }
            }catch(Exception error){p.future.completeExceptionally(error);}finally{p.clear();notifyChanged();}return;
        }
    }
    @SuppressWarnings("unchecked") private static <T>void complete(CompletableFuture<?> result,T value){((CompletableFuture<T>)result).complete(value);}
    private static RoleSeal.Context context(Binding b,ClaimRequest request,String recipient,AuthorityStamp stamp){return new RoleSeal.Context(b.town,request.gameId(),request.tokenId(),request.requestId(),stamp,recipient);}

    @Override public UUID peerId(){for(Binding b:bindings.values())if(b.active)return peer(b.own);return idlePeer;}
    @Override public UUID peerId(UUID town){return peer(binding(town).own);}
    @Override public String displayName(){return name;}
    @Override public boolean isRemote(){return true;}
    @Override public String status(){return state;}
    @Override public boolean isSynchronized(UUID town){Binding root=binding(town),b=selected(root);return port.supportsLiveGames()?b.active&&b.cached!=null:root.active&&!root.members.isEmpty();}
    @Override public boolean canInvite(UUID town){Binding b=binding(town);return b.active&&b.owner;}
    @Override public boolean isGameSynchronized(UUID town,UUID game){try{Binding b=forGame(binding(town),game);return b.active&&pinned(b).isPresent()&&(b.owner||b.stamp!=null&&(b.noticedStamp==null||b.noticedStamp.equals(b.stamp)));}catch(Failure e){return false;}}
    @Override public boolean canCreateGame(UUID town){Binding root=binding(town),host=hostSession(root,root.own);return port.supportsLiveGames()&&root.active&&(host==null||!pinned(host).isPresent());}
    @Override public boolean canHost(UUID town){Binding b=selected(binding(town));return port.supportsLiveGames()&&b.active&&b.owner&&b.authority!=null;}
    @Override public boolean canHost(UUID town,UUID game){try{Binding b=forGame(binding(town),game);return port.supportsLiveGames()&&b.active&&b.owner&&b.authority!=null;}catch(Failure e){return false;}}
    @Override public Optional<GameView> game(UUID town,UUID game){if(!port.supportsLiveGames())return Optional.empty();try{return pinned(forGame(binding(town),game));}catch(Failure e){return Optional.empty();}}
    @Override public List<GameSummary> liveGames(UUID town){if(!port.supportsLiveGames())return Collections.emptyList();Binding root=binding(town);List<GameSummary> list=new ArrayList<>();for(Binding b:sessions(root)){if(!b.active)continue;GameView g=pinned(b).orElse(null);if(g==null)continue;TownNetworkPort.Member m=b.members.get(b.ownerMember);list.add(new GameSummary(g.gameId(),g.title(),b.owner?name:m==null?"Storyteller":m.name(),g.stage(),b.owner));}list.sort(Comparator.comparing(GameSummary::title).thenComparing(g->g.gameId().toString()));return immutableList(list);}
    @Override public void selectGame(UUID town,UUID game){if(!port.supportsLiveGames())throw new IllegalStateException("Games are nearby only");Binding root=binding(town),b=forGame(root,game);root.selected=b.alias;clearVolatileReveal();enqueue(()->{persist();if(!b.owner&&(b.cached==null||b.noticedStamp!=null&&!b.noticedStamp.equals(b.stamp)))requestSync(b);notifyChanged();return null;});notifyChanged();}
    private boolean digital(Binding b){if(!port.supportsLiveGames()||!crypto||!b.active||b.cached==null||!b.owner&&b.noticedStamp!=null&&!b.noticedStamp.equals(b.stamp))return false;
        if(!b.owner)return b.members.containsKey(b.ownerMember)&&b.members.get(b.ownerMember).active()&&b.members.get(b.ownerMember).contactId()>0;
        GameView g=b.cached.pinnedGame().orElse(null);if(g==null)return false;for(SeatView seat:g.seats()){boolean routed=false;for(TownNetworkPort.Member m:b.members.values())if(peer(m.memberId()).equals(seat.peerId())&&m.active()&&m.contactId()>0){routed=true;break;}if(!routed)return false;}return true;}
    @Override public boolean digitalRevealAvailable(UUID town){return digital(selected(binding(town)));}
    @Override public boolean digitalRevealAvailable(UUID town,UUID game){try{return digital(forGame(binding(town),game));}catch(Failure e){return false;}}
    @Override public List<TownSummary> listTowns(){List<TownSummary> result=new ArrayList<>();for(Binding b:groups.values()){TownView v=selected(b).cached;result.add(new TownSummary(b.alias,b.name,v==null?0:v.membershipEpoch(),v==null?0:v.sequence()));}result.sort(Comparator.comparing(TownSummary::name));return immutableList(result);}
    @Override public TownView snapshot(UUID town){
        Binding root=binding(town),b=selected(root);TownView cache=b.cached;List<ArchiveView> archives=new ArrayList<>();Set<UUID> seen=new HashSet<>();for(Binding a:sessions(root))if(a.cached!=null)for(ArchiveView archive:a.cached.archivedGames())if(seen.add(archive.gameId()))archives.add(archive);for(ArchiveView a:socialArchives.archives(root.alias))if(seen.add(a.gameId()))archives.add(a);
        // Group member list reflects actual transport owner; selected session's ST is separate.
        List<MemberView> members=new ArrayList<>();for(TownNetworkPort.Member m:root.members.values())members.add(new MemberView(peer(m.memberId()),m.name(),m.owner()));
        if(root.owner&&members.stream().noneMatch(m->m.peerId().equals(peer(root.own))))members.add(new MemberView(peer(root.own),name,true));
        if(cache!=null)return new TownView(cache.townId(),root.name,cache.membershipEpoch(),cache.sequence(),members,port.supportsLiveGames()?cache.pinnedGame():Optional.empty(),archives);
        return new TownView(root.alias,root.name,0,0,members,Optional.empty(),archives);
    }
    @Override public CatchUp catchUp(UUID town,long after,int limit){
        Binding b=selected(binding(town));
        if(b.owner&&b.authority!=null)return b.authority.catchUp(b.ownSession,b.town,after,limit);
        PublicTownReplica replica=b.replica;if(replica==null)return new CatchUp(1,after,after,0,Collections.emptyList());
        List<EventFrame> all=replica.history(),page=new ArrayList<>();for(EventFrame f:all)if(f.sequence()>after&&page.size()<limit)page.add(f);
        long floor=all.isEmpty()?1:all.get(0).sequence(),next=page.isEmpty()?after:page.get(page.size()-1).sequence();return new CatchUp(floor,next,replica.cursor(),b.cached==null?0:b.cached.membershipEpoch(),page);
    }
    @Override public PrivateGrim storytellerSnapshot(UUID town,UUID game){if(!port.supportsLiveGames())throw new Failure(Code.NOT_AUTHORIZED);Binding b=forGame(binding(town),game);if(!b.owner||b.authority==null)throw new Failure(Code.NOT_AUTHORIZED);return b.authority.storytellerSnapshot(b.ownSession,b.town,game);}
    @Override public List<ChatLine> chatHistory(UUID town){return binding(town).chat;}
    @Override public CompletableFuture<TownCreated> createTownAsync(String title){return task(()->{
        requireOnline();TownNetworkPort.Group group=await(port.createTown(title));if(!group.owner())throw new IOException("Core did not return owner");
        Binding b=observe(group);refreshMembers(b);if(port.supportsLiveGames()){openAuthority(b,true);reconcileMembers(b);}refreshChat(b);notifyChanged();return new TownCreated(b.alias,b.cached==null?0:b.cached.sequence(),b.cached==null?0:b.cached.membershipEpoch());
    });}
    @Override public CompletableFuture<String> inviteAsync(UUID town){return task(()->{requireOnline();Binding b=binding(town);if(!b.owner)throw new Failure(Code.NOT_AUTHORIZED);return port.createJoinInvite(b.group).get(110,TimeUnit.SECONDS);});}
    @Override public CompletableFuture<Void> joinInviteAsync(String link){return task(()->{requireOnline();port.joinInvite(link).get(110,TimeUnit.SECONDS);refreshGroups(true);return null;});}
    @Override public CompletableFuture<Void> sendChatAsync(UUID town,String text){return sendChatTrackedAsync(town,text).thenApply(v->null);}
    @Override public CompletableFuture<Long> sendChatTrackedAsync(UUID town,String text){return task(()->{
        requireOnline();if(!port.supportsSocialChat())throw new IllegalStateException("Use the social Town chat");Binding b=binding(town);if(!b.active)throw new Failure(Code.NOT_AUTHORIZED);if(text==null||text.trim().isEmpty()||text.startsWith(RemoteWire.PREFIX)||text.getBytes(StandardCharsets.UTF_8).length>3000)throw new Failure(Code.INVALID_INPUT);
        long id=await(port.sendGroupTracked(b.group,text));try{refreshChat(b);}catch(Exception stale){/* accepted by core; later refresh will reconcile */}notifyChanged();return id;
    });}
    @Override public CompletableFuture<Reply> submitAsync(UUID town,Command command){
        if(command instanceof SendChat)return sendChatAsync(town,((SendChat)command).text()).thenApply(v->new Receipt(0,0,null,0)); // transport ack only, not authority event
        if(!port.supportsLiveGames()){CompletableFuture<Reply> denied=new CompletableFuture<>();denied.completeExceptionally(new IllegalStateException("Live games are nearby only"));return denied;}
        CompletableFuture<Reply> result=new CompletableFuture<>();
        task(()->{requireOnline();Binding root=binding(town);if(!root.active)throw new Failure(Code.NOT_AUTHORIZED);refreshMembers(root);Binding b;
            if(command instanceof CreateGame){b=hostSession(root,root.own);if(b==null)b=child(root,root.own,null);openAuthority(b,true);reconcileMembers(b);if(pinned(b).isPresent())throw new Failure(Code.INVALID_INPUT);}
            else b=forGame(root,commandGame(command));
            if(b.cached==null||!b.owner&&b.noticedStamp!=null&&!b.noticedStamp.equals(b.stamp))throw new IllegalStateException("Waiting for Storyteller sync");
            if(b.owner){reconcileMembers(b);long before=b.authority.snapshot(b.ownSession,b.town).sequence();Reply reply=b.authority.submit(b.ownSession,new Request(UUID.randomUUID(),b.town,b.cached.membershipEpoch(),command));if(command instanceof CreateGame){root.selected=b.alias;persist();refreshHostView(b);announce(b,true);}broadcastNew(b,before);if(command instanceof FinishGame||command instanceof CancelGame)announce(b,true);result.complete(reply);}
            else{
                if(!(command instanceof JoinGame)&&!(command instanceof LeaveGame))throw new Failure(Code.NOT_AUTHORIZED);
                if(!b.members.containsKey(b.ownerMember)||b.members.get(b.ownerMember).contactId()<=0){await(port.ensureDirect(b.group,b.ownerMember));refreshMembers(b);}
                Receipt already=confirmedMembership(b,command,0,b.cached.membershipEpoch(),b.stamp);if(already!=null){result.complete(already);return null;}
                if(b.localMembership!=null&&Objects.equals(b.localMembership.receipt().gameId(),commandGame(command))&&b.localMembership.joined()==(command instanceof JoinGame)&&Objects.equals(b.localMembership.stamp(),b.stamp)){result.complete(b.localMembership.receipt());return null;}
                for(Pending previous:pending.values())if(previous.binding==b&&command.equals(previous.command)&&Objects.equals(previous.sentStamp,b.stamp)){previous.future.whenComplete((v,e)->{if(e!=null)result.completeExceptionally(e);else result.complete((Reply)v);});return null;}
                UUID req=UUID.randomUUID();Request r=new Request(req,b.town,b.cached.membershipEpoch(),command);Pending p=new Pending(b,req,result,null,null,0,command);pending.put(req,p);
                timers.schedule(()->timeout(p,40_000),40,TimeUnit.SECONDS);
                try{send(b,message(RemoteWire.Kind.COMMAND,b,b.ownerMember,RemoteWire.command(r)),b.ownerMember);}
                catch(Exception e){pending.remove(req,p);p.future.completeExceptionally(e);}
            }return null;
        }).exceptionally(e->{result.completeExceptionally(e);return null;});return result;
    }
    @Override public synchronized boolean isVolatileRevealPrepared(){return !closed&&connected&&crypto&&prepared!=null;}
    @Override public synchronized void prepareVolatileReveal(){
        if(closed||!connected||!crypto||prepared!=null||preparing==revealGeneration.get())return;long generation=revealGeneration.get();preparing=generation;
        revealKeys.execute(()->{RoleSeal.Prepared made=null;boolean ready=false;try{made=RoleSeal.prepare();synchronized(this){if(!closed&&generation==revealGeneration.get()&&prepared==null){prepared=made;made=null;ready=true;}}}catch(Exception ignored){}finally{if(made!=null)made.close();synchronized(this){if(preparing==generation)preparing=-1;}if(ready)notifyChanged();}});
    }
    @Override public CompletableFuture<ClaimOutcome> claimAsync(UUID town,UUID game,UUID token){
        if(!port.supportsLiveGames()){CompletableFuture<ClaimOutcome> denied=new CompletableFuture<>();denied.completeExceptionally(new IllegalStateException("Live games are nearby only"));return denied;}
        long tap=System.nanoTime();final RoleSeal.Prepared warm;final long generation;synchronized(this){warm=prepared;prepared=null;clearVolatileReveal();generation=revealGeneration.get();inflightWarm=warm;}CompletableFuture<ClaimOutcome> result=new CompletableFuture<>();
        task(0,()->{requireOnline();Binding b=forGame(binding(town),game);if(!digital(b))throw new IllegalStateException("Private digital reveal unavailable; ask Storyteller");
            if(generation!=revealGeneration.get())throw new IllegalStateException("Reveal cancelled");RoleSeal.Recipient key=warm==null?RoleSeal.begin(tap):warm.activate(tap);if(generation!=revealGeneration.get()){key.close();throw new IllegalStateException("Reveal cancelled");}UUID req=UUID.randomUUID();ClaimRequest claim=new ClaimRequest(req,b.town,b.cached.membershipEpoch(),game,token);
            Pending p=new Pending(b,req,result,claim,key,generation);synchronized(this){if(generation!=revealGeneration.get()){key.close();throw new IllegalStateException("Reveal cancelled");}pending.put(req,p);}long remaining=key.remainingMillis();
            if(remaining<=0){timeout(p,0);return null;}timers.schedule(()->timeout(p,0),remaining,TimeUnit.MILLISECONDS);
            try{
                List<String> packets=RemoteWire.packets(message(RemoteWire.Kind.CLAIM,b,b.ownerMember,RemoteWire.claim(claim,key.publicKey())));long target=contact(b,b.ownerMember);
                if(packets.size()!=1)throw new IOException("Claim unexpectedly multi-packet");
                CompletableFuture<Void> sent;synchronized(this){if(generation!=revealGeneration.get()||key.remainingMillis()==0)throw new IllegalStateException("Reveal cancelled");sent=port.sendDirect(target,packets.get(0));}await(sent);
            }
            catch(Exception e){if(pending.remove(req,p)){p.clear();p.future.completeExceptionally(e);}}return null;
        }).exceptionally(e->{result.completeExceptionally(e);return null;}).whenComplete((v,e)->{if(warm!=null)warm.close();synchronized(this){if(inflightWarm==warm)inflightWarm=null;}});return result;
    }
    private void timeout(Pending p,long ignored){if(pending.remove(p.request,p)){p.clear();p.future.completeExceptionally(new TimeoutException(p.claim==null?"Storyteller not responding; refresh":"Reveal window closed. If slot was chosen, ask Storyteller."));}}
    private synchronized void clearActiveReveal(){if(activeReveal!=null){activeReveal.close();activeReveal=null;}}
    @Override public synchronized void clearVolatileReveal(){revealGeneration.incrementAndGet();if(prepared!=null){prepared.close();prepared=null;}if(inflightWarm!=null){inflightWarm.close();inflightWarm=null;}clearActiveReveal();for(Pending p:pending.values())if(p.claim!=null&&pending.remove(p.request,p)){p.clear();p.future.completeExceptionally(new IllegalStateException("Reveal hidden; ask Storyteller if issued"));}}
    @Override public void close()throws IOException{
        if(closed)return;closed=true;clearVolatileReveal();for(Pending p:pending.values()){p.clear();p.future.completeExceptionally(new IllegalStateException("Towns closed"));}pending.clear();worker.shutdownNow();timers.shutdownNow();publicUpdates.shutdownNow();revealKeys.shutdownNow();
        for(Binding b:bindings.values()){if(b.authority!=null)b.authority.close();if(b.replica!=null)b.replica.close();}port.close();lease.close();
    }
}
