package com.nocturne.towns;

import java.io.*;



import java.security.SecureRandom;
import java.util.*;
import java.util.function.Supplier;
import static com.nocturne.towns.TownProtocol.*;

/**
 * In-memory serialized authority for the prototype. Synchronized critical sections make allocation
 * atomic for competing local callers. Production needs persistence, crash-atomic transactions,
 * authenticated E2EE transport and an elected/available ST authority; none are implemented here.
 */
public final class TownAuthority implements TownTransport {
    private final AuthVerifier auth;
    private final SecureRandom randomness=new SecureRandom();
    private final Map<UUID,Town> towns=new LinkedHashMap<>();
    private final Map<Key,Replay> createReplays=new HashMap<>();

    private record Key(UUID peer, UUID request) {}
    private record Replay(String digest, Reply reply, Code error) {}
    private record Member(Peer peer, long joinedAt) {}
    private record Invite(UUID intendedPeer) {}
    private record StoredArchive(long sequence, ArchiveView archive) {}
    private record Assignment(UUID token,RoleSpec initial,RoleSpec role,RoleSpec shown) {}
    private static final class Seat {
        final UUID peer; boolean alive=true, deadVoteAvailable=false;String nameOverride=null;
        Seat(UUID peer){this.peer=peer;}
    }
    private static final class Game {
        final UUID id, storyteller; final String title; final ScriptRef script;
        Stage stage=Stage.JOINING; long revision=1; int lockedCount=0, cycle=0; Phase phase=null;
        final List<Seat> seats=new ArrayList<>();
        Distribution standard;
        List<RoleSpec> bag=Collections.emptyList(),shownBag=Collections.emptyList();
        String adjustmentReason="";
        final List<UUID> slotOrder=new ArrayList<>();
        final LinkedHashMap<UUID,RoleSpec> available=new LinkedHashMap<>(),shownAvailable=new LinkedHashMap<>();
        final Map<UUID,TravellerInfo> travellers=new LinkedHashMap<>();
        final Map<UUID,Assignment> assigned=new HashMap<>(); // claimed & issued once, together
        Game(UUID storyteller,String title,ScriptRef script){this(UUID.randomUUID(),storyteller,title,script);}
        Game(UUID id,UUID storyteller,String title,ScriptRef script){this.id=id;this.storyteller=storyteller;this.title=title;this.script=script;}
    }
    private static final class Town {
        final UUID id, owner; final String name;
        long epoch=1, seq=0;
        final Map<UUID,Member> members=new LinkedHashMap<>();
        final Map<UUID,Invite> invites=new HashMap<>();
        final Map<Key,Replay> replay=new HashMap<>();
        final List<EventFrame> events=new ArrayList<>();
        final List<StoredArchive> archives=new ArrayList<>();
        Game game;
        Town(Peer owner,String name){this(UUID.randomUUID(),owner.id(),name);members.put(owner.id(),new Member(owner,1));}
        Town(UUID id,UUID owner,String name){this.id=id;this.owner=owner;this.name=name;}
    }

