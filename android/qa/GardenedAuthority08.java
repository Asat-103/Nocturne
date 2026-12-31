package com.nocturne.towns;

import java.io.*;
import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/** Test private reservations, selected-slot independence, replay and partial persistence. */
public final class GardenedAuthority08 {
    static int checks;
    static UUID id(int i){return new UUID(23,i);}
    static Session s(int i){return new Session(id(i));}
    static final AuthVerifier auth=session->new Peer(session.handle(),"Peer "+session.handle().getLeastSignificantBits());
    static TownAuthority a=new TownAuthority(auth); static UUID t,g;
    static void ok(boolean v,String msg){if(!v)throw new AssertionError(msg);checks++;}
    static Reply cmd(Session who,Command c){return a.submit(who,new Request(UUID.randomUUID(),t,a.snapshot(who,t).membershipEpoch(),c));}
    static GameView view(){return a.snapshot(s(0),t).pinnedGame().orElseThrow();}
    static void rejects(Code code,Runnable test){try{test.run();throw new AssertionError("not rejected");}catch(Failure f){ok(f.code()==code,"wrong failure "+f.code());}}
    static void restore()throws Exception{ByteArrayOutputStream bytes=new ByteArrayOutputStream();a.writeBody(new DataOutputStream(bytes));a=TownAuthority.readBody(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())),auth);}
    public static void main(String[] args)throws Exception{
        t=((TownCreated)a.submit(s(0),new Request(UUID.randomUUID(),null,0,new CreateTown("Garden")))).townId();
        for(int i=1;i<=5;i++){Invitation in=(Invitation)cmd(s(0),new InviteMember(id(i)));a.submit(s(i),new Request(UUID.randomUUID(),t,0,new AcceptInvite(in.inviteId())));}
        cmd(s(0),new CreateGame("Private round",new ScriptRef("fixture","Test",ScriptKind.FULL,List.of())));
        g=view().gameId();for(int i=1;i<=5;i++)cmd(s(i),new JoinGame(g));cmd(s(0),new LockGame(g,view().revision(),5));
        ArrayList<BagEntry> bag=new ArrayList<>();ArrayList<UUID> seats=new ArrayList<>();Team[] teams={Team.TOWNSFOLK,Team.TOWNSFOLK,Team.TOWNSFOLK,Team.MINION,Team.DEMON};
        for(int i=1;i<=5;i++){seats.add(id(i));bag.add(new BagEntry(new RoleSpec("private"+i,"Actual "+i,teams[i-1]),new RoleSpec("shown"+i,"Shown "+i,teams[i-1])));}
        long revision=view().revision();rejects(Code.NOT_AUTHORIZED,()->cmd(s(1),new PublishGardenedBag(g,revision,seats,bag,"")));
        rejects(Code.BAG_INVALID,()->cmd(s(0),new PublishGardenedBag(g,revision,List.of(id(1),id(1),id(2),id(3),id(4)),bag,"")));
        ok(view().revision()==revision&&view().stage()==Stage.LOCKED,"rejected atomically");
        cmd(s(0),new PublishGardenedBag(g,view().revision(),seats,bag,""));
        List<UUID> slots=new ArrayList<>(view().availableTokens());ok(slots.size()==5,"all slots visible");
        long epoch=a.snapshot(s(0),t).membershipEpoch();
        for(int i:new int[]{4,1,5,2,3}){
            UUID clicked=slots.remove(slots.size()-1);
            ClaimRequest request=new ClaimRequest(UUID.randomUUID(),t,epoch,g,clicked);
            ClaimOutcome out=a.claimAndReveal(s(i),request);
            try(var reveal=out.reveal().orElseThrow()){ok(new String(reveal.copyRoleId()).equals("shown"+i),"guest gets assigned shown role");ok(reveal.remainingMillis()>0&&reveal.remainingMillis()<=7000,"limited reveal");}
            ok(a.claimAndReveal(s(i),request).reveal().isEmpty(),"replay role absent");
            int peer=i;rejects(Code.ALREADY_CLAIMED,()->a.claimAndReveal(s(peer),new ClaimRequest(UUID.randomUUID(),t,epoch,g,clicked)));
            for(EventFrame e:a.catchUp(s(i),t,0,256).events())ok(!e.toString().contains("private")&&!e.toString().contains("shown"),"no secret event");
            restore();ok(view().availableTokens().size()==slots.size(),"persist partial assignments");
        }
        ok(view().availableTokens().isEmpty(),"all five claimed");for(PrivateSeat seat:a.storytellerSnapshot(s(0),t,g).assigned())ok(seat.role().id().equals("private"+seat.peerId().getLeastSignificantBits()),"actual assigned role");
        cmd(s(0),new StartGame(g,view().revision()));cmd(s(0),new FinishGame(g,view().revision(),Winner.GOOD,false));ok(a.snapshot(s(0),t).archivedGames().get(0).publishedGrim().isEmpty(),"private archive");
        System.out.println("Gardener: "+checks+" authority checks");
    }
}
