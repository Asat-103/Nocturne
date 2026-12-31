package com.nocturne.towns;

import java.util.*;
import java.util.concurrent.*;
import static com.nocturne.towns.TownProtocol.*;

public final class TownsAuthorityParity {
    static int checks;
    static void check(boolean v,String name){if(!v)throw new AssertionError(name);checks++;}
    static UUID uuid(int n){return new UUID(0,n);}
    static Session st=new Session(uuid(100));
    static Session ses(int i){return new Session(uuid(100+i));}
    static AuthVerifier auth=s->{if(s==null)throw new Failure(Code.NOT_AUTHENTICATED);return new Peer(uuid((int)s.handle().getLeastSignificantBits()-100),"Peer "+s.handle().getLeastSignificantBits());};
    static TownAuthority authority=new TownAuthority(auth);
    static UUID town;
    static GameView game(){return authority.snapshot(st,town).pinnedGame().orElseThrow();}
    static Reply command(Session s,Command cmd){long epoch=authority.snapshot(s,town).membershipEpoch();return authority.submit(s,new Request(UUID.randomUUID(),town,epoch,cmd));}
    static void rejected(Code code,Runnable run){try{run.run();throw new AssertionError("expected "+code);}catch(Failure f){check(code==f.code(),"wrong rejection "+f.code());}}
    static void joinMember(int i){Invitation inv=(Invitation)command(st,new InviteMember(uuid(i)));authority.submit(ses(i),new Request(UUID.randomUUID(),town,0,new AcceptInvite(inv.inviteId())));}
    public static void main(String[] args)throws Exception{
        town=((TownCreated)authority.submit(st,new Request(uuid(1000),null,0,new CreateTown("  Test town  ")))).townId();
        check(authority.snapshot(st,town).name().equals("Test town"),"trim");
        rejected(Code.NOT_AUTHENTICATED,()->authority.listTowns(null));
        rejected(Code.INVALID_INPUT,()->authority.submit(st,null));
        for(int i=1;i<=7;i++)joinMember(i);
        rejected(Code.NOT_AUTHORIZED,()->command(ses(1),new RemoveMember(uuid(2))));
        // Member history floor, owner removal, explicit replay/digest conflict.
        long epoch=authority.snapshot(st,town).membershipEpoch();
        Request chat=new Request(uuid(2000),town,epoch,new SendChat("  hi  "));
        Reply first=authority.submit(st,chat);check(first.equals(authority.submit(st,chat)),"chat replay");
        rejected(Code.REQUEST_CONFLICT,()->authority.submit(st,new Request(chat.requestId(),town,epoch,new SendChat("different"))));
        command(st,new RemoveMember(uuid(7)));rejected(Code.NOT_AUTHORIZED,()->authority.snapshot(ses(7),town));
        check(authority.catchUp(ses(6),town,0,256).events().stream().noneMatch(e->e.payload() instanceof TownOpened),"history floor");
        ScriptRef script=new ScriptRef("s","role catalogue",ScriptKind.TEENSYVILLE,List.of(new PublicCharacter("catalogue","Public role","townsfolk","ability")));
        command(st,new CreateGame("Cancel me",script));UUID cancelled=game().gameId();command(st,new CancelGame(cancelled,game().revision()));
        check(authority.snapshot(st,town).pinnedGame().isEmpty(),"cancel clears game");
        command(st,new CreateGame("Play",script));UUID gid=game().gameId();
        for(int i=1;i<=5;i++)command(ses(i),new JoinGame(gid));
        command(ses(5),new LeaveGame(gid));command(ses(5),new JoinGame(gid));
        rejected(Code.NOT_AUTHORIZED,()->command(ses(1),new LockGame(gid,game().revision(),5)));
        rejected(Code.STALE_REVISION,()->command(st,new LockGame(gid,0,5)));
        rejected(Code.COUNT_MISMATCH,()->command(st,new LockGame(gid,game().revision(),6)));
        command(st,new LockGame(gid,game().revision(),5));
        List<RoleSpec> roles=List.of(new RoleSpec("PRIVATE-A","Secret A",Team.TOWNSFOLK),new RoleSpec("PRIVATE-B","Secret B",Team.TOWNSFOLK),new RoleSpec("PRIVATE-C","Secret C",Team.TOWNSFOLK),new RoleSpec("PRIVATE-D","Secret D",Team.MINION),new RoleSpec("PRIVATE-E","Secret E",Team.DEMON));
        rejected(Code.BAG_INVALID,()->command(st,new SetBag(gid,game().revision(),null,null)));
        rejected(Code.BAG_INVALID,()->command(st,new SetBag(gid,game().revision(),roles.subList(0,4),null)));
        command(st,new SetBag(gid,game().revision(),roles,null));
        command(st,new ReorderSeats(gid,game().revision(),List.of(uuid(5),uuid(4),uuid(3),uuid(2),uuid(1))));
        command(st,new SetPublicSeatName(gid,game().revision(),uuid(1),"Renamed"));
        check(game().seats().get(0).peerId().equals(uuid(5)) && game().seats().get(4).displayName().equals("Renamed"),"seat order and override");
        command(st,new PublishBag(gid,game().revision()));
        rejected(Code.UNCLAIMED,()->command(st,new StartGame(gid,game().revision())));
        UUID token=game().availableTokens().get(0);long currentEpoch=authority.snapshot(st,town).membershipEpoch();
        // Simultaneous competition for identical slot: at most one reveal.
        var pool=Executors.newFixedThreadPool(5);var start=new CountDownLatch(1);var futures=new ArrayList<Future<Integer>>();
        for(int i=1;i<=5;i++){final int player=i;futures.add(pool.submit(()->{start.await();try{ClaimOutcome claim=authority.claimAndReveal(ses(player),new ClaimRequest(uuid(3000+player),town,currentEpoch,gid,token));try(var reveal=claim.reveal().orElseThrow()){if(reveal.copyRoleId().length==0)throw new AssertionError();}return player;}catch(Failure f){if(f.code()!=Code.TOKEN_UNAVAILABLE)throw f;return 0;}}));}
        start.countDown();int winner=0;for(var f:futures){int p=f.get();if(p>0){check(winner==0,"one winner");winner=p;}}pool.shutdownNow();check(winner>0,"one private reveal");
        ClaimOutcome replay=authority.claimAndReveal(ses(winner),new ClaimRequest(uuid(3000+winner),town,currentEpoch,gid,token));check(replay.reveal().isEmpty(),"no replay payload");
        for(int i=1;i<=5;i++)if(i!=winner){UUID available=game().availableTokens().get(0);try(var reveal=authority.claimAndReveal(ses(i),new ClaimRequest(UUID.randomUUID(),town,currentEpoch,gid,available)).reveal().orElseThrow()){check(reveal.remainingMillis()>0,"fresh reveal");}}
        check(game().availableTokens().isEmpty(),"bag empty");command(st,new StartGame(gid,game().revision()));
        var old=game();command(st,new UpdatePrivateRole(gid,old.revision(),uuid(1),new RoleSpec("PRIVATE-NEW","Changed",Team.DEMON)));check(game().revision()==old.revision(),"private update no event");
        var tr=new PublicCharacter("travel","Traveller","traveller","ability");
        command(st,new AddTraveller(gid,game().revision(),uuid(6),tr,true));check(game().seats().size()==6,"late traveller");
        old=game();command(st,new UpdateTraveller(gid,old.revision(),uuid(6),tr,false));check(game().revision()==old.revision(),"private traveller alignment no event");
        command(st,new UpdateTraveller(gid,game().revision(),uuid(6),new PublicCharacter("travel2","Other","traveller","ability"),false));
        command(st,new RemoveTraveller(gid,game().revision(),uuid(6)));check(game().seats().size()==5,"remove traveller");
        rejected(Code.INVALID_INPUT,()->command(st,new SetSeatStatus(gid,game().revision(),uuid(1),true,true)));
        command(st,new SetSeatStatus(gid,game().revision(),uuid(1),false,true));command(st,new AdvancePhase(gid,game().revision()));check(game().phase()==Phase.DAY,"day");command(st,new AdvancePhase(gid,game().revision()));check(game().phase()==Phase.NIGHT && game().cycle()==2,"night");
        rejected(Code.NOT_AUTHORIZED,()->authority.storytellerSnapshot(ses(1),town,gid));
        for(EventFrame e:authority.catchUp(ses(1),town,0,256).events())check(!e.toString().contains("PRIVATE-"),"public event secret");
        command(st,new FinishGame(gid,game().revision(),Winner.GOOD,true));
        ArchiveView a=authority.snapshot(st,town).archivedGames().get(0);
        check(a.publishedGrim().orElseThrow().stream().anyMatch(r->r.roleId().equals("PRIVATE-NEW")),"explicit published assignment");
        System.out.println(checks+" authority checks passed");
    }
}