    public TownAuthority(AuthVerifier auth) { this.auth=Objects.requireNonNull(auth); }
    private static void check(boolean cond,Code err){if(!cond)throw new Failure(err);}
    private static String text(String value,int max){
        String s=value==null?"":value.trim();check(!s.isEmpty()&&s.length()<=max,Code.INVALID_INPUT);return s;
    }
    private static void requestId(UUID id){check(id!=null,Code.INVALID_INPUT);}
    private Town townFor(UUID id,UUID actor){
        Town t=towns.get(id);check(t!=null&&t.members.containsKey(actor),Code.NOT_AUTHORIZED);return t;
    }
    private static void epoch(Town t,long expected){check(expected==t.epoch,Code.STALE_MEMBERSHIP);}
    private static Game active(Town t,UUID id){
        check(t.game!=null&&t.game.id.equals(id),Code.STALE_GAME);return t.game;
    }
    private static Game storyteller(Town t,UUID actor,UUID id,long revision){
        Game g=active(t,id);check(g.storyteller.equals(actor),Code.NOT_AUTHORIZED);
        check(g.revision==revision,Code.STALE_REVISION);return g;
    }
    private static void stage(Game g,Stage required){check(g.stage==required,Code.WRONG_STAGE);}
    private static Seat seat(Game g,UUID peer){
        return g.seats.stream().filter(s->s.peer.equals(peer)).findFirst().orElseThrow(()->new Failure(Code.NOT_PLAYER));
    }
    private static MemberView memberView(Town t,Member m){return new MemberView(m.peer.id(),m.peer.displayName(),m.peer.id().equals(t.owner));}
    private static List<SeatView> seats(Town t,Game g){
        List<SeatView> out=new ArrayList<>();
        for(Seat s:g.seats)out.add(new SeatView(s.peer,s.nameOverride==null?t.members.get(s.peer).peer.displayName():s.nameOverride,s.alive,s.deadVoteAvailable,(g.assigned.containsKey(s.peer)||g.travellers.containsKey(s.peer))));
        return immutableList(out);
    }
    private static GameView gameView(Town t,Game g){
        return new GameView(g.id,g.storyteller,g.title,g.script,g.stage,g.lockedCount,g.revision,
                g.phase,g.cycle,seats(t,g),new ArrayList<>(g.available.keySet()),slotViews(g));
    }
    private static List<SlotView> slotViews(Game g){List<SlotView> result=new ArrayList<>();for(int k=0;k<g.slotOrder.size();k++){UUID token=g.slotOrder.get(k);result.add(new SlotView(k+1,token,!g.available.containsKey(token)));}return result;}
    private static ScriptRef validateScript(ScriptRef source){
        check(source!=null&&source.kind()!=null&&source.roster().size()<=120,Code.INVALID_INPUT);Set<String> ids=new HashSet<>();List<PublicCharacter> roster=new ArrayList<>();
        for(PublicCharacter c:source.roster()){check(c!=null,Code.INVALID_INPUT);String id=text(c.id(),120);check(ids.add(id),Code.INVALID_INPUT);
            String name=text(c.name(),160),team=text(c.team(),40).toLowerCase(Locale.ROOT);check(Arrays.asList("townsfolk","outsider","minion","demon","traveller","fabled","loric").contains(team),Code.INVALID_INPUT);
            String ability=c.ability()==null?"":c.ability().trim();check(ability.length()<=2000,Code.INVALID_INPUT);roster.add(new PublicCharacter(id,name,team,ability));}
        return new ScriptRef(text(source.id(),120),text(source.title(),160),source.kind(),roster);
    }
    private static EventFrame append(Town t,DurableEvent payload){
        EventFrame e=new EventFrame(t.id,++t.seq,t.epoch,payload);t.events.add(e);return e;
    }
    private static Receipt townReceipt(Town t){return new Receipt(t.seq,t.epoch,null,0);}
    private static Receipt changed(Town t,Game g,Change kind){
        g.revision++;append(t,new GameChanged(kind,gameView(t,g)));return new Receipt(t.seq,t.epoch,g.id,g.revision);
    }
    private static Replay existing(Map<Key,Replay> cache,Key key,String digest){
        Replay old=cache.get(key);
        if(old!=null){check(old.digest.equals(digest),Code.REQUEST_CONFLICT);if(old.error!=null)throw new Failure(old.error);}
        return old;
    }
    private static Reply dedup(Map<Key,Replay> cache,Key key,String digest,Supplier<Reply> operation){
        Replay old=existing(cache,key,digest);if(old!=null)return old.reply;
        try { Reply reply=operation.get();cache.put(key,new Replay(digest,reply,null));return reply; }
        catch(Failure failure){cache.put(key,new Replay(digest,null,failure.code()));throw failure;}
    }

    @Override public synchronized Reply submit(Session session,Request request){
        Peer peer=auth.require(session);check(request!=null&&request.command()!=null,Code.INVALID_INPUT);requestId(request.requestId());
        UUID actor=peer.id();Command cmd=request.command();Key key=new Key(actor,request.requestId());
        String digest=fingerprint(request);
        if(cmd instanceof CreateTown create){
            check(request.townId()==null&&request.membershipEpoch()==0,Code.INVALID_INPUT);
            return dedup(createReplays,key,digest,()->{
                Town t=new Town(peer,text(create.name(),80));towns.put(t.id,t);
                append(t,new TownOpened(t.name,memberView(t,t.members.get(actor))));
                return new TownCreated(t.id,t.seq,t.epoch);
            });
        }
        if(cmd instanceof AcceptInvite accept){
            Town t=towns.get(request.townId());
            check(t!=null&&request.membershipEpoch()==0,Code.NOT_AUTHORIZED);
            Replay old=existing(t.replay,key,digest);
            if(old!=null){check(t.members.containsKey(actor),Code.NOT_AUTHORIZED);return old.reply;}
            // Avoid non-members probing town caches except via a valid, addressed invitation.
            Invite invite=t.invites.get(accept.inviteId());
            check(invite!=null&&actor.equals(invite.intendedPeer),Code.INVITE_INVALID);
            return dedup(t.replay,key,digest,()->{
                check(!t.members.containsKey(actor),Code.ALREADY_MEMBER);
                t.invites.remove(accept.inviteId());t.epoch++;
                Member m=new Member(peer,t.seq+1);t.members.put(actor,m);append(t,new MemberJoined(memberView(t,m)));
                return townReceipt(t);
            });
        }
        Town t=townFor(request.townId(),actor);
        if(cmd instanceof ClaimToken)throw new Failure(Code.INVALID_INPUT); // Only targeted session method issues role.
        return dedup(t.replay,key,digest,()->{epoch(t,request.membershipEpoch());return apply(t,actor,cmd);});
    }

