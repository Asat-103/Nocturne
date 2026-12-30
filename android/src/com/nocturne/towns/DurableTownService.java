package com.nocturne.towns;

import java.io.*;
import java.util.*;
import java.util.function.Supplier;
import static com.nocturne.towns.TownProtocol.*;

/** Device-local persistent authority. Never put this file on a player device for a remote game. */
public final class DurableTownService implements TownTransport,AutoCloseable {
    private static final String STATE="storyteller-authority.bin", LOCK="storyteller-authority.lock";
    public static final class StorageFailure extends RuntimeException{
        StorageFailure(Throwable cause){super("Town storage unavailable; no role reissue",cause);}
    }
    /** Network adapter must authenticate the sender with AuthVerifier and verify this stamped authority session. */
    public interface StampedAuthority {
        AuthorityStamp stamp();
        Reply submitStamped(Session authSession,AuthorityStamp host,Request request);
        ClaimOutcome claimStamped(Session authSession,AuthorityStamp host,ClaimRequest request);
        TownView snapshotStamped(Session authSession,AuthorityStamp host,UUID town);
        CatchUp catchUpStamped(Session authSession,AuthorityStamp host,UUID town,long cursor,int limit);
        PrivateGrim storytellerSnapshotStamped(Session authSession,AuthorityStamp host,UUID town,UUID game);
    }
    private record Loaded(UUID authorityId,long generation,TownAuthority engine){}
    private final AtomicTownFile file;private final AtomicTownFile.Lease lease;private final TownAuthority engine;
    private final AuthorityStamp stamp;private boolean closed,failed;
    private DurableTownService(File folder,AuthVerifier auth)throws IOException{
        Objects.requireNonNull(auth);lease=new AtomicTownFile.Lease(new File(folder,LOCK));file=new AtomicTownFile(new File(folder,STATE));
        try{
            Loaded state=file.exists()?file.read(in->new Loaded(TownCodec.id(in),in.readLong(),TownAuthority.readBody(in,auth))):new Loaded(UUID.randomUUID(),0,new TownAuthority(auth));
            if(state.generation<0||state.generation==Long.MAX_VALUE)throw new IOException("Invalid authority generation");
            engine=state.engine;stamp=new AuthorityStamp(state.authorityId,state.generation+1,UUID.randomUUID());
            save();
        }catch(IOException|RuntimeException e){lease.close();throw e;}
    }
    public static DurableTownService open(File privateAuthorityDir,AuthVerifier auth)throws IOException{
        return new DurableTownService(privateAuthorityDir,auth);
    }
    private void usable(){if(closed||failed)throw new StorageFailure(new IOException("Authority closed or uncertain commit"));}
    private void requireStamp(AuthorityStamp host){usable();if(!stamp.equals(host))throw new Failure(Code.STALE_AUTHORITY);}
    private void save()throws IOException{file.write(o->{TownCodec.uuid(o,stamp.authorityId());o.writeLong(stamp.generation());engine.writeBody(o);});}
    private void commit(){try{save();}catch(IOException|RuntimeException err){failed=true;throw new StorageFailure(err);}}
    private <T> T mutate(Supplier<T> operation){
        usable();T result;
        try{result=operation.get();}catch(Failure f){commit();throw f;}catch(RuntimeException f){failed=true;throw f;}
        commit();return result;
    }
    public synchronized AuthorityStamp stamp(){usable();return stamp;}
    public synchronized Reply submitStamped(Session session,AuthorityStamp host,Request request){requireStamp(host);return mutate(()->engine.submit(session,request));}
    public synchronized ClaimOutcome claimStamped(Session session,AuthorityStamp host,ClaimRequest request){
        requireStamp(host);ClaimOutcome outcome;
        try{outcome=engine.claimAndReveal(session,request);}catch(Failure f){commit();throw f;}catch(RuntimeException f){failed=true;throw f;}
        try{commit();return outcome;}catch(RuntimeException fail){outcome.reveal().ifPresent(EphemeralReveal::close);throw fail;}
    }
    public synchronized TownView snapshotStamped(Session s,AuthorityStamp host,UUID town){requireStamp(host);return engine.snapshot(s,town);}
    public synchronized CatchUp catchUpStamped(Session s,AuthorityStamp host,UUID town,long cursor,int limit){requireStamp(host);return engine.catchUp(s,town,cursor,limit);}
    public synchronized PrivateGrim storytellerSnapshotStamped(Session s,AuthorityStamp host,UUID town,UUID game){requireStamp(host);return engine.storytellerSnapshot(s,town,game);}
    /** Expose only this interface to a remote adapter, not the unstamped local shortcut. */
    public StampedAuthority remoteEndpoint(){return new StampedAuthority(){
        public AuthorityStamp stamp(){return DurableTownService.this.stamp();}
        public Reply submitStamped(Session s,AuthorityStamp h,Request r){return DurableTownService.this.submitStamped(s,h,r);}
        public ClaimOutcome claimStamped(Session s,AuthorityStamp h,ClaimRequest r){return DurableTownService.this.claimStamped(s,h,r);}
        public TownView snapshotStamped(Session s,AuthorityStamp h,UUID t){return DurableTownService.this.snapshotStamped(s,h,t);}
        public CatchUp catchUpStamped(Session s,AuthorityStamp h,UUID t,long c,int l){return DurableTownService.this.catchUpStamped(s,h,t,c,l);}
        public PrivateGrim storytellerSnapshotStamped(Session s,AuthorityStamp h,UUID t,UUID g){return DurableTownService.this.storytellerSnapshotStamped(s,h,t,g);}
    };}
    @Override public synchronized Reply submit(Session s,Request r){return submitStamped(s,stamp,r);}
    @Override public synchronized ClaimOutcome claimAndReveal(Session s,ClaimRequest r){return claimStamped(s,stamp,r);}
    @Override public synchronized TownView snapshot(Session s,UUID t){return snapshotStamped(s,stamp,t);}
    @Override public synchronized CatchUp catchUp(Session s,UUID t,long c,int l){return catchUpStamped(s,stamp,t,c,l);}
    @Override public synchronized PrivateGrim storytellerSnapshot(Session s,UUID t,UUID g){return storytellerSnapshotStamped(s,stamp,t,g);}
    public synchronized List<TravellerInfo> storytellerTravellers(Session s,UUID t,UUID g){usable();return engine.storytellerTravellers(s,t,g);}
    @Override public synchronized List<TownSummary> listTowns(Session s){usable();return engine.listTowns(s);}
    @Override public synchronized void close()throws IOException{if(!closed){closed=true;lease.close();}}
}
