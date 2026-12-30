package com.nocturne.towns;

import java.io.*;
import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/**
 * Role-free client cache / chat outbox. Open one separately app-private folder per remote town.
 * This is not an authenticated transport; the adapter must provide real channel verification.
 * No claim requests, assignments, private Grim, invite capabilities, or volatile role are stored here.
 * Explicit final published roles can appear solely in authoritative archive events.
 */
public final class PublicTownReplica implements AutoCloseable {
    public record AuthenticatedHost(UUID peerId,AuthorityStamp stamp) {}
    @FunctionalInterface public interface HostVerifier {
        /** Must validate the actual authenticated transport context; a claimed UUID is NOT proof. */
        boolean trusted(UUID town,UUID localPeer,AuthenticatedHost authenticatedHost);
    }
    public enum Ingest { APPLIED, BUFFERED_GAP, DUPLICATE, REVOKED }
    private static final int MAX_GAPS=256; private static final long MAX_GAP_DISTANCE=4096;
    private final UUID townId,localPeer;private final HostVerifier verifier;
    private final AtomicTownFile file;private final AtomicTownFile.Lease lease;
    private AuthenticatedHost host;private TownView projection;private long floor=1,cursor=0;private boolean revoked,closed,failed;
    private final TreeMap<Long,EventFrame> history=new TreeMap<>(),pending=new TreeMap<>();
    private final LinkedHashMap<UUID,Request> outbox=new LinkedHashMap<>();
    private static void require(boolean cond,Code code){if(!cond)throw new Failure(code);}
    private PublicTownReplica(File privateFolder,UUID town,UUID peer,HostVerifier verifier)throws IOException{
        townId=Objects.requireNonNull(town);localPeer=Objects.requireNonNull(peer);this.verifier=Objects.requireNonNull(verifier);
        lease=new AtomicTownFile.Lease(new File(privateFolder,"public-replica.lock"));file=new AtomicTownFile(new File(privateFolder,"public-replica.bin"));
        try{if(file.exists())file.read(in->{read(in);return true;});}catch(IOException|RuntimeException err){lease.close();throw err;}
    }
    public static PublicTownReplica open(File privatePlayerFolder,UUID town,UUID localPeer,HostVerifier verifier)throws IOException{return new PublicTownReplica(privatePlayerFolder,town,localPeer,verifier);}
    private void ready(){if(closed||failed)throw new IllegalStateException("Public replica closed or uncertain state");}
    private void visible(){ready();require(!revoked,Code.REPLICA_REVOKED);require(projection!=null,Code.STALE_AUTHORITY);}
    private void trusted(AuthenticatedHost source){ready();require(source!=null&&source.peerId()!=null&&source.stamp()!=null&&source.stamp().authorityId()!=null&&source.stamp().hostSession()!=null&&source.stamp().generation()>=1&&verifier.trusted(townId,localPeer,source),Code.NOT_AUTHORIZED);}
    private void current(AuthenticatedHost source){trusted(source);require(host!=null&&host.equals(source),Code.STALE_AUTHORITY);}
    private void save(){
        try{file.write(this::write);}catch(IOException|RuntimeException err){failed=true;throw new IllegalStateException("Public replica storage unavailable",err);}
    }
    /**
     * Trusted snapshot bootstrap/rebind after a reconnect. Same persistent authority ID, strictly
     * newer host generation (or exactly same session), no silent authority migration.
     * floor is the authenticated membership-history boundary supplied by catch-up.
     */
    public synchronized void bind(AuthenticatedHost source,TownView snapshot,long earliestVisibleSequence){
        trusted(source);require(snapshot!=null&&snapshot.townId().equals(townId)&&snapshot.members().stream().anyMatch(m->m.peerId().equals(localPeer)),Code.NOT_AUTHORIZED);
        validateTown(snapshot);require(earliestVisibleSequence>=1&&earliestVisibleSequence<=snapshot.sequence(),Code.STALE_CURSOR);
        if(host!=null){
            AuthorityStamp old=host.stamp(),next=source.stamp();require(old.authorityId().equals(next.authorityId())&&next.generation()>=old.generation(),Code.STALE_AUTHORITY);
            require(next.generation()>old.generation()||host.equals(source),Code.STALE_AUTHORITY);
            if(projection!=null)require(snapshot.sequence()>=projection.sequence()&&snapshot.membershipEpoch()>=projection.membershipEpoch(),Code.STALE_CURSOR);
            require(earliestVisibleSequence>=floor,Code.STALE_MEMBERSHIP);
            if(revoked)require(earliestVisibleSequence>floor,Code.REPLICA_REVOKED);
        }
        // A rejoin starts fresh history; no ability to resurrect old chat after an authenticated revoke.
        if(projection==null||earliestVisibleSequence>floor){history.clear();pending.clear();outbox.clear();cursor=earliestVisibleSequence-1;}
        // A new host session must resend uncommitted buffered frames. Already committed history stays.
        if(host!=null&&!host.equals(source))pending.clear();
        floor=earliestVisibleSequence;projection=snapshot;host=source;revoked=false;save();
    }
    public synchronized Optional<TownView> snapshot(){ready();return revoked?Optional.empty():Optional.ofNullable(projection);}
    public synchronized List<EventFrame> history(){ready();return revoked?Collections.emptyList():immutableList(new ArrayList<>(history.values()));}
    public synchronized long cursor(){ready();return cursor;}
    public synchronized long earliestVisibleSequence(){ready();return floor;}
    public synchronized boolean revoked(){ready();return revoked;}
    public synchronized Optional<AuthenticatedHost> boundHost(){ready();return Optional.ofNullable(host);}
    public synchronized Ingest ingest(AuthenticatedHost source,EventFrame event){
        current(source);visible();require(event!=null&&event.townId().equals(townId)&&event.sequence()>=floor&&event.membershipEpoch()>=1,Code.REPLICA_CONFLICT);
        validateEvent(event);
        long seq=event.sequence();if(seq<=cursor){require(event.equals(history.get(seq)),Code.REPLICA_CONFLICT);return Ingest.DUPLICATE;}
        if(seq>cursor+1){
            EventFrame old=pending.get(seq);if(old!=null){require(old.equals(event),Code.REPLICA_CONFLICT);return Ingest.DUPLICATE;}
            require(pending.size()<MAX_GAPS&&seq-cursor<=MAX_GAP_DISTANCE,Code.STALE_CURSOR);pending.put(seq,event);save();return Ingest.BUFFERED_GAP;
        }
        // Validate/apply contiguous gap fill atomically in the local replica; restore on semantic conflict.
        TreeMap<Long,EventFrame> oldHistory=new TreeMap<>(history),oldPending=new TreeMap<>(pending);LinkedHashMap<UUID,Request> oldOutbox=new LinkedHashMap<>(outbox);
        TownView prior=projection;boolean oldRevoked=revoked;long oldCursor=cursor;
        try{
            append(event);
            while(!revoked&&pending.containsKey(cursor+1)){EventFrame e=pending.remove(cursor+1);append(e);}
        }catch(RuntimeException e){history.clear();history.putAll(oldHistory);pending.clear();pending.putAll(oldPending);outbox.clear();outbox.putAll(oldOutbox);projection=prior;revoked=oldRevoked;cursor=oldCursor;throw e;}
        save();return revoked?Ingest.REVOKED:Ingest.APPLIED;
    }
    private void append(EventFrame event){
        require(event.sequence()==cursor+1,Code.REPLICA_CONFLICT);
        if(!history.isEmpty()){
            long previous=history.lastEntry().getValue().membershipEpoch();boolean member=event.payload() instanceof MemberJoined||event.payload() instanceof MemberRemoved;
            require(event.membershipEpoch()==previous+(member?1:0),Code.REPLICA_CONFLICT);
        }
        cursor=event.sequence();history.put(cursor,event);
        if(event.payload() instanceof MemberRemoved m&&m.peerId().equals(localPeer)){revokeInternal();return;}
        if(event.sequence()<=projection.sequence())return; // historical catch-up must not roll back an installed current snapshot
        require(event.sequence()==projection.sequence()+1,Code.REPLICA_CONFLICT);
        DurableEvent d=event.payload();boolean changesMembership=d instanceof MemberJoined||d instanceof MemberRemoved;long nextEpoch=projection.membershipEpoch()+(changesMembership?1:0);
        require(event.membershipEpoch()==nextEpoch,Code.REPLICA_CONFLICT);
        List<MemberView> members=new ArrayList<>(projection.members());Optional<GameView> pin=projection.pinnedGame();List<ArchiveView> archives=new ArrayList<>(projection.archivedGames());
        if(d instanceof MemberJoined join){require(!join.member().owner()&&members.stream().noneMatch(m->m.peerId().equals(join.member().peerId())),Code.REPLICA_CONFLICT);members.add(join.member());}
        else if(d instanceof MemberRemoved remove){require(members.stream().anyMatch(m->m.peerId().equals(remove.peerId())&&!m.owner()),Code.REPLICA_CONFLICT);members.removeIf(m->m.peerId().equals(remove.peerId()));}
        else if(d instanceof ChatPosted chat){require(members.stream().anyMatch(m->m.peerId().equals(chat.author())),Code.REPLICA_CONFLICT);}
        else if(d instanceof GameChanged change){
            GameView g=change.game();validateGame(g);if(change.kind()==Change.GAME_CREATED)require(!pin.isPresent()&&g.stage()==Stage.JOINING&&g.revision()==1,Code.REPLICA_CONFLICT);
            else{require(pin.isPresent(),Code.REPLICA_CONFLICT);GameView previous=pin.get();require(previous.gameId().equals(g.gameId())&&previous.storytellerId().equals(g.storytellerId())&&previous.script().equals(g.script())&&g.revision()==previous.revision()+1,Code.REPLICA_CONFLICT);
                if(!previous.slots().isEmpty()){require(g.slots().size()==previous.slots().size(),Code.REPLICA_CONFLICT);for(int k=0;k<g.slots().size();k++){SlotView old=previous.slots().get(k),next=g.slots().get(k);require(old.number()==next.number()&&old.tokenId().equals(next.tokenId())&&(!old.claimed()||next.claimed()),Code.REPLICA_CONFLICT);}}
            }pin=Optional.of(g);
        }else if(d instanceof GameArchived archive){require(pin.isPresent()&&pin.get().gameId().equals(archive.archive().gameId())&&pin.get().stage()==Stage.PLAYING,Code.REPLICA_CONFLICT);validateArchive(archive.archive());archives.add(archive.archive());pin=Optional.empty();}
        else if(d instanceof GameCancelled cancel){require(pin.isPresent()&&pin.get().gameId().equals(cancel.gameId())&&pin.get().stage()!=Stage.PLAYING,Code.REPLICA_CONFLICT);pin=Optional.empty();}
        else throw new Failure(Code.REPLICA_CONFLICT);
        TownView next=new TownView(townId,projection.name(),nextEpoch,event.sequence(),members,pin,archives);validateTown(next);projection=next;
    }
    private void revokeInternal(){revoked=true;projection=null;history.clear();pending.clear();outbox.clear();}
    /** Transport-confirmed membership rejection; never accept a bare third-party instruction to revoke. */
    public synchronized void revokeByAuthenticatedHost(AuthenticatedHost source){current(source);revokeInternal();save();}
    /** Only non-secret chat can be queued for later authenticated submission. */
    public synchronized Request queueChat(UUID requestId,String text){
        visible();require(requestId!=null&&text!=null&&!text.trim().isEmpty()&&text.trim().length()<=4000,Code.INVALID_INPUT);
        Request previous=outbox.get(requestId);if(previous!=null){require(previous.command().equals(new SendChat(text.trim())),Code.REQUEST_CONFLICT);return previous;}
        require(outbox.size()<1000,Code.INVALID_INPUT);Request request=new Request(requestId,townId,projection.membershipEpoch(),new SendChat(text.trim()));outbox.put(requestId,request);save();return request;
    }
    public synchronized List<Request> queuedChat(){ready();return revoked?Collections.emptyList():immutableList(new ArrayList<>(outbox.values()));}
    /** Adapter pairs this authenticated receipt with its exact sent request ID, never a random chat ACK. */
    public synchronized boolean acknowledgeChat(AuthenticatedHost source,UUID requestId,Receipt receipt){
        current(source);visible();require(receipt!=null&&receipt.sequence()>=1&&receipt.gameId()==null,Code.REPLICA_CONFLICT);
        if(outbox.remove(requestId)==null)return false;save();return true;
    }
    public synchronized void cancelQueuedChat(UUID requestId){visible();if(outbox.remove(requestId)!=null)save();}
    private static void validateEvent(EventFrame event){
        DurableEvent p=event.payload();require(p!=null,Code.REPLICA_CONFLICT);
        if(p instanceof GameChanged g)validateGame(g.game());
        if(p instanceof GameArchived a)validateArchive(a.archive());
    }
    private static void validateTown(TownView t){
        require(t.sequence()>=1&&t.membershipEpoch()>=1&&t.name()!=null,Code.REPLICA_CONFLICT);
        Set<UUID> members=new HashSet<>();int owners=0;for(MemberView m:t.members()){require(m.peerId()!=null&&m.displayName()!=null&&members.add(m.peerId()),Code.REPLICA_CONFLICT);if(m.owner())owners++;}
        require(owners==1,Code.REPLICA_CONFLICT);
        if(t.pinnedGame().isPresent()){GameView g=t.pinnedGame().get();validateGame(g);require(members.contains(g.storytellerId()),Code.REPLICA_CONFLICT);for(SeatView seat:g.seats())require(members.contains(seat.peerId()),Code.REPLICA_CONFLICT);}
        Set<UUID> archived=new HashSet<>();for(ArchiveView a:t.archivedGames()){validateArchive(a);require(archived.add(a.gameId()),Code.REPLICA_CONFLICT);}
    }
    private static void validateGame(GameView g){
        require(g!=null&&g.gameId()!=null&&g.storytellerId()!=null&&g.script()!=null&&g.script().kind()!=null&&g.stage()!=null&&g.revision()>=1,Code.REPLICA_CONFLICT);
        Set<UUID> seats=new HashSet<>();int claimed=0;for(SeatView seat:g.seats()){require(seat.peerId()!=null&&!seat.peerId().equals(g.storytellerId())&&seats.add(seat.peerId())&&(!seat.alive()||!seat.deadVoteAvailable()),Code.REPLICA_CONFLICT);if(seat.claimed())claimed++;}
        require(seats.size()<=20&&(g.stage()==Stage.PLAYING?g.lockedCount():seats.size())<=(g.script().kind()==ScriptKind.TEENSYVILLE?7:20),Code.REPLICA_CONFLICT);
        Set<UUID> tokens=new HashSet<>(),free=new HashSet<>();int picked=0;for(int k=0;k<g.slots().size();k++){SlotView slot=g.slots().get(k);require(slot.number()==k+1&&slot.tokenId()!=null&&tokens.add(slot.tokenId()),Code.REPLICA_CONFLICT);if(slot.claimed())picked++;else free.add(slot.tokenId());}
        require(new HashSet<>(g.availableTokens()).size()==g.availableTokens().size()&&free.equals(new HashSet<>(g.availableTokens()))&&(g.stage()==Stage.PLAYING?claimed==seats.size()&&picked==g.lockedCount():picked==claimed),Code.REPLICA_CONFLICT);
        if(g.stage()==Stage.JOINING||g.stage()==Stage.LOCKED)require(g.slots().isEmpty()&&claimed==0,Code.REPLICA_CONFLICT);
        else require(g.slots().size()==g.lockedCount(),Code.REPLICA_CONFLICT);
        if(g.stage()!=Stage.JOINING)require(g.lockedCount()>=5&&(g.stage()==Stage.PLAYING?seats.size()>=g.lockedCount()&&seats.size()-g.lockedCount()<=5:g.lockedCount()==seats.size()),Code.REPLICA_CONFLICT);
        if(g.stage()==Stage.PLAYING)require(g.phase()!=null&&g.cycle()>=1&&free.isEmpty(),Code.REPLICA_CONFLICT);
        else require(g.phase()==null&&g.cycle()==0,Code.REPLICA_CONFLICT);
    }
    private static void validateArchive(ArchiveView a){
        require(a!=null&&a.gameId()!=null&&a.storytellerId()!=null&&a.script()!=null&&a.winner()!=null&&a.playerCount()>=5&&a.seats().size()>=a.playerCount()&&a.seats().size()-a.playerCount()<=5&&a.finalCycle()>=1,Code.REPLICA_CONFLICT);
        if(a.publishedGrim().isPresent()){
            Set<UUID> seats=new HashSet<>(),roles=new HashSet<>();for(SeatView seat:a.seats())seats.add(seat.peerId());
            for(PublishedRole r:a.publishedGrim().get())require(r.peerId()!=null&&r.roleId()!=null&&r.roleLabel()!=null&&r.team()!=null&&roles.add(r.peerId()),Code.REPLICA_CONFLICT);
            require(roles.equals(seats),Code.REPLICA_CONFLICT);
        }
    }
    private void write(DataOutputStream out)throws IOException{
        TownCodec.uuid(out,townId);TownCodec.uuid(out,localPeer);out.writeBoolean(revoked);out.writeLong(floor);out.writeLong(cursor);
        out.writeBoolean(host!=null);if(host!=null){TownCodec.uuid(out,host.peerId());TownCodec.stamp(out,host.stamp());}
        out.writeBoolean(projection!=null);if(projection!=null)TownCodec.town(out,projection);
        TownCodec.rows(out,history.size());for(EventFrame e:history.values())TownCodec.event(out,e);
        TownCodec.rows(out,pending.size());for(EventFrame e:pending.values())TownCodec.event(out,e);
        TownCodec.rows(out,outbox.size());for(Request r:outbox.values())TownCodec.outgoingChat(out,r);
    }
    private void read(DataInputStream in)throws IOException{
        TownCodec.check(townId.equals(TownCodec.id(in))&&localPeer.equals(TownCodec.id(in)),"Replica ownership mismatch");revoked=in.readBoolean();floor=in.readLong();cursor=in.readLong();TownCodec.check(floor>=1&&cursor>=floor-1,"Invalid cursor");
        if(in.readBoolean())host=new AuthenticatedHost(TownCodec.id(in),TownCodec.stamp(in));if(in.readBoolean())projection=TownCodec.town(in);
        int n=TownCodec.count(in);for(int k=0;k<n;k++){EventFrame e=TownCodec.event(in);TownCodec.check(e.townId().equals(townId)&&e.sequence()==floor+k&&history.put(e.sequence(),e)==null,"Invalid history");}
        n=TownCodec.count(in);TownCodec.check(n<=MAX_GAPS,"Too many buffered gaps");for(int k=0;k<n;k++){EventFrame e=TownCodec.event(in);TownCodec.check(e.townId().equals(townId)&&e.sequence()>cursor+1&&pending.put(e.sequence(),e)==null,"Invalid pending event");}
        n=TownCodec.count(in);TownCodec.check(n<=1000,"Too many outbox messages");for(int k=0;k<n;k++){Request r=TownCodec.outgoingChat(in);TownCodec.check(r.townId().equals(townId)&&outbox.put(r.requestId(),r)==null,"Invalid outbox");}
        if(revoked)TownCodec.check(projection==null&&history.isEmpty()&&pending.isEmpty()&&outbox.isEmpty(),"Revoked replica contains data");
        else{
            TownCodec.check(projection!=null&&host!=null&&projection.townId().equals(townId)&&cursor==floor+history.size()-1L,"Invalid bound replica");
            try{validateTown(projection);for(EventFrame e:history.values())validateEvent(e);for(EventFrame e:pending.values())validateEvent(e);}catch(Failure f){throw new IOException("Invalid stored public projection");}
        }
    }
    @Override public synchronized void close()throws IOException{if(!closed){closed=true;lease.close();}}
}