    private Reply apply(Town t,UUID actor,Command cmd){
        if(cmd instanceof InviteMember invite){
            check(actor.equals(t.owner),Code.NOT_AUTHORIZED);check(invite.peerId()!=null&&!t.members.containsKey(invite.peerId()),Code.INVALID_INPUT);
            UUID id=UUID.randomUUID();t.invites.put(id,new Invite(invite.peerId()));return new Invitation(t.id,id,invite.peerId());
        }
        if(cmd instanceof RemoveMember remove){
            check(actor.equals(t.owner),Code.NOT_AUTHORIZED);check(remove.peerId()!=null&&!remove.peerId().equals(t.owner),Code.INVALID_INPUT);
            check(t.members.containsKey(remove.peerId()),Code.INVALID_INPUT);
            if(t.game!=null)check(!t.game.storyteller.equals(remove.peerId())&&t.game.seats.stream().noneMatch(s->s.peer.equals(remove.peerId())),Code.PARTICIPANT_ACTIVE);
            t.members.remove(remove.peerId());
            t.invites.entrySet().removeIf(e->e.getValue().intendedPeer.equals(remove.peerId()));
            t.epoch++;append(t,new MemberRemoved(remove.peerId()));return townReceipt(t);
        }
        if(cmd instanceof SendChat chat){
            append(t,new ChatPosted(actor,text(chat.text(),4000)));return townReceipt(t);
        }
        if(cmd instanceof CreateGame create){
            check(t.game==null,Code.GAME_PINNED);ScriptRef source=create.script();check(source!=null&&source.kind()!=null,Code.INVALID_INPUT);
            ScriptRef script=validateScript(source);
            Game g=new Game(actor,text(create.title(),120),script);t.game=g;append(t,new GameChanged(Change.GAME_CREATED,gameView(t,g)));
            return new Receipt(t.seq,t.epoch,g.id,g.revision);
        }
        if(cmd instanceof JoinGame join){
            Game g=active(t,join.gameId());stage(g,Stage.JOINING);check(!g.storyteller.equals(actor),Code.NOT_PLAYER);
            check(g.seats.stream().noneMatch(s->s.peer.equals(actor)),Code.INVALID_INPUT);
            check(g.seats.size()<(g.script.kind()==ScriptKind.TEENSYVILLE?7:20),Code.PLAYER_LIMIT);
            g.seats.add(new Seat(actor));return changed(t,g,Change.JOINED);
        }
        if(cmd instanceof LeaveGame leave){
            Game g=active(t,leave.gameId());stage(g,Stage.JOINING);g.seats.remove(seat(g,actor));return changed(t,g,Change.LEFT);
        }
        if(cmd instanceof LockGame lock){
            Game g=storyteller(t,actor,lock.gameId(),lock.expectedRevision());stage(g,Stage.JOINING);
            Distribution split=standardSplit(lock.count(),g.script.kind());check(g.seats.size()==lock.count(),Code.COUNT_MISMATCH);
            g.lockedCount=lock.count();g.standard=split;g.stage=Stage.LOCKED;return changed(t,g,Change.LOCKED);
        }
        if(cmd instanceof SetBag set){
            List<BagEntry> entries=null;if(set.roles()!=null){entries=new ArrayList<>();for(RoleSpec role:set.roles())entries.add(new BagEntry(role,role));}
            return prepareBag(t,actor,set.gameId(),set.expectedRevision(),entries,set.adjustmentReason());
        }
        if(cmd instanceof SetPrivateBag set)return prepareBag(t,actor,set.gameId(),set.expectedRevision(),set.entries(),set.adjustmentReason());
        if(cmd instanceof UpdatePrivateRole update){
            Game g=storyteller(t,actor,update.gameId(),update.expectedRevision());stage(g,Stage.PLAYING);Assignment old=g.assigned.get(update.peerId());check(old!=null,Code.NOT_PLAYER);
            RoleSpec role=validateRole(update.actual());g.assigned.put(update.peerId(),new Assignment(old.token,old.initial,role,old.shown));
            return new Receipt(t.seq,t.epoch,g.id,g.revision); // private mutation; no public timing event
        }
        if(cmd instanceof PublishBag publish){
            Game g=storyteller(t,actor,publish.gameId(),publish.expectedRevision());stage(g,Stage.LOCKED);
            check(g.bag.size()==g.lockedCount,Code.BAG_INVALID);
            List<BagEntry> shuffled=new ArrayList<>();for(int k=0;k<g.bag.size();k++)shuffled.add(new BagEntry(g.bag.get(k),g.shownBag.get(k)));Collections.shuffle(shuffled,randomness);
            for(BagEntry entry:shuffled){UUID token=UUID.randomUUID();g.slotOrder.add(token);g.available.put(token,entry.actual());g.shownAvailable.put(token,entry.shown());}
            g.stage=Stage.DRAWING;return changed(t,g,Change.BAG_PUBLISHED);
        }
        if(cmd instanceof StartGame start){
            Game g=storyteller(t,actor,start.gameId(),start.expectedRevision());stage(g,Stage.DRAWING);
            check(g.assigned.size()==g.lockedCount&&g.available.isEmpty(),Code.UNCLAIMED);
            g.stage=Stage.PLAYING;g.phase=Phase.NIGHT;g.cycle=1;return changed(t,g,Change.PLAY_STARTED);
        }
        if(cmd instanceof ReorderSeats reorder){
            Game g=storyteller(t,actor,reorder.gameId(),reorder.expectedRevision());check(g.stage!=Stage.JOINING,Code.WRONG_STAGE);
            List<UUID> order=reorder.seatOrder();check(order!=null&&order.size()==g.seats.size()&&new HashSet<>(order).size()==order.size(),Code.INVALID_INPUT);
            List<Seat> sorted=new ArrayList<>();for(UUID id:order)sorted.add(seat(g,id));
            g.seats.clear();g.seats.addAll(sorted);return changed(t,g,Change.SEATING);
        }
        if(cmd instanceof SetPublicPhase set){
            Game g=storyteller(t,actor,set.gameId(),set.expectedRevision());stage(g,Stage.PLAYING);check(set.phase()!=null&&set.cycle()>=1&&set.cycle()<=10000,Code.INVALID_INPUT);
            g.phase=set.phase();g.cycle=set.cycle();return changed(t,g,Change.PHASE);
        }
        if(cmd instanceof SetPublicSeatName set){
            Game g=storyteller(t,actor,set.gameId(),set.expectedRevision());check(g.stage!=Stage.JOINING,Code.WRONG_STAGE);seat(g,set.peerId()).nameOverride=text(set.name(),60);return changed(t,g,Change.STATUS);
        }
        if(cmd instanceof AdvancePhase advance){
            Game g=storyteller(t,actor,advance.gameId(),advance.expectedRevision());stage(g,Stage.PLAYING);
            if(g.phase==Phase.NIGHT)g.phase=Phase.DAY;else {g.phase=Phase.NIGHT;g.cycle++;}
            return changed(t,g,Change.PHASE);
        }
        if(cmd instanceof AddTraveller add){
            Game g=storyteller(t,actor,add.gameId(),add.expectedRevision());stage(g,Stage.PLAYING);
            check(add.peerId()!=null&&!add.peerId().equals(g.storyteller)&&t.members.containsKey(add.peerId()),Code.NOT_PLAYER);
            check(g.seats.stream().noneMatch(s->s.peer.equals(add.peerId())),Code.INVALID_INPUT);
            check(g.seats.size()<20&&g.travellers.size()<5,Code.PLAYER_LIMIT);
            PublicCharacter c=add.character();check(c!=null&&"traveller".equalsIgnoreCase(c.team()),Code.INVALID_INPUT);
            String ability=c.ability()==null?"":c.ability().trim();check(ability.length()<=2000,Code.INVALID_INPUT);
            PublicCharacter role=new PublicCharacter(text(c.id(),120),text(c.name(),160),"traveller",ability);
            g.travellers.put(add.peerId(),new TravellerInfo(add.peerId(),role,add.evil()));g.seats.add(new Seat(add.peerId()));
            return changed(t,g,Change.JOINED);
        }
        if(cmd instanceof UpdateTraveller update){
            Game g=storyteller(t,actor,update.gameId(),update.expectedRevision());stage(g,Stage.PLAYING);TravellerInfo old=g.travellers.get(update.peerId());check(old!=null,Code.NOT_PLAYER);
            PublicCharacter c=update.character();check(c!=null&&"traveller".equalsIgnoreCase(c.team()),Code.INVALID_INPUT);String ability=c.ability()==null?"":c.ability().trim();check(ability.length()<=2000,Code.INVALID_INPUT);
            PublicCharacter role=new PublicCharacter(text(c.id(),120),text(c.name(),160),"traveller",ability);g.travellers.put(update.peerId(),new TravellerInfo(update.peerId(),role,update.evil()));
            if(!old.character().equals(role))return changed(t,g,Change.STATUS);
            return new Receipt(t.seq,t.epoch,g.id,g.revision); // private alignment-only mutation, no public event
        }
        if(cmd instanceof RemoveTraveller remove){
            Game g=storyteller(t,actor,remove.gameId(),remove.expectedRevision());stage(g,Stage.PLAYING);
            check(g.travellers.containsKey(remove.peerId()),Code.NOT_PLAYER);g.travellers.remove(remove.peerId());g.seats.remove(seat(g,remove.peerId()));return changed(t,g,Change.LEFT);
        }
        if(cmd instanceof SetSeatStatus status){
            Game g=storyteller(t,actor,status.gameId(),status.expectedRevision());stage(g,Stage.PLAYING);
            check(!status.alive()||!status.deadVoteAvailable(),Code.INVALID_INPUT);
            Seat s=seat(g,status.peerId());s.alive=status.alive();s.deadVoteAvailable=status.deadVoteAvailable();
            return changed(t,g,Change.STATUS);
        }
        if(cmd instanceof CancelGame cancel){
            Game g=storyteller(t,actor,cancel.gameId(),cancel.expectedRevision());check(g.stage!=Stage.PLAYING,Code.WRONG_STAGE);
            append(t,new GameCancelled(g.id,g.storyteller,g.title,g.script,g.seats.size()));
            g.travellers.clear();g.assigned.clear();g.available.clear();g.shownAvailable.clear();g.slotOrder.clear();g.bag=Collections.emptyList();g.shownBag=Collections.emptyList();g.adjustmentReason="";t.game=null;
            return new Receipt(t.seq,t.epoch,g.id,g.revision+1);
        }
        if(cmd instanceof FinishGame finish){
            Game g=storyteller(t,actor,finish.gameId(),finish.expectedRevision());stage(g,Stage.PLAYING);check(finish.winner()!=null,Code.INVALID_INPUT);
            Optional<List<PublishedRole>> published=Optional.empty();
            if(finish.publishGrim()){
                List<PublishedRole> assignments=new ArrayList<>();
                for(Seat s:g.seats){TravellerInfo traveller=g.travellers.get(s.peer);RoleSpec role=traveller==null?g.assigned.get(s.peer).role:new RoleSpec(traveller.character().id(),traveller.character().name(),Team.TRAVELLER);assignments.add(new PublishedRole(s.peer,role.id(),role.label(),role.team()));}
                published=Optional.of(immutableList(assignments));
            }
            ArchiveView archive=new ArchiveView(g.id,g.storyteller,g.title,g.script,g.lockedCount,g.cycle,finish.winner(),seats(t,g),published);
            append(t,new GameArchived(archive));t.archives.add(new StoredArchive(t.seq,archive));
            g.travellers.clear();g.assigned.clear();g.available.clear();g.shownAvailable.clear();g.slotOrder.clear();g.bag=Collections.emptyList();g.shownBag=Collections.emptyList();g.adjustmentReason="";t.game=null;
            return new Receipt(t.seq,t.epoch,g.id,g.revision+1);
        }
        throw new Failure(Code.INVALID_INPUT);
    }

