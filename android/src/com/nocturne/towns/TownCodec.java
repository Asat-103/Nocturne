package com.nocturne.towns;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/** Explicit bounded local binary schema. Not a network decoder, native Java serialization, or crypto. */
final class TownCodec {
    private TownCodec(){}
    static final int MAX_ROWS=200_000, MAX_TEXT=1_048_576;
    static void check(boolean condition,String message)throws IOException{if(!condition)throw new IOException(message);}
    static void str(DataOutputStream o,String s)throws IOException{
        if(s==null){o.writeInt(-1);return;}byte[] b=s.getBytes(StandardCharsets.UTF_8);check(b.length<=MAX_TEXT,"Text too large");o.writeInt(b.length);o.write(b);
    }
    static String str(DataInputStream i)throws IOException{
        int n=i.readInt();if(n==-1)return null;check(n>=0&&n<=MAX_TEXT,"Invalid string length");byte[] b=new byte[n];i.readFully(b);return new String(b,StandardCharsets.UTF_8);
    }
    static String required(DataInputStream i)throws IOException{String s=str(i);check(s!=null,"Missing required string");return s;}
    static void uuid(DataOutputStream o,UUID id)throws IOException{o.writeBoolean(id!=null);if(id!=null){o.writeLong(id.getMostSignificantBits());o.writeLong(id.getLeastSignificantBits());}}
    static UUID uuid(DataInputStream i)throws IOException{return i.readBoolean()?new UUID(i.readLong(),i.readLong()):null;}
    static UUID id(DataInputStream i)throws IOException{UUID u=uuid(i);check(u!=null,"Missing required UUID");return u;}
    static void en(DataOutputStream o,Enum<?> e)throws IOException{str(o,e==null?null:e.name());}
    static <E extends Enum<E>> E en(DataInputStream i,Class<E> type)throws IOException{
        String name=str(i);if(name==null)return null;try{return Enum.valueOf(type,name);}catch(IllegalArgumentException e){throw new IOException("Invalid "+type.getSimpleName());}}
    static <E extends Enum<E>> E er(DataInputStream i,Class<E> type)throws IOException{E e=en(i,type);check(e!=null,"Missing enum");return e;}
    static int count(DataInputStream i)throws IOException{int n=i.readInt();check(n>=0&&n<=MAX_ROWS,"Invalid row count");return n;}
    static void rows(DataOutputStream o,int n)throws IOException{check(n>=0&&n<=MAX_ROWS,"Too many rows");o.writeInt(n);}
    static void peer(DataOutputStream o,Peer p)throws IOException{uuid(o,p.id());str(o,p.displayName());}
    static Peer peer(DataInputStream i)throws IOException{return new Peer(id(i),required(i));}
    static void script(DataOutputStream o,ScriptRef s)throws IOException{str(o,s.id());str(o,s.title());en(o,s.kind());rows(o,s.roster().size());for(PublicCharacter c:s.roster()){str(o,c.id());str(o,c.name());str(o,c.team());str(o,c.ability());}}
    static ScriptRef script(DataInputStream i)throws IOException{String id=required(i),name=required(i);ScriptKind kind=er(i,ScriptKind.class);int n=count(i);check(n<=120,"Invalid public roster");List<PublicCharacter> list=new ArrayList<>();for(int k=0;k<n;k++)list.add(new PublicCharacter(required(i),required(i),required(i),required(i)));return new ScriptRef(id,name,kind,list);}
    static void role(DataOutputStream o,RoleSpec r)throws IOException{str(o,r.id());str(o,r.label());en(o,r.team());}
    static RoleSpec role(DataInputStream i)throws IOException{return new RoleSpec(required(i),required(i),er(i,Team.class));}
    static void split(DataOutputStream o,Distribution d)throws IOException{o.writeBoolean(d!=null);if(d!=null){o.writeInt(d.townsfolk());o.writeInt(d.outsiders());o.writeInt(d.minions());o.writeInt(d.demons());o.writeInt(d.travellers());}}
    static Distribution split(DataInputStream i)throws IOException{return i.readBoolean()?new Distribution(i.readInt(),i.readInt(),i.readInt(),i.readInt(),i.readInt()):null;}
    static void member(DataOutputStream o,MemberView m)throws IOException{uuid(o,m.peerId());str(o,m.displayName());o.writeBoolean(m.owner());}
    static MemberView member(DataInputStream i)throws IOException{return new MemberView(id(i),required(i),i.readBoolean());}
    static void seats(DataOutputStream o,List<SeatView> ss)throws IOException{rows(o,ss.size());for(SeatView s:ss){uuid(o,s.peerId());str(o,s.displayName());o.writeBoolean(s.alive());o.writeBoolean(s.deadVoteAvailable());o.writeBoolean(s.claimed());}}
    static List<SeatView> seats(DataInputStream i)throws IOException{int n=count(i);check(n<=20,"Too many seats");List<SeatView> ss=new ArrayList<>();for(int k=0;k<n;k++)ss.add(new SeatView(id(i),required(i),i.readBoolean(),i.readBoolean(),i.readBoolean()));return ss;}
    static void uuids(DataOutputStream o,List<UUID> ids)throws IOException{rows(o,ids.size());for(UUID id:ids)uuid(o,id);}
    static List<UUID> uuids(DataInputStream i)throws IOException{int n=count(i);List<UUID> ids=new ArrayList<>();for(int k=0;k<n;k++)ids.add(id(i));return ids;}
    static void game(DataOutputStream o,GameView g)throws IOException{
        uuid(o,g.gameId());uuid(o,g.storytellerId());str(o,g.title());script(o,g.script());en(o,g.stage());o.writeInt(g.lockedCount());o.writeLong(g.revision());en(o,g.phase());o.writeInt(g.cycle());seats(o,g.seats());uuids(o,g.availableTokens());rows(o,g.slots().size());for(SlotView slot:g.slots()){o.writeInt(slot.number());uuid(o,slot.tokenId());o.writeBoolean(slot.claimed());}
    }
    static GameView game(DataInputStream i)throws IOException{UUID game=id(i),st=id(i);String title=required(i);ScriptRef script=script(i);Stage stage=er(i,Stage.class);int locked=i.readInt();long rev=i.readLong();Phase phase=en(i,Phase.class);int cycle=i.readInt();List<SeatView> seats=seats(i);List<UUID> available=uuids(i);int n=count(i);check(n<=20,"Too many slots");List<SlotView> slots=new ArrayList<>();for(int k=0;k<n;k++)slots.add(new SlotView(i.readInt(),id(i),i.readBoolean()));return new GameView(game,st,title,script,stage,locked,rev,phase,cycle,seats,available,slots);}
    static void archive(DataOutputStream o,ArchiveView a)throws IOException{
        uuid(o,a.gameId());uuid(o,a.storytellerId());str(o,a.title());script(o,a.script());o.writeInt(a.playerCount());o.writeInt(a.finalCycle());en(o,a.winner());seats(o,a.seats());
        o.writeBoolean(a.publishedGrim().isPresent());if(a.publishedGrim().isPresent()){List<PublishedRole> roles=a.publishedGrim().get();rows(o,roles.size());for(PublishedRole r:roles){uuid(o,r.peerId());str(o,r.roleId());str(o,r.roleLabel());en(o,r.team());}}
    }
    static ArchiveView archive(DataInputStream i)throws IOException{
        UUID game=id(i),st=id(i);String title=required(i);ScriptRef script=script(i);int players=i.readInt(),cycle=i.readInt();Winner winner=er(i,Winner.class);List<SeatView> seats=seats(i);Optional<List<PublishedRole>> roles=Optional.empty();
        if(i.readBoolean()){int n=count(i);check(n<=20,"Invalid published role count");List<PublishedRole> x=new ArrayList<>();for(int k=0;k<n;k++)x.add(new PublishedRole(id(i),required(i),required(i),er(i,Team.class)));roles=Optional.of(x);}
        return new ArchiveView(game,st,title,script,players,cycle,winner,seats,roles);
    }
    static void event(DataOutputStream o,EventFrame e)throws IOException{
        uuid(o,e.townId());o.writeLong(e.sequence());o.writeLong(e.membershipEpoch());DurableEvent d=e.payload();
        if(d instanceof TownOpened x){o.writeByte(1);str(o,x.name());member(o,x.owner());}
        else if(d instanceof MemberJoined x){o.writeByte(2);member(o,x.member());}
        else if(d instanceof MemberRemoved x){o.writeByte(3);uuid(o,x.peerId());}
        else if(d instanceof ChatPosted x){o.writeByte(4);uuid(o,x.author());str(o,x.text());}
        else if(d instanceof GameChanged x){o.writeByte(5);en(o,x.kind());game(o,x.game());}
        else if(d instanceof GameArchived x){o.writeByte(6);archive(o,x.archive());}
        else if(d instanceof GameCancelled x){o.writeByte(7);uuid(o,x.gameId());uuid(o,x.storytellerId());str(o,x.title());script(o,x.script());o.writeInt(x.joinedCount());}
        else throw new IOException("Not a durable public event");
    }
    static EventFrame event(DataInputStream i)throws IOException{
        UUID town=id(i);long seq=i.readLong(),epoch=i.readLong();DurableEvent payload;
        switch(i.readUnsignedByte()){
            case 1:payload=new TownOpened(required(i),member(i));break;
            case 2:payload=new MemberJoined(member(i));break;
            case 3:payload=new MemberRemoved(id(i));break;
            case 4:payload=new ChatPosted(id(i),required(i));break;
            case 5:payload=new GameChanged(er(i,Change.class),game(i));break;
            case 6:payload=new GameArchived(archive(i));break;
            case 7:payload=new GameCancelled(id(i),id(i),required(i),script(i),i.readInt());break;
            default:throw new IOException("Unknown durable event");
        }
        return new EventFrame(town,seq,epoch,payload);
    }
    static void town(DataOutputStream o,TownView t)throws IOException{
        uuid(o,t.townId());str(o,t.name());o.writeLong(t.membershipEpoch());o.writeLong(t.sequence());rows(o,t.members().size());for(MemberView m:t.members())member(o,m);
        o.writeBoolean(t.pinnedGame().isPresent());if(t.pinnedGame().isPresent())game(o,t.pinnedGame().get());rows(o,t.archivedGames().size());for(ArchiveView a:t.archivedGames())archive(o,a);
    }
    static TownView town(DataInputStream i)throws IOException{
        UUID id=id(i);String name=required(i);long epoch=i.readLong(),seq=i.readLong();int n=count(i);List<MemberView> members=new ArrayList<>();for(int k=0;k<n;k++)members.add(member(i));
        Optional<GameView> game=i.readBoolean()?Optional.of(game(i)):Optional.empty();n=count(i);List<ArchiveView> archives=new ArrayList<>();for(int k=0;k<n;k++)archives.add(archive(i));return new TownView(id,name,epoch,seq,members,game,archives);
    }
    static void reply(DataOutputStream o,Reply r)throws IOException{
        if(r==null){o.writeByte(0);}
        else if(r instanceof TownCreated x){o.writeByte(1);uuid(o,x.townId());o.writeLong(x.sequence());o.writeLong(x.membershipEpoch());}
        else if(r instanceof Invitation x){o.writeByte(2);uuid(o,x.townId());uuid(o,x.inviteId());uuid(o,x.intendedPeer());}
        else if(r instanceof Receipt x){o.writeByte(3);o.writeLong(x.sequence());o.writeLong(x.membershipEpoch());uuid(o,x.gameId());o.writeLong(x.revision());}
        else if(r instanceof Claimed x){o.writeByte(4);uuid(o,x.gameId());uuid(o,x.tokenId());o.writeLong(x.sequence());o.writeLong(x.membershipEpoch());o.writeLong(x.revision());}
        else throw new IOException("Unexpected replay reply");
    }
    static Reply reply(DataInputStream i)throws IOException{
        switch(i.readUnsignedByte()){
            case 0:return null;
            case 1:return new TownCreated(id(i),i.readLong(),i.readLong());
            case 2:return new Invitation(id(i),id(i),id(i));
            case 3:return new Receipt(i.readLong(),i.readLong(),uuid(i),i.readLong());
            case 4:return new Claimed(id(i),id(i),i.readLong(),i.readLong(),i.readLong());
            default:throw new IOException("Unknown replay reply");
        }
    }
    static void stamp(DataOutputStream o,AuthorityStamp s)throws IOException{uuid(o,s.authorityId());o.writeLong(s.generation());uuid(o,s.hostSession());}
    static AuthorityStamp stamp(DataInputStream i)throws IOException{return new AuthorityStamp(id(i),i.readLong(),id(i));}
    /** Only the role-free outgoing chat queue is restorable by a player. */
    static void outgoingChat(DataOutputStream o,Request r)throws IOException{
        check(r.command() instanceof SendChat,"Only chat may be queued");uuid(o,r.requestId());uuid(o,r.townId());o.writeLong(r.membershipEpoch());str(o,((SendChat)r.command()).text());
    }
    static Request outgoingChat(DataInputStream i)throws IOException{return new Request(id(i),id(i),i.readLong(),new SendChat(required(i)));}
    static String digest(Object envelope){
        try{ByteArrayOutputStream b=new ByteArrayOutputStream();try(DataOutputStream o=new DataOutputStream(b)){
            if(envelope instanceof Request r){o.writeByte(1);uuid(o,r.requestId());uuid(o,r.townId());o.writeLong(r.membershipEpoch());command(o,r.command());}
            else if(envelope instanceof ClaimRequest r){o.writeByte(2);uuid(o,r.requestId());uuid(o,r.townId());o.writeLong(r.membershipEpoch());uuid(o,r.gameId());uuid(o,r.tokenId());}
            else throw new IOException("Unexpected request");
        }return hex(MessageDigest.getInstance("SHA-256").digest(b.toByteArray()));}
        catch(Exception e){throw new IllegalStateException("Unable to fingerprint typed request",e);}
    }
    static String hex(byte[] data){StringBuilder s=new StringBuilder(data.length*2);for(byte b:data){s.append(Character.forDigit((b>>>4)&15,16));s.append(Character.forDigit(b&15,16));}return s.toString();}
    private static void command(DataOutputStream o,Command c)throws IOException{
        if(c instanceof CreateTown x){o.writeByte(1);str(o,x.name());}
        else if(c instanceof InviteMember x){o.writeByte(2);uuid(o,x.peerId());}
        else if(c instanceof AcceptInvite x){o.writeByte(3);uuid(o,x.inviteId());}
        else if(c instanceof RemoveMember x){o.writeByte(4);uuid(o,x.peerId());}
        else if(c instanceof SendChat x){o.writeByte(5);str(o,x.text());}
        else if(c instanceof CreateGame x){o.writeByte(6);str(o,x.title());o.writeBoolean(x.script()!=null);if(x.script()!=null)script(o,x.script());}
        else if(c instanceof JoinGame x){o.writeByte(7);uuid(o,x.gameId());}
        else if(c instanceof LeaveGame x){o.writeByte(8);uuid(o,x.gameId());}
        else if(c instanceof LockGame x){o.writeByte(9);uuid(o,x.gameId());o.writeLong(x.expectedRevision());o.writeInt(x.count());}
        else if(c instanceof SetBag x){o.writeByte(10);uuid(o,x.gameId());o.writeLong(x.expectedRevision());if(x.roles()==null)o.writeInt(-1);else{rows(o,x.roles().size());for(RoleSpec r:x.roles())role(o,r);}str(o,x.adjustmentReason());}
        else if(c instanceof PublishBag x){o.writeByte(11);uuid(o,x.gameId());o.writeLong(x.expectedRevision());}
        else if(c instanceof ClaimToken x){o.writeByte(12);uuid(o,x.gameId());uuid(o,x.tokenId());}
        else if(c instanceof StartGame x){o.writeByte(13);uuid(o,x.gameId());o.writeLong(x.expectedRevision());}
        else if(c instanceof ReorderSeats x){o.writeByte(14);uuid(o,x.gameId());o.writeLong(x.expectedRevision());if(x.seatOrder()==null)o.writeInt(-1);else uuids(o,x.seatOrder());}
        else if(c instanceof AdvancePhase x){o.writeByte(15);uuid(o,x.gameId());o.writeLong(x.expectedRevision());}
        else if(c instanceof SetSeatStatus x){o.writeByte(16);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());o.writeBoolean(x.alive());o.writeBoolean(x.deadVoteAvailable());}
        else if(c instanceof FinishGame x){o.writeByte(17);uuid(o,x.gameId());o.writeLong(x.expectedRevision());en(o,x.winner());o.writeBoolean(x.publishGrim());}
        else if(c instanceof CancelGame x){o.writeByte(18);uuid(o,x.gameId());o.writeLong(x.expectedRevision());}
        else if(c instanceof SetPrivateBag x){o.writeByte(19);uuid(o,x.gameId());o.writeLong(x.expectedRevision());if(x.entries()==null)o.writeInt(-1);else{rows(o,x.entries().size());for(BagEntry entry:x.entries()){role(o,entry.actual());role(o,entry.shown());}}str(o,x.adjustmentReason());}
        else if(c instanceof UpdatePrivateRole x){o.writeByte(20);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());role(o,x.actual());}
        else if(c instanceof SetPublicPhase x){o.writeByte(21);uuid(o,x.gameId());o.writeLong(x.expectedRevision());en(o,x.phase());o.writeInt(x.cycle());}
        else if(c instanceof SetPublicSeatName x){o.writeByte(22);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());str(o,x.name());}
        else if(c instanceof AddTraveller x){o.writeByte(23);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());o.writeBoolean(x.character()!=null);if(x.character()!=null){str(o,x.character().id());str(o,x.character().name());str(o,x.character().team());str(o,x.character().ability());}o.writeBoolean(x.evil());}
        else if(c instanceof RemoveTraveller x){o.writeByte(24);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());}
        else if(c instanceof UpdateTraveller x){o.writeByte(25);uuid(o,x.gameId());o.writeLong(x.expectedRevision());uuid(o,x.peerId());o.writeBoolean(x.character()!=null);if(x.character()!=null){str(o,x.character().id());str(o,x.character().name());str(o,x.character().team());str(o,x.character().ability());}o.writeBoolean(x.evil());}
        else throw new IOException("Unknown command");
    }
}
