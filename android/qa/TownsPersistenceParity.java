package com.nocturne.towns;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/**
 * Same fixture source compiles independently against Java reference and Kotlin replacement.
 * write: create exact version-one containers and persist a one-shot issued role in a
 * live authority. resume: reopen with the other implementation and finish three
 * synthetic five-player games across two towns. No physical networking is claimed.
 */
public final class TownsPersistenceParity {
    private static int checks;
    private static final UUID OWNER = uuid(1), SOCIAL = uuid(90), PUBLICATION = uuid(91);
    private static final Session ST = new Session(uuid(101));
    static UUID uuid(int n){return new UUID(0,n);}
    static Session guest(int n){return new Session(uuid(101+n));}
    static UUID peer(int n){return uuid(1+n);}
    static AuthVerifier auth(){return session->{
        if(ST.equals(session))return new Peer(OWNER,"Host");
        for(int i=1;i<=5;i++)if(guest(i).equals(session))return new Peer(peer(i),"Player "+i);
        throw new Failure(Code.NOT_AUTHENTICATED);
    };}
    static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);checks++;}
    interface Operation{void execute()throws Exception;}
    static void fails(Code code,Operation operation)throws Exception{
        try{operation.execute();throw new AssertionError("Expected "+code);}
        catch(Failure e){check(e.code()==code,"Failure "+e.code()+" expected "+code);}
    }
    static void ioFails(String prefix,Operation operation)throws Exception{
        try{operation.execute();throw new AssertionError("Expected IOException "+prefix);}
        catch(IOException e){check(e.getMessage()!=null&&e.getMessage().startsWith(prefix),"IOException "+e.getMessage());}
    }
    static final ScriptRef SCRIPT=new ScriptRef("fixture","Synthetic Script",ScriptKind.FULL);
    static ArchiveView sampleArchive(int game,boolean published){
        List<SeatView> seats=new ArrayList<>();
        List<PublishedRole> roles=new ArrayList<>();
        for(int i=1;i<=5;i++){
            seats.add(new SeatView(peer(i),"Player "+i,i%2==0,i%2==1,true));
            roles.add(new PublishedRole(peer(i),"fixture-"+i,"Role "+i,Team.TOWNSFOLK));
        }
        return new ArchiveView(uuid(game),OWNER,"Synthetic archive",SCRIPT,5,2,Winner.GOOD,seats,published?Optional.of(roles):Optional.empty());
    }
    static Reply command(DurableTownService service,Session who,UUID town,Command command){
        long epoch=town==null?0:service.snapshot(who,town).membershipEpoch();
        return service.submit(who,new Request(UUID.randomUUID(),town,epoch,command));
    }
    static UUID newTown(DurableTownService service,String label){
        TownCreated created=(TownCreated)command(service,ST,null,new CreateTown(label));
        for(int i=1;i<=5;i++){
            Invitation invite=(Invitation)command(service,ST,created.townId(),new InviteMember(peer(i)));
            service.submit(guest(i),new Request(UUID.randomUUID(),created.townId(),0,new AcceptInvite(invite.inviteId())));
        }
        check(service.snapshot(ST,created.townId()).members().size()==6,"six members");
        return created.townId();
    }
    static GameView game(DurableTownService service,UUID town){return service.snapshot(ST,town).pinnedGame().orElseThrow();}
    static UUID prepare(DurableTownService service,UUID town,String name){
        Receipt made=(Receipt)command(service,ST,town,new CreateGame(name,SCRIPT));
        UUID game=made.gameId();
        for(int i=1;i<=5;i++)command(service,guest(i),town,new JoinGame(game));
        command(service,ST,town,new LockGame(game,game(service,town).revision(),5));
        List<RoleSpec> bag=List.of(new RoleSpec("PRIVATE-A","Actual A",Team.TOWNSFOLK),
                new RoleSpec("PRIVATE-B","Actual B",Team.TOWNSFOLK),
                new RoleSpec("PRIVATE-C","Actual C",Team.TOWNSFOLK),
                new RoleSpec("PRIVATE-D","Actual D",Team.MINION),new RoleSpec("PRIVATE-E","Actual E",Team.DEMON));
        List<BagEntry> privateBag=new ArrayList<>();
        for(int i=0;i<bag.size();i++)privateBag.add(new BagEntry(bag.get(i),new RoleSpec("PRIVATE-SHOWN-"+i,"Shown "+i,bag.get(i).team())));
        command(service,ST,town,new SetPrivateBag(game,game(service,town).revision(),privateBag,""));
        command(service,ST,town,new PublishBag(game,game(service,town).revision()));
        check(game(service,town).availableTokens().size()==5,"five tokens");
        return game;
    }
    static ClaimRequest claim(DurableTownService service,UUID town,UUID game,UUID token){
        return new ClaimRequest(UUID.randomUUID(),town,service.snapshot(ST,town).membershipEpoch(),game,token);
    }
    static void publicNoSecrets(DurableTownService service,UUID town)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream data=new DataOutputStream(bytes)){
            TownCodec.game(data,game(service,town));
            for(EventFrame frame:service.catchUp(ST,town,0,256).events())TownCodec.event(data,frame);
        }
        check(!bytes.toString(StandardCharsets.UTF_8).contains("PRIVATE-"),"public game and catch-up contain no private bag roles before final publication");
    }
    static void finish(DurableTownService service,UUID town,UUID game,int firstGuest,boolean publish)throws Exception{
        for(int i=firstGuest;i<=5;i++){
            GameView before=game(service,town);ClaimRequest request=claim(service,town,game,before.availableTokens().get(0));
            try(EphemeralReveal reveal=service.claimAndReveal(guest(i),request).reveal().orElseThrow()){
                check(new String(reveal.copyRoleId()).startsWith("PRIVATE-SHOWN-"),"only shown role");
            }
            check(service.claimAndReveal(guest(i),request).reveal().isEmpty(),"same request never reissues private reveal");
        }
        command(service,ST,town,new StartGame(game,game(service,town).revision()));
        command(service,ST,town,new SetPublicPhase(game,game(service,town).revision(),Phase.DAY,1));
        command(service,ST,town,new SetSeatStatus(game,game(service,town).revision(),peer(2),false,true));
        check(!game(service,town).seats().get(1).alive()&&game(service,town).seats().get(1).deadVoteAvailable(),"public ghost vote");
        command(service,ST,town,new SetPublicPhase(game,game(service,town).revision(),Phase.NIGHT,2));
        command(service,ST,town,new FinishGame(game,game(service,town).revision(),Winner.GOOD,publish));
        ArchiveView archive=service.snapshot(ST,town).archivedGames().stream().filter(a->a.gameId().equals(game)).findFirst().orElseThrow();
        check(archive.publishedGrim().isPresent()==publish,"archive publication explicit only");
        check(archive.finalCycle()==2&&archive.playerCount()==5,"finished game counters");
    }
    static byte[] sha(byte[] data)throws Exception{return MessageDigest.getInstance("SHA-256").digest(data);}
    static byte[] seatDigest()throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream data=new DataOutputStream(bytes)){
            Random random=new Random(91212);
            for(int n=0;n<=40;n++)for(String mode:new String[]{"circle","columns","horseshoe",null}){
                for(int i=-1;i<=n;i++){double[] pt=TownSeatOrder.defaultPoint(i,n,mode);data.writeLong(Double.doubleToLongBits(pt[0]));data.writeLong(Double.doubleToLongBits(pt[1]));}
                for(int trial=0;trial<12;trial++){
                    ArrayList<TownSeatOrder.Point> points=new ArrayList<>();ArrayList<UUID> previous=new ArrayList<>();
                    for(int i=0;i<n;i++){
                        double x=random.nextDouble(),y=random.nextDouble();if(i%7==0)x=Double.NaN;if(i%11==0){x=.5;y=.5;}
                        if(i%13==0){x=0;y=0;}points.add(new TownSeatOrder.Point(uuid(i+1),x,y));previous.add(uuid(i+1));
                    }
                    Collections.shuffle(previous,random);previous.add(null);if(!previous.isEmpty())previous.add(previous.get(0));
                    List<UUID> result=TownSeatOrder.clockwise(points,previous);
                    check(result.size()==n&&new HashSet<>(result).size()==n,"seat ordering permutation");
                    for(UUID id:result){data.writeLong(id.getMostSignificantBits());data.writeLong(id.getLeastSignificantBits());}
                    try{result.add(uuid(99));throw new AssertionError("Seat list mutable");}catch(UnsupportedOperationException expected){checks++;}
                }
            }
        }
        return sha(bytes.toByteArray());
    }
    static void atomicWrite(Path root)throws Exception{
        File f=root.resolve("atomic.bin").toFile();
        byte[] payload="synthetic bounded state".getBytes(StandardCharsets.UTF_8);
        AtomicTownFile atomic=new AtomicTownFile(f);
        atomic.write(out->out.write(payload));
        ByteArrayOutputStream expected=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(expected)){
            out.writeInt(0x4e544f57);out.writeInt(1);out.writeInt(payload.length);out.write(sha(payload));out.write(payload);
        }
        check(Arrays.equals(expected.toByteArray(),Files.readAllBytes(f.toPath())),"byte-identical v1 envelope");
        ioFails("simulated write",()->atomic.write(out->{out.writeInt(123);throw new IOException("simulated write");}));
        check(Arrays.equals(expected.toByteArray(),Files.readAllBytes(f.toPath())),"failed write preserves old bytes");
        try(AtomicTownFile.Lease lease=new AtomicTownFile.Lease(root.resolve("atomic.lock").toFile())){
            ioFails("Authority store already open",()->{try(AtomicTownFile.Lease denied=new AtomicTownFile.Lease(root.resolve("atomic.lock").toFile())){}});
        }
    }
    static void atomicRead(Path root)throws Exception{
        AtomicTownFile f=new AtomicTownFile(root.resolve("atomic.bin").toFile());
        check("synthetic bounded state".equals(f.read(in->new String(in.readAllBytes(),StandardCharsets.UTF_8))),"cross-read original bytes");
        ioFails("Unconsumed local state",()->f.read(DataInputStream::readByte));
        byte[] corrupt=Files.readAllBytes(root.resolve("atomic.bin"));corrupt[corrupt.length-1]^=1;
        Files.write(root.resolve("corrupt.bin"),corrupt);
        ioFails("Local state checksum mismatch",()->new AtomicTownFile(root.resolve("corrupt.bin").toFile()).read(DataInputStream::readAllBytes));
    }
    static void write(Path root)throws Exception{
        Files.createDirectories(root);
        atomicWrite(root);Files.write(root.resolve("seat.sha"),seatDigest());
        try(CompletedGameStore store=new CompletedGameStore(root.toFile())){
            store.save(SOCIAL,sampleArchive(70,false),true);
            store.save(null,sampleArchive(71,true),false);
            check(store.all().size()==2&&store.pending(SOCIAL).size()==1,"two durable archives and one publication pending");
            ioFails("Authority store already open",()->{try(CompletedGameStore denied=new CompletedGameStore(root.toFile())){}});
        }
        SocialArchiveStore social=new SocialArchiveStore(root.toFile());
        SocialArchiveStore.Entry queued=social.queue(SOCIAL,OWNER,sampleArchive(70,false));
        social.accept(SOCIAL,OWNER,PUBLICATION,sampleArchive(71,true));
        Properties metadata=new Properties();metadata.setProperty("publication",queued.publication().toString());
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth())){
            UUID town=newTown(service,"Fixture town one");UUID game=prepare(service,town,"Round 1");
            UUID token=game(service,town).availableTokens().get(0);
            ClaimRequest request=claim(service,town,game,token);
            ClaimOutcome outcome=service.claimAndReveal(guest(1),request);
            check(outcome.reveal().isPresent(),"initial targeted claim has one reveal");
            outcome.reveal().orElseThrow().close();
            publicNoSecrets(service,town);
            metadata.setProperty("town",town.toString());metadata.setProperty("game",game.toString());
            metadata.setProperty("claim",request.requestId().toString());metadata.setProperty("token",token.toString());
            metadata.setProperty("epoch",Long.toString(request.membershipEpoch()));
            AuthorityStamp stamp=service.stamp();
            metadata.setProperty("authority",stamp.authorityId().toString());metadata.setProperty("generation",Long.toString(stamp.generation()));metadata.setProperty("session",stamp.hostSession().toString());
            check(service.stamp().generation()==1,"first authority generation");
            ioFails("Authority store already open",()->{try(DurableTownService denied=DurableTownService.open(root.toFile(),auth())){}});
        }
        try(OutputStream out=Files.newOutputStream(root.resolve("fixture.properties"))){metadata.store(out,"synthetic cross-version fixture");}
    }
    static void resume(Path root)throws Exception{
        atomicRead(root);
        check(Arrays.equals(Files.readAllBytes(root.resolve("seat.sha")),seatDigest()),"all seat-order fixtures exact old/new digest");
        Properties metadata=new Properties();try(InputStream in=Files.newInputStream(root.resolve("fixture.properties"))){metadata.load(in);}
        try(CompletedGameStore store=new CompletedGameStore(root.toFile())){
            check(store.all().size()==2,"completed archives cross-reopen");
            check(store.all().get(0).archive().equals(sampleArchive(70,false)),"same unpublished archive");
            check(store.all().get(1).archive().equals(sampleArchive(71,true)),"same explicitly published archive");
            check(store.pending(SOCIAL).size()==1,"pending publication preserved");
            ioFails("Conflicting completed game",()->store.save(SOCIAL,sampleArchive(70,true),true));
            store.markQueued(uuid(70),uuid(999));check(store.pending(SOCIAL).size()==1,"wrong destination cannot mark publication queued");
            store.markQueued(uuid(70),SOCIAL);check(store.pending(SOCIAL).isEmpty(),"correct queue marked durable");
        }
        try(CompletedGameStore reopened=new CompletedGameStore(root.toFile())){check(reopened.pending(SOCIAL).isEmpty(),"queue mark survives restart");}
        SocialArchiveStore social=new SocialArchiveStore(root.toFile());
        check(social.archives(SOCIAL).size()==2,"two social archives cross-read");
        SocialArchiveStore.Entry pending=social.pending(SOCIAL,OWNER).get(0);
        check(pending.publication().toString().equals(metadata.getProperty("publication")),"publication ID retained");
        ioFails("Conflicting completed archive",()->social.queue(SOCIAL,OWNER,sampleArchive(70,true)));
        social.markSent(pending);check(new SocialArchiveStore(root.toFile()).pending(SOCIAL,OWNER).isEmpty(),"sent marker persists");
        UUID town=UUID.fromString(metadata.getProperty("town")),game=UUID.fromString(metadata.getProperty("game"));
        UUID token=UUID.fromString(metadata.getProperty("token")),claimId=UUID.fromString(metadata.getProperty("claim"));
        long epoch=Long.parseLong(metadata.getProperty("epoch"));
        AuthorityStamp old=new AuthorityStamp(UUID.fromString(metadata.getProperty("authority")),Long.parseLong(metadata.getProperty("generation")),UUID.fromString(metadata.getProperty("session")));
        ClaimRequest request=new ClaimRequest(claimId,town,epoch,game,token);
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth())){
            check(service.stamp().authorityId().equals(old.authorityId())&&service.stamp().generation()==old.generation()+1,"generation increments but identity retained");
            check(!service.stamp().hostSession().equals(old.hostSession()),"new stamped adapter session");
            fails(Code.STALE_AUTHORITY,()->service.remoteEndpoint().claimStamped(guest(1),old,request));
            check(service.claimAndReveal(guest(1),request).reveal().isEmpty(),"consumed claim never re-revealed across implementations");
            fails(Code.ALREADY_CLAIMED,()->service.claimAndReveal(guest(1),claim(service,town,game,token)));
            fails(Code.TOKEN_UNAVAILABLE,()->service.claimAndReveal(guest(2),claim(service,town,game,token)));
            fails(Code.NOT_AUTHORIZED,()->service.storytellerSnapshot(guest(1),town,game));
            check(service.storytellerSnapshot(ST,town,game).assigned().size()==1,"private claim persisted exactly once");
            publicNoSecrets(service,town);
            finish(service,town,game,2,false);
            UUID second=prepare(service,town,"Round 2");finish(service,town,second,1,true);
            UUID town2=newTown(service,"Fixture town two"),third=prepare(service,town2,"Round 3");
            finish(service,town2,third,1,false);
            check(service.snapshot(ST,town).archivedGames().size()==2&&service.snapshot(ST,town2).archivedGames().size()==1,"three completed games across two towns");
        }
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth())){
            check(service.listTowns(ST).size()==2,"two towns survive second restart");
            check(service.snapshot(ST,town).archivedGames().size()==2,"first town archive survives restart");
        }
    }
    static void failedCommit(Path root)throws Exception{
        Files.createDirectories(root);UUID town,game,token;
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth())){
            town=newTown(service,"Commit failure town");game=prepare(service,town,"Failure round");
            token=game(service,town).availableTokens().get(0);
            Files.createDirectory(root.resolve("storyteller-authority.bin.pending"));
            try{service.claimAndReveal(guest(1),claim(service,town,game,token));throw new AssertionError("Claim returned despite failed durable write");}
            catch(DurableTownService.StorageFailure expected){checks++;}
            try{service.snapshot(ST,town);throw new AssertionError("Uncertain authority served public state");}
            catch(DurableTownService.StorageFailure expected){checks++;}
        }
        try(DurableTownService service=DurableTownService.open(root.toFile(),auth())){
            check(game(service,town).availableTokens().contains(token),"failed commit never truncated durable bag");
            check(service.storytellerSnapshot(ST,town,game).assigned().isEmpty(),"failed commit never persisted partial assignment");
            ClaimRequest request=claim(service,town,game,token);
            try(EphemeralReveal reveal=service.claimAndReveal(guest(1),request).reveal().orElseThrow()){
                check(new String(reveal.copyRoleId()).startsWith("PRIVATE-SHOWN-"),"successful retry after definitely uncommitted failure");
            }
            check(service.claimAndReveal(guest(1),request).reveal().isEmpty(),"successful retry still consumed once");
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=2)throw new IllegalArgumentException("write|resume fixtureDirectory");
        Path root=Path.of(args[1]);if("write".equals(args[0]))write(root);else if("resume".equals(args[0]))resume(root);else throw new IllegalArgumentException(args[0]);
        failedCommit(root.resolve("fail-closed-"+args[0]));
        System.out.println("Towns cross-version "+args[0]+": "+checks+" checks passed");
    }
}