    private static RoleSpec validateRole(RoleSpec r){check(r!=null&&r.team()!=null,Code.BAG_INVALID);return new RoleSpec(text(r.id(),120),text(r.label(),160),r.team());}
    private Reply prepareBag(Town t,UUID actor,UUID game,long revision,List<BagEntry> entries,String adjustmentReason){
        Game g=storyteller(t,actor,game,revision);stage(g,Stage.LOCKED);check(entries!=null&&entries.size()==g.lockedCount,Code.BAG_INVALID);
        List<RoleSpec> actual=new ArrayList<>(),shown=new ArrayList<>();Map<String,RoleSpec> byId=new HashMap<>();int[] totals=new int[Team.values().length];
        for(BagEntry entry:entries){check(entry!=null,Code.BAG_INVALID);RoleSpec role=validateRole(entry.actual()),display=validateRole(entry.shown());RoleSpec old=byId.putIfAbsent(role.id(),role);check(old==null||old.equals(role),Code.BAG_INVALID);
            actual.add(role);shown.add(display);totals[role.team().ordinal()]++;}
        Distribution distribution=new Distribution(totals[0],totals[1],totals[2],totals[3],totals[4]);String reason=adjustmentReason==null?"":adjustmentReason.trim();check(reason.length()<=400,Code.BAG_INVALID);check(distribution.equals(g.standard)||!reason.isEmpty(),Code.BAG_INVALID);
        g.bag=immutableList(actual);g.shownBag=immutableList(shown);g.adjustmentReason=reason;return changed(t,g,Change.PREPARING);
    }

