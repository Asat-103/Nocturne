package com.nocturne.towns;

import java.io.*;
import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/**
 * Native UI's persistent LOCAL authority façade. Not a remote player store. Normal mode has
 * one device identity and never fabricates other members. Explicit Demo mode simulates several
 * local peer identities inside a separately marked file tree, so it is not evidence of networking.
 */
public final class LocalTownClient implements TownClient {
    private record Identity(boolean demo,List<Peer> peers) {}
    private static final class LocalAuth implements AuthVerifier {
        private final Map<UUID,Peer> sessions=new HashMap<>();
        synchronized Session attach(Peer peer){Session session=new Session(UUID.randomUUID());sessions.put(session.handle(),peer);return session;}
        @Override public synchronized Peer require(Session session){Peer p=session==null?null:sessions.get(session.handle());if(p==null)throw new Failure(Code.NOT_AUTHENTICATED);return p;}
    }
    private final DurableTownService service;private final List<Peer> actors;private final Map<UUID,Session> sessions=new HashMap<>();
    private final boolean demo;private Peer actor;private EphemeralReveal activeReveal;private boolean closed;

    private LocalTownClient(File folder,String initialName,boolean demo)throws IOException{
        this.demo=demo;LocalAuth auth=new LocalAuth();service=DurableTownService.open(new File(folder,"authority"),auth);
        try{
            AtomicTownFile identity=new AtomicTownFile(new File(folder,"local-identity.bin"));
            Identity id;
            if(identity.exists()){
                id=identity.read(in->{boolean isDemo=in.readBoolean();int n=TownCodec.count(in);TownCodec.check(n>=1&&n<=8,"Invalid local identity count");List<Peer> peers=new ArrayList<>();Set<UUID> ids=new HashSet<>();for(int k=0;k<n;k++){Peer p=TownCodec.peer(in);TownCodec.check(ids.add(p.id()),"Duplicate local identity");peers.add(p);}return new Identity(isDemo,peers);});
                if(id.demo!=demo)throw new IOException("Local/demo storage mismatch: use a separate directory");
            }else{
                String name=initialName==null?"":initialName.trim();if(name.isEmpty())name=demo?"Demo Storyteller":"Local player";if(name.length()>60)name=name.substring(0,60);
                List<Peer> list=new ArrayList<>();list.add(new Peer(UUID.randomUUID(),name));
                if(demo)for(int k=1;k<=7;k++)list.add(new Peer(UUID.randomUUID(),"Demo player "+k));
                id=new Identity(demo,list);Identity saved=id;identity.write(out->{out.writeBoolean(saved.demo);TownCodec.rows(out,saved.peers.size());for(Peer peer:saved.peers)TownCodec.peer(out,peer);});
            }
            if(!demo&&id.peers.size()!=1||demo&&id.peers.size()!=8)throw new IOException("Invalid local mode identity");
            actors=immutableList(id.peers);actor=actors.get(0);for(Peer p:actors)sessions.put(p.id(),auth.attach(p));
        }catch(IOException|RuntimeException e){service.close();throw e;}
    }
    public static LocalTownClient open(File privateDir,String initialDisplayName)throws IOException{return new LocalTownClient(privateDir,initialDisplayName,false);}
    /** Pass a dedicated demo folder (never the normal private store). */
    public static LocalTownClient openDemo(File privateDir,String initialDisplayName)throws IOException{return new LocalTownClient(privateDir,initialDisplayName,true);}
    public synchronized boolean isDemo(){return demo;}
    public synchronized UUID peerId(){return actor.id();}
    public synchronized String displayName(){return actor.displayName();}
    public synchronized List<Peer> demoActors(){return demo?actors:Collections.emptyList();}
    public synchronized void switchDemoActor(UUID id){ensureOpen();if(!demo)throw new Failure(Code.NOT_AUTHORIZED);Peer selected=null;for(Peer peer:actors)if(peer.id().equals(id)){selected=peer;break;}if(selected==null)throw new Failure(Code.NOT_AUTHORIZED);clearVolatileReveal();actor=selected;}
    private void ensureOpen(){if(closed)throw new IllegalStateException("Town client closed");}
    private Session session(){ensureOpen();return sessions.get(actor.id());}
    private Reply as(Peer who,UUID town,Command command){Session s=sessions.get(who.id());long epoch=command instanceof AcceptInvite?0:service.snapshot(s,town).membershipEpoch();return service.submit(s,new Request(UUID.randomUUID(),town,epoch,command));}
    public synchronized List<TownSummary> listTowns(){return service.listTowns(session());}
    public synchronized TownCreated createTown(String name){return (TownCreated)service.submit(session(),new Request(UUID.randomUUID(),null,0,new CreateTown(name)));}
    public synchronized TownView snapshot(UUID town){return service.snapshot(session(),town);}
    public synchronized CatchUp catchUp(UUID town,long after,int max){return service.catchUp(session(),town,after,max);}
    public synchronized Reply submit(UUID town,Command command){ensureOpen();return as(actor,town,command);}
    public synchronized PrivateGrim storytellerSnapshot(UUID town,UUID game){return service.storytellerSnapshot(session(),town,game);}
    public synchronized ClaimOutcome claim(UUID town,UUID game,UUID token){
        long tap=System.nanoTime();clearVolatileReveal();Session s=session();long epoch=service.snapshot(s,town).membershipEpoch();
        ClaimOutcome out=service.claimAndReveal(s,new ClaimRequest(UUID.randomUUID(),town,epoch,game,token));
        activeReveal=out.reveal().orElse(null);if(activeReveal!=null){activeReveal.limitToLocalTap(tap);if(activeReveal.remainingMillis()==0){activeReveal=null;return new ClaimOutcome(out.receipt(),Optional.empty());}}return out;
    }
    /** Native Activity must invoke on background/dismiss/actor switch; no role is held in a Bundle. */
    public synchronized void clearVolatileReveal(){if(activeReveal!=null){activeReveal.close();activeReveal=null;}}
    public synchronized TownCreated createDemoTown(String name){
        if(!demo)throw new Failure(Code.NOT_AUTHORIZED);TownCreated made=createTown(name);
        for(Peer p:actors)if(!p.id().equals(actor.id())){
            Invitation inv=(Invitation)as(actor,made.townId(),new InviteMember(p.id()));
            as(p,made.townId(),new AcceptInvite(inv.inviteId()));
        }
        return made;
    }
    /** Explicit local fixture action; only in demo, through the same authority checks, no fabricated network state. */
    public synchronized void demoJoinAll(UUID town,UUID game,int count){
        if(!demo)throw new Failure(Code.NOT_AUTHORIZED);GameView g=snapshot(town).pinnedGame().orElseThrow(()->new Failure(Code.STALE_GAME));if(!g.gameId().equals(game))throw new Failure(Code.STALE_GAME);
        if(!g.storytellerId().equals(actor.id()))throw new Failure(Code.NOT_AUTHORIZED);if(g.stage()!=Stage.JOINING)throw new Failure(Code.WRONG_STAGE);
        standardSplit(count,g.script().kind());if(count>7||count<g.seats().size())throw new Failure(Code.COUNT_MISMATCH);
        Set<UUID> current=new HashSet<>();for(SeatView seat:g.seats())current.add(seat.peerId());
        for(Peer p:actors){if(current.size()==count)break;if(!p.id().equals(actor.id())&&!current.contains(p.id())){as(p,town,new JoinGame(game));current.add(p.id());}}
        if(current.size()!=count)throw new Failure(Code.COUNT_MISMATCH);
    }
    private final java.util.concurrent.ExecutorService localWorker=java.util.concurrent.Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Nocturne-Local-Town");t.setDaemon(true);return t;});
    private volatile Runnable changed=()->{};
    @Override public void onChanged(Runnable callback){changed=callback==null?()->{}:callback;}
    @Override public java.util.concurrent.CompletableFuture<TownCreated> createTownAsync(String name){return java.util.concurrent.CompletableFuture.supplyAsync(()->{TownCreated result=createTown(name);changed.run();return result;},localWorker);}
    @Override public java.util.concurrent.CompletableFuture<Reply> submitAsync(UUID town,Command command){return java.util.concurrent.CompletableFuture.supplyAsync(()->{Reply result=submit(town,command);changed.run();return result;},localWorker);}
    @Override public java.util.concurrent.CompletableFuture<ClaimOutcome> claimAsync(UUID town,UUID game,UUID token){long tap=System.nanoTime();return java.util.concurrent.CompletableFuture.supplyAsync(()->{ClaimOutcome result=claim(town,game,token);result.reveal().ifPresent(reveal->reveal.limitToLocalTap(tap));changed.run();return result;},localWorker);}
    @Override public synchronized void close()throws IOException{if(!closed){clearVolatileReveal();closed=true;localWorker.shutdownNow();service.close();}}
}
