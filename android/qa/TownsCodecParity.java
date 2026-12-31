package com.nocturne.towns;

import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import static com.nocturne.towns.TownProtocol.*;

/** Stable fixtures exercise every command fingerprint and public binary discriminator. */
public final class TownsCodecParity {
    interface Writer { void write(DataOutputStream o) throws Exception; }
    interface Reader { Object read(DataInputStream i) throws Exception; }
    static int checks=0;
    static UUID u(long n){return new UUID(0x123456789abcdef0L,n);}
    static byte[] encode(Writer w)throws Exception{var b=new ByteArrayOutputStream();try(var o=new DataOutputStream(b)){w.write(o);}return b.toByteArray();}
    static void eq(boolean v,String message){if(!v)throw new AssertionError(message);checks++;}
    static void round(Writer w, Reader r,Object expected,MessageDigest d)throws Exception{
        byte[] bytes=encode(w);d.update(bytes);try(var i=new DataInputStream(new ByteArrayInputStream(bytes))){eq(Objects.equals(expected,r.read(i)),"roundtrip "+expected);eq(i.read()==-1,"trailing bytes");}
    }
    static void invalid(byte[] b, Reader r)throws Exception{try(var i=new DataInputStream(new ByteArrayInputStream(b))){try{r.read(i);throw new AssertionError("accepted malformed data");}catch(IOException expected){checks++;}}}
    public static void main(String[] a)throws Exception{
        var d=MessageDigest.getInstance("SHA-256");
        var g=u(3);var p=u(4);var token=u(5);var t=u(2);
        var role=new RoleSpec("private actual","Private ✓",Team.OUTSIDER);var shown=new RoleSpec("private shown","Other",Team.TOWNSFOLK);
        var traveller=new PublicCharacter("tr","Travelling","traveller","Test\nability");
        var script=new ScriptRef("s","Town's test",ScriptKind.FULL,List.of(traveller,new PublicCharacter("a","Role","townsfolk","ability")));
        List<Command> cmds=List.of(new CreateTown(" ß "),new InviteMember(p),new AcceptInvite(token),new RemoveMember(p),new SendChat("مرحبا\nதமிழ்"),new CreateGame("test",script),new JoinGame(g),new LeaveGame(g),new LockGame(g,42,5),new SetBag(g,42,List.of(role),"reason"),new PublishBag(g,42),new ClaimToken(g,token),new StartGame(g,42),new ReorderSeats(g,42,List.of(p,u(6))),new AdvancePhase(g,42),new SetSeatStatus(g,42,p,false,true),new FinishGame(g,42,Winner.EVIL,true),new CancelGame(g,42),new SetPrivateBag(g,42,List.of(new BagEntry(role,shown)),"why"),new UpdatePrivateRole(g,42,p,role),new SetPublicPhase(g,42,Phase.DAY,7),new SetPublicSeatName(g,42,p,"Renamed"),new AddTraveller(g,42,p,traveller,true),new RemoveTraveller(g,42,p),new UpdateTraveller(g,42,p,traveller,false),new SetBag(g,42,null,null),new SetPrivateBag(g,42,null,null),new CreateGame(null,null),new ReorderSeats(g,42,null),new AddTraveller(g,42,null,null,true),new UpdateTraveller(g,42,null,null,false),new SetPublicPhase(g,42,null,0),new FinishGame(g,42,null,false));
        for(int k=0;k<cmds.size();k++){String hex=TownCodec.digest(new Request(u(k),t,9,cmds.get(k)));eq(hex.matches("[0-9a-f]{64}"),"digest");d.update(hex.getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
        d.update(TownCodec.digest(new ClaimRequest(u(100),t,9,g,token)).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        for(Object bad:Arrays.asList(null,"not a request",new Request(u(0),t,0,null)))try{TownCodec.digest(bad);throw new AssertionError("invalid fingerprint accepted");}catch(IllegalStateException expected){checks++;}
        var seat=new SeatView(p,"Pat",false,true,true);var member=new MemberView(p,"Pat",false);
        var game=new GameView(g,p,"name",script,Stage.DRAWING,5,99,null,0,List.of(seat),List.of(token),List.of(new SlotView(1,token,false)));
        var emptyArchive=new ArchiveView(g,p,"name",script,5,3,Winner.GOOD,List.of(seat),Optional.empty());
        var publicArchive=new ArchiveView(g,p,"name",script,5,3,Winner.GOOD,List.of(seat),Optional.of(List.of(new PublishedRole(p,role.id(),role.label(),role.team()))));
        for(DurableEvent e:List.of(new TownOpened("town",member),new MemberJoined(member),new MemberRemoved(p),new ChatPosted(p,"chat"),new GameChanged(Change.BAG_PUBLISHED,game),new GameArchived(emptyArchive),new GameArchived(publicArchive),new GameCancelled(g,p,"name",script,5))){
            var frame=new EventFrame(t,123,7,e);round(o->TownCodec.event(o,frame),TownCodec::event,frame,d);
        }
        for(Reply r:Arrays.asList(null,new TownCreated(t,123,2),new Invitation(t,u(99),p),new Receipt(123,2,null,0),new Claimed(g,token,123,2,12)))round(o->TownCodec.reply(o,r),TownCodec::reply,r,d);
        var town=new TownView(t,"town",7,123,List.of(member),Optional.of(game),List.of(emptyArchive,publicArchive));
        round(o->TownCodec.town(o,town),TownCodec::town,town,d);
        round(o->TownCodec.stamp(o,new AuthorityStamp(u(50),22,u(51))),TownCodec::stamp,new AuthorityStamp(u(50),22,u(51)),d);
        var req=new Request(u(90),t,7,new SendChat("queued"));round(o->TownCodec.outgoingChat(o,req),TownCodec::outgoingChat,req,d);
        round(o->TownCodec.str(o,null),TownCodec::str,null,d);
        round(o->TownCodec.str(o,"\u0000தமிழ்"),TownCodec::str,"\u0000தமிழ்",d);
        invalid(encode(o->o.writeInt(-2)),TownCodec::str);
        invalid(encode(o->o.writeInt(1_048_577)),TownCodec::str);
        invalid(encode(o->{o.writeInt(4);o.writeByte(1);}),TownCodec::str);
        invalid(encode(o->o.writeInt(200_001)),TownCodec::count);
        invalid(new byte[]{127},TownCodec::reply);
        invalid(encode(o->TownCodec.str(o,"UNKNOWN")),i->TownCodec.er(i,Team.class));
        invalid(encode(o->TownCodec.str(o,null)),TownCodec::required);
        invalid(encode(o->TownCodec.uuid(o,null)),TownCodec::id);
        System.out.println(checks+" codec checks; digest="+TownCodec.hex(d.digest()));
    }
}