    @Override public synchronized ClaimOutcome claimAndReveal(Session session,ClaimRequest request){
        Peer peer=auth.require(session);check(request!=null,Code.INVALID_INPUT);requestId(request.requestId());
        Town t=townFor(request.townId(),peer.id());active(t,request.gameId());Key key=new Key(peer.id(),request.requestId());
        // Same envelope namespace as public commands. The cache holds only a role-free receipt.
        String digest=fingerprint(request);Replay old=existing(t.replay,key,digest);
        if(old!=null){check(old.reply instanceof Claimed,Code.REQUEST_CONFLICT);return new ClaimOutcome((Claimed)old.reply,Optional.empty());}
        try{
            epoch(t,request.membershipEpoch());Game g=active(t,request.gameId());stage(g,Stage.DRAWING);seat(g,peer.id());
            check(!g.assigned.containsKey(peer.id()),Code.ALREADY_CLAIMED);
            RoleSpec role=g.available.get(request.tokenId());check(role!=null,Code.TOKEN_UNAVAILABLE);
            // Commit claim and issuance before forming a targeted, one-shot result. There is no
            // retrieve/reveal-again command, even if a transport loses the first response.
            RoleSpec shown=g.shownAvailable.remove(request.tokenId());check(shown!=null,Code.BAG_INVALID);g.available.remove(request.tokenId());g.assigned.put(peer.id(),new Assignment(request.tokenId(),role,role,shown));
            Receipt result=changed(t,g,Change.CLAIMED);
            Claimed claim=new Claimed(g.id,request.tokenId(),result.sequence(),t.epoch,g.revision);
            t.replay.put(key,new Replay(digest,claim,null));
            return new ClaimOutcome(claim,Optional.of(new EphemeralReveal(shown)));
        }catch(Failure failure){t.replay.put(key,new Replay(digest,null,failure.code()));throw failure;}
    }

    @Override public synchronized List<TownSummary> listTowns(Session session){
        Peer p=auth.require(session);List<TownSummary> out=new ArrayList<>();
        for(Town t:towns.values())if(t.members.containsKey(p.id()))out.add(new TownSummary(t.id,t.name,t.epoch,t.seq));
        return immutableList(out);
    }
    @Override public synchronized TownView snapshot(Session session,UUID town){
        Peer p=auth.require(session);Town t=townFor(town,p.id());Member m=t.members.get(p.id());
        List<MemberView> members=t.members.values().stream().map(x->memberView(t,x)).collect(java.util.stream.Collectors.toList());
        List<ArchiveView> archives=t.archives.stream().filter(x->x.sequence>=m.joinedAt).map(StoredArchive::archive).collect(java.util.stream.Collectors.toList());
        return new TownView(t.id,t.name,t.epoch,t.seq,members,Optional.ofNullable(t.game).map(g->gameView(t,g)),archives);
    }
    @Override public synchronized CatchUp catchUp(Session session,UUID town,long after,int limit){
        Peer p=auth.require(session);Town t=townFor(town,p.id());long floor=t.members.get(p.id()).joinedAt;
        check(after>=0&&after<=t.seq,Code.STALE_CURSOR);check(limit>=1&&limit<=256,Code.INVALID_INPUT);
        long cursor=Math.max(after,floor-1);
        List<EventFrame> events=new ArrayList<>();for(EventFrame e:t.events)if(e.sequence()>cursor&&events.size()<limit)events.add(e);
        long next=events.isEmpty()?cursor:events.get(events.size()-1).sequence();
        return new CatchUp(floor,next,t.seq,t.epoch,events);
    }
    @Override public synchronized PrivateGrim storytellerSnapshot(Session session,UUID town,UUID game){
        Peer p=auth.require(session);Town t=townFor(town,p.id());Game g=active(t,game);check(g.storyteller.equals(p.id()),Code.NOT_AUTHORIZED);
        List<PrivateSeat> assignments=new ArrayList<>();
        for(Seat s:g.seats){Assignment a=g.assigned.get(s.peer);if(a!=null)assignments.add(new PrivateSeat(s.peer,a.token,a.role,a.shown,true));else if(g.travellers.containsKey(s.peer)){TravellerInfo tr=g.travellers.get(s.peer);RoleSpec role=new RoleSpec(tr.character().id(),tr.character().name(),Team.TRAVELLER);assignments.add(new PrivateSeat(s.peer,s.peer,role,role,true));}}
        return new PrivateGrim(t.id,g.id,g.revision,g.standard,g.bag,g.shownBag,g.adjustmentReason,assignments);
    }

    synchronized List<TravellerInfo> storytellerTravellers(Session session,UUID town,UUID game){
        Peer p=auth.require(session);Town t=townFor(town,p.id());Game g=active(t,game);check(g.storyteller.equals(p.id()),Code.NOT_AUTHORIZED);return immutableList(new ArrayList<>(g.travellers.values()));
    }

    /** Authority-only state. Never serialize this to players or durable chat. The durable wrapper owns the lock. */
    synchronized void writeBody(DataOutputStream o)throws IOException{
        o.writeInt(-202612);o.writeInt(3);writeReplays(o,createReplays);TownCodec.rows(o,towns.size());
        for(Town t:towns.values()){
            TownCodec.uuid(o,t.id);TownCodec.uuid(o,t.owner);TownCodec.str(o,t.name);o.writeLong(t.epoch);o.writeLong(t.seq);
            TownCodec.rows(o,t.members.size());for(Member m:t.members.values()){TownCodec.peer(o,m.peer);o.writeLong(m.joinedAt);}
            TownCodec.rows(o,t.invites.size());for(Map.Entry<UUID,Invite> e:t.invites.entrySet()){TownCodec.uuid(o,e.getKey());TownCodec.uuid(o,e.getValue().intendedPeer);}
            writeReplays(o,t.replay);TownCodec.rows(o,t.events.size());for(EventFrame e:t.events)TownCodec.event(o,e);
            o.writeBoolean(t.game!=null);if(t.game!=null)writePrivateGame(o,t.game);
        }
    }
    static TownAuthority readBody(DataInputStream i,AuthVerifier auth)throws IOException{
        TownAuthority engine=new TownAuthority(auth);i.mark(8);int marker=i.readInt(),schema=1;if(marker==-202612){schema=i.readInt();TownCodec.check(schema==2||schema==3,"Invalid private schema");}else i.reset();readReplays(i,engine.createReplays);
        int towns=TownCodec.count(i);for(int j=0;j<towns;j++){
            UUID id=TownCodec.id(i),owner=TownCodec.id(i);Town t=new Town(id,owner,TownCodec.required(i));t.epoch=i.readLong();t.seq=i.readLong();
            TownCodec.check(t.epoch>=1&&t.seq>=1,"Invalid authority town counters");
            int n=TownCodec.count(i);for(int k=0;k<n;k++){Peer p=TownCodec.peer(i);long joined=i.readLong();TownCodec.check(joined>=1&&joined<=t.seq&&t.members.put(p.id(),new Member(p,joined))==null,"Invalid membership");}
            TownCodec.check(t.members.containsKey(owner),"Missing owner");
            n=TownCodec.count(i);for(int k=0;k<n;k++){UUID key=TownCodec.id(i),peer=TownCodec.id(i);TownCodec.check(t.invites.put(key,new Invite(peer))==null,"Duplicate invite");}
            readReplays(i,t.replay);n=TownCodec.count(i);TownCodec.check(t.seq==n,"Authority stream head mismatch");
            long previousEpoch=0;for(int k=0;k<n;k++){EventFrame e=TownCodec.event(i);TownCodec.check(e.townId().equals(id)&&e.sequence()==k+1&&e.membershipEpoch()>=previousEpoch&&e.membershipEpoch()<=t.epoch,"Invalid event order");previousEpoch=e.membershipEpoch();t.events.add(e);if(e.payload() instanceof GameArchived a)t.archives.add(new StoredArchive(e.sequence(),a.archive()));}
            TownCodec.check(previousEpoch==t.epoch,"Membership epoch inconsistent");
            if(i.readBoolean()){t.game=readPrivateGame(i,schema);validatePrivateGame(t,t.game);}
            TownCodec.check(engine.towns.put(id,t)==null,"Duplicate town");
        }return engine;
    }
    private static void writeReplays(DataOutputStream o,Map<Key,Replay> m)throws IOException{
        TownCodec.rows(o,m.size());for(Map.Entry<Key,Replay> e:m.entrySet()){
            TownCodec.uuid(o,e.getKey().peer);TownCodec.uuid(o,e.getKey().request);TownCodec.str(o,e.getValue().digest);TownCodec.reply(o,e.getValue().reply);TownCodec.en(o,e.getValue().error);
        }
    }
    private static void readReplays(DataInputStream i,Map<Key,Replay> m)throws IOException{
        int n=TownCodec.count(i);for(int k=0;k<n;k++){Key key=new Key(TownCodec.id(i),TownCodec.id(i));String digest=TownCodec.required(i);Reply reply=TownCodec.reply(i);Code error=TownCodec.en(i,Code.class);
            TownCodec.check(digest.matches("[0-9a-f]{64}")&&(reply==null)!=(error==null)&&m.put(key,new Replay(digest,reply,error))==null,"Invalid replay cache");}
    }
    private static void writePrivateGame(DataOutputStream o,Game g)throws IOException{
        TownCodec.uuid(o,g.id);TownCodec.uuid(o,g.storyteller);TownCodec.str(o,g.title);TownCodec.script(o,g.script);
        TownCodec.en(o,g.stage);o.writeLong(g.revision);o.writeInt(g.lockedCount);o.writeInt(g.cycle);TownCodec.en(o,g.phase);TownCodec.split(o,g.standard);
        TownCodec.rows(o,g.seats.size());for(Seat seat:g.seats){TownCodec.uuid(o,seat.peer);o.writeBoolean(seat.alive);o.writeBoolean(seat.deadVoteAvailable);TownCodec.str(o,seat.nameOverride);}
        TownCodec.rows(o,g.bag.size());for(RoleSpec r:g.bag)TownCodec.role(o,r);TownCodec.str(o,g.adjustmentReason);TownCodec.uuids(o,g.slotOrder);
        TownCodec.rows(o,g.available.size());for(Map.Entry<UUID,RoleSpec> e:g.available.entrySet()){TownCodec.uuid(o,e.getKey());TownCodec.role(o,e.getValue());}
        TownCodec.rows(o,g.assigned.size());for(Map.Entry<UUID,Assignment> e:g.assigned.entrySet()){TownCodec.uuid(o,e.getKey());TownCodec.uuid(o,e.getValue().token);TownCodec.role(o,e.getValue().initial);TownCodec.role(o,e.getValue().role);TownCodec.role(o,e.getValue().shown);}
        TownCodec.rows(o,g.travellers.size());for(TravellerInfo tr:g.travellers.values()){TownCodec.uuid(o,tr.peerId());TownCodec.str(o,tr.character().id());TownCodec.str(o,tr.character().name());TownCodec.str(o,tr.character().ability());o.writeBoolean(tr.evil());}
        TownCodec.rows(o,g.shownBag.size());for(RoleSpec shown:g.shownBag)TownCodec.role(o,shown);TownCodec.rows(o,g.shownAvailable.size());for(Map.Entry<UUID,RoleSpec> e:g.shownAvailable.entrySet()){TownCodec.uuid(o,e.getKey());TownCodec.role(o,e.getValue());}
    }
    private static Game readPrivateGame(DataInputStream i,int schema)throws IOException{
        Game g=new Game(TownCodec.id(i),TownCodec.id(i),TownCodec.required(i),TownCodec.script(i));g.stage=TownCodec.er(i,Stage.class);g.revision=i.readLong();g.lockedCount=i.readInt();g.cycle=i.readInt();g.phase=TownCodec.en(i,Phase.class);g.standard=TownCodec.split(i);
        int n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid private seats");for(int k=0;k<n;k++){Seat seat=new Seat(TownCodec.id(i));seat.alive=i.readBoolean();seat.deadVoteAvailable=i.readBoolean();if(schema>=2)seat.nameOverride=TownCodec.str(i);g.seats.add(seat);}
        n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid bag size");List<RoleSpec> bag=new ArrayList<>();for(int k=0;k<n;k++)bag.add(TownCodec.role(i));g.bag=immutableList(bag);g.adjustmentReason=TownCodec.required(i);g.slotOrder.addAll(TownCodec.uuids(i));
        n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid available count");for(int k=0;k<n;k++)TownCodec.check(g.available.put(TownCodec.id(i),TownCodec.role(i))==null,"Duplicate token");
        n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid claims");for(int k=0;k<n;k++){UUID peer=TownCodec.id(i),token=TownCodec.id(i);RoleSpec initial=TownCodec.role(i),role=schema>=2?TownCodec.role(i):initial,shown=schema>=2?TownCodec.role(i):initial;TownCodec.check(g.assigned.put(peer,new Assignment(token,initial,role,shown))==null,"Duplicate claimant");}
        if(schema>=3){n=TownCodec.count(i);TownCodec.check(n<=5,"Invalid Traveller count");for(int k=0;k<n;k++){UUID peer=TownCodec.id(i);PublicCharacter role=new PublicCharacter(TownCodec.required(i),TownCodec.required(i),"traveller",TownCodec.required(i));TownCodec.check(g.travellers.put(peer,new TravellerInfo(peer,role,i.readBoolean()))==null,"Duplicate Traveller");}}
        if(schema>=2){n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid shown bag");List<RoleSpec> seen=new ArrayList<>();for(int k=0;k<n;k++)seen.add(TownCodec.role(i));g.shownBag=immutableList(seen);n=TownCodec.count(i);TownCodec.check(n<=20,"Invalid shown slots");for(int k=0;k<n;k++)TownCodec.check(g.shownAvailable.put(TownCodec.id(i),TownCodec.role(i))==null,"Duplicate shown slot");}
        else{g.shownBag=g.bag;g.shownAvailable.putAll(g.available);}
        return g;
    }
    private static void validatePrivateGame(Town t,Game g)throws IOException{
        TownCodec.check(t.members.containsKey(g.storyteller)&&g.revision>=1&&g.seats.size()<=20&&g.seats.size()-g.travellers.size()<=(g.script.kind()==ScriptKind.TEENSYVILLE?7:20),"Invalid active game");
        Set<UUID> participants=new HashSet<>();for(Seat s:g.seats)TownCodec.check(t.members.containsKey(s.peer)&&!s.peer.equals(g.storyteller)&&participants.add(s.peer)&&(!s.alive||!s.deadVoteAvailable),"Invalid seat");
        TownCodec.check(g.stage==Stage.PLAYING||g.travellers.isEmpty(),"Premature Travellers");for(UUID peer:g.travellers.keySet())TownCodec.check(participants.contains(peer)&&!g.assigned.containsKey(peer),"Invalid Traveller seat");
        if(g.stage==Stage.JOINING){TownCodec.check(g.lockedCount==0&&g.standard==null&&g.bag.isEmpty()&&g.available.isEmpty()&&g.assigned.isEmpty(),"Invalid joining state");}
        else{TownCodec.check(g.lockedCount==g.seats.size()-g.travellers.size()&&g.lockedCount>=5,"Invalid locked count");try{TownCodec.check(standardSplit(g.lockedCount,g.script.kind()).equals(g.standard),"Invalid split");}catch(Failure e){throw new IOException("Invalid split");}}
        if(g.stage==Stage.LOCKED)TownCodec.check((g.bag.isEmpty()||g.bag.size()==g.lockedCount)&&g.available.isEmpty()&&g.assigned.isEmpty(),"Invalid locked bag");
        if(g.stage==Stage.DRAWING||g.stage==Stage.PLAYING){
            TownCodec.check(g.bag.size()==g.lockedCount&&g.available.size()+g.assigned.size()==g.lockedCount,"Incomplete private token state");List<RoleSpec> remaining=new ArrayList<>(g.bag);Set<UUID> tokens=new HashSet<>(g.available.keySet());
            for(RoleSpec role:g.available.values())TownCodec.check(remaining.remove(role),"Available role not in bag");
            for(Map.Entry<UUID,Assignment> e:g.assigned.entrySet())TownCodec.check(participants.contains(e.getKey())&&tokens.add(e.getValue().token)&&remaining.remove(e.getValue().initial),"Invalid issued role");
            TownCodec.check(remaining.isEmpty()&&g.slotOrder.size()==g.lockedCount&&new HashSet<>(g.slotOrder).equals(tokens),"Private role/slot multiset mismatch");
        }
        TownCodec.check(g.shownBag.size()==g.bag.size()&&g.shownAvailable.keySet().equals(g.available.keySet()),"Invalid shown state");
        if(g.stage==Stage.JOINING||g.stage==Stage.LOCKED)TownCodec.check(g.slotOrder.isEmpty(),"Premature slots");
        if(g.stage==Stage.PLAYING)TownCodec.check(g.available.isEmpty()&&g.phase!=null&&g.cycle>=1,"Invalid playing stage");
        else TownCodec.check(g.phase==null&&g.cycle==0,"Unexpected phase");
    }
    private static String fingerprint(Object envelope){try{return TownCodec.digest(envelope);}catch(IllegalStateException invalid){throw new Failure(Code.INVALID_INPUT);}}
}
