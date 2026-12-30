package com.nocturne.towns;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import static com.nocturne.towns.TownProtocol.*;

/** Versioned bounded JSON outer envelope. Payload is explicit typed binary, GZIP then URL Base64
 * chunked for 4096-byte SimpleX text cap. No caller/claimed sender field; authenticated route is
 * supplied separately by the trusted transport. SetBag/PrivateGrim are not wire payload types.
 */
final class RemoteWire {
    static final String PREFIX="NOCTURNE1:";
    enum Kind { SYNC,SNAPSHOT,EVENT,COMMAND,CLAIM,REPLY,DISCOVER,HOST,NEARBY_ARCHIVE }
    static final int CHUNK_BYTES=2100, MAX_COMPRESSED=512*1024, MAX_PLAIN=2*1024*1024, MAX_PARTS=250;
    record Message(Kind kind,UUID mid,UUID town,AuthorityStamp stamp,String target,byte[] body){}
    static byte[] completedArchive(ArchiveView archive)throws Exception{SocialArchiveStore.validate(archive);return body(o->TownCodec.archive(o,archive));}
    static ArchiveView completedArchive(byte[] data)throws Exception{ArchiveView a=read(data,TownCodec::archive);SocialArchiveStore.validate(a);return a;}
    record HostNotice(UUID gameId,String title,Stage stage){}
    static byte[] hostNotice(GameView g)throws Exception{return body(o->{TownCodec.uuid(o,g==null?null:g.gameId());TownCodec.str(o,g==null?null:g.title());TownCodec.en(o,g==null?null:g.stage());});}
    static HostNotice hostNotice(byte[] data)throws Exception{return read(data,i->new HostNotice(TownCodec.uuid(i),TownCodec.str(i),TownCodec.en(i,Stage.class)));}
    record Snapshot(TownView view,long floor,long cursor,long head,List<EventFrame> events){}
    record Claim(ClaimRequest request,byte[] recipientKey){}
    record Response(UUID request,Reply receipt,Code error,byte[] sealed,EventFrame update){}
    interface Writer{void write(DataOutputStream out)throws Exception;}
    interface Reader<T>{T read(DataInputStream in)throws Exception;}
    static byte[] body(Writer write)throws Exception{ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(bytes)){write.write(out);}if(bytes.size()>MAX_PLAIN)throw new IOException("Envelope too large");return bytes.toByteArray();}
    static <T>T read(byte[] body,Reader<T> read)throws Exception{try(DataInputStream i=new DataInputStream(new ByteArrayInputStream(body))){T result=read.read(i);if(i.read()!=-1)throw new IOException("Trailing payload");return result;}}
    static byte[] sync(long cursor)throws Exception{return body(out->out.writeLong(cursor));}
    static long sync(byte[] data)throws Exception{return read(data,DataInputStream::readLong);}
    static byte[] snapshot(TownView view,CatchUp catchUp)throws Exception{return body(o->{TownCodec.town(o,view);o.writeLong(catchUp.earliestVisibleSequence());o.writeLong(catchUp.nextCursor());o.writeLong(catchUp.headSequence());TownCodec.rows(o,catchUp.events().size());for(EventFrame frame:catchUp.events())TownCodec.event(o,frame);});}
    static Snapshot snapshot(byte[] data)throws Exception{return read(data,i->{TownView v=TownCodec.town(i);long floor=i.readLong(),cursor=i.readLong(),head=i.readLong();int n=TownCodec.count(i);TownCodec.check(n<=256,"Oversize sync page");List<EventFrame> frames=new ArrayList<>();for(int k=0;k<n;k++)frames.add(TownCodec.event(i));return new Snapshot(v,floor,cursor,head,frames);});}
    static byte[] event(EventFrame frame)throws Exception{return body(o->TownCodec.event(o,frame));}
    static EventFrame event(byte[] data)throws Exception{return read(data,TownCodec::event);}
    static byte[] command(Request r)throws Exception{return body(o->{TownCodec.uuid(o,r.requestId());TownCodec.uuid(o,r.townId());o.writeLong(r.membershipEpoch());
        if(r.command() instanceof JoinGame x){o.writeByte(1);TownCodec.uuid(o,x.gameId());}
        else if(r.command() instanceof LeaveGame x){o.writeByte(2);TownCodec.uuid(o,x.gameId());}
        else throw new IOException("Remote command not allowed");
    });}
    static Request command(byte[] data)throws Exception{return read(data,i->{UUID req=TownCodec.id(i),town=TownCodec.id(i);long epoch=i.readLong();int type=i.readUnsignedByte();UUID game=TownCodec.id(i);Command cmd;if(type==1)cmd=new JoinGame(game);else if(type==2)cmd=new LeaveGame(game);else throw new IOException("Remote command not allowed");return new Request(req,town,epoch,cmd);});}
    static byte[] claim(ClaimRequest r,byte[] key)throws Exception{return body(o->{TownCodec.uuid(o,r.requestId());TownCodec.uuid(o,r.townId());o.writeLong(r.membershipEpoch());TownCodec.uuid(o,r.gameId());TownCodec.uuid(o,r.tokenId());bytes(o,key,600);});}
    static Claim claim(byte[] data)throws Exception{return read(data,i->new Claim(new ClaimRequest(TownCodec.id(i),TownCodec.id(i),i.readLong(),TownCodec.id(i),TownCodec.id(i)),bytes(i,600)));}
    static byte[] reply(UUID request,Reply receipt,Code error,byte[] sealed)throws Exception{return reply(request,receipt,error,sealed,null);}
    static byte[] reply(UUID request,Reply receipt,Code error,byte[] sealed,EventFrame update)throws Exception{return body(o->{TownCodec.uuid(o,request);if(receipt!=null&&!(receipt instanceof Receipt)&&!(receipt instanceof Claimed))throw new IOException("Private reply not allowed");TownCodec.reply(o,receipt);TownCodec.en(o,error);bytes(o,sealed,256);o.writeBoolean(update!=null);if(update!=null)TownCodec.event(o,update);});}
    static Response reply(byte[] data)throws Exception{return read(data,i->{UUID id=TownCodec.id(i);Reply rep=TownCodec.reply(i);if(rep!=null&&!(rep instanceof Receipt)&&!(rep instanceof Claimed))throw new IOException("Private reply not allowed");Code error=TownCodec.en(i,Code.class);byte[] sealed=bytes(i,256);if((rep==null)==(error==null)||sealed!=null&&!(rep instanceof Claimed))throw new IOException("Invalid response");EventFrame update=i.readBoolean()?TownCodec.event(i):null;return new Response(id,rep,error,sealed,update);});}
    private static void bytes(DataOutputStream o,byte[] b,int max)throws IOException{if(b==null){o.writeInt(-1);return;}if(b.length>max)throw new IOException("Oversize bytes");o.writeInt(b.length);o.write(b);}
    private static byte[] bytes(DataInputStream i,int max)throws IOException{int n=i.readInt();if(n==-1)return null;if(n<0||n>max)throw new IOException("Oversize bytes");byte[] b=new byte[n];i.readFully(b);return b;}
    static List<String> packets(Message msg)throws Exception{
        if(msg.target()!=null&&msg.target().length()>256)throw new IOException("Target too long");
        byte[] compressed=compress(msg.body());if(compressed.length>MAX_COMPRESSED)throw new IOException("Compressed envelope too large");
        int count=Math.max(1,(compressed.length+CHUNK_BYTES-1)/CHUNK_BYTES);if(count>MAX_PARTS)throw new IOException("Too many chunks");
        String digest=TownCodec.hex(MessageDigest.getInstance("SHA-256").digest(compressed));List<String> packets=new ArrayList<>();
        for(int k=0;k<count;k++){
            int from=k*CHUNK_BYTES,to=Math.min(compressed.length,from+CHUNK_BYTES);
            JSONObject o=new JSONObject().put("v",1).put("kind",msg.kind().name()).put("mid",msg.mid().toString())
                .put("town",msg.town()==null?"":msg.town().toString()).put("target",msg.target()==null?"":msg.target())
                .put("part",k).put("parts",count).put("total",compressed.length).put("sha256",digest)
                .put("data",Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOfRange(compressed,from,to)));
            if(msg.stamp()!=null)o.put("authority",msg.stamp().authorityId().toString()).put("generation",msg.stamp().generation()).put("session",msg.stamp().hostSession().toString());
            String encoded=PREFIX+o.toString();if(encoded.getBytes(StandardCharsets.UTF_8).length>4096)throw new IOException("Packet exceeds transport cap");packets.add(encoded);
        }return packets;
    }
    private static byte[] compress(byte[] plain)throws IOException{
        if(plain==null||plain.length>MAX_PLAIN)throw new IOException("Payload too large");ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(GZIPOutputStream gzip=new GZIPOutputStream(bytes)){gzip.write(plain);}return bytes.toByteArray();
    }
    private static byte[] decompress(byte[] data)throws IOException{
        try(GZIPInputStream gz=new GZIPInputStream(new ByteArrayInputStream(data));ByteArrayOutputStream result=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=gz.read(buf))!=-1){if(result.size()+n>MAX_PLAIN)throw new IOException("Inflated payload too large");result.write(buf,0,n);}return result.toByteArray();
        }
    }
    /** Per-authenticated route/peer bounded assembly; never merge chunks from different actual senders. */
    static final class Assembler {
        private record Header(Kind kind,UUID mid,UUID town,AuthorityStamp stamp,String target,int count,int total,String digest){}
        private record Key(String verifiedRoute,UUID mid){}
        private static final class Parts{final Header header;final long until;final byte[][] data;int have;Parts(Header h){header=h;until=System.nanoTime()+30_000_000_000L;data=new byte[h.count][];}}
        private final Map<Key,Parts> pending=new LinkedHashMap<>();
        synchronized Optional<Message> accept(String verifiedRoute,String packet)throws Exception{
            if(verifiedRoute==null||verifiedRoute.length()>600||packet==null||!packet.startsWith(PREFIX)||packet.getBytes(StandardCharsets.UTF_8).length>4096)throw new IOException("Invalid route/packet");
            JSONObject j=new JSONObject(packet.substring(PREFIX.length()));if(j.getInt("v")!=1)throw new IOException("Wrong version");Kind kind=Kind.valueOf(j.getString("kind"));UUID mid=UUID.fromString(j.getString("mid"));
            String townText=j.getString("town"),target=j.getString("target");UUID town=townText.isEmpty()?null:UUID.fromString(townText);if(target.length()>256)throw new IOException("Bad target");
            AuthorityStamp stamp=null;if(j.has("authority")){stamp=new AuthorityStamp(UUID.fromString(j.getString("authority")),j.getLong("generation"),UUID.fromString(j.getString("session")));if(stamp.generation()<1)throw new IOException("Bad host stamp");}
            int part=j.getInt("part"),count=j.getInt("parts"),total=j.getInt("total");String digest=j.getString("sha256");
            if(count<1||count>MAX_PARTS||part<0||part>=count||total<1||total>MAX_COMPRESSED||count!=(total+CHUNK_BYTES-1)/CHUNK_BYTES||!digest.matches("[0-9a-f]{64}"))throw new IOException("Bad chunk metadata");
            byte[] content=Base64.getUrlDecoder().decode(j.getString("data"));if(content.length!=Math.min(CHUNK_BYTES,total-part*CHUNK_BYTES))throw new IOException("Bad chunk size");
            pending.entrySet().removeIf(e->e.getValue().until-System.nanoTime()<=0);Key key=new Key(verifiedRoute,mid);Header header=new Header(kind,mid,town,stamp,target,count,total,digest);
            Parts parts=pending.get(key);if(parts==null){if(pending.size()>=32)throw new IOException("Too many chunk assemblies");parts=new Parts(header);pending.put(key,parts);}
            if(!parts.header.equals(header)){pending.remove(key);throw new IOException("Conflicting chunk metadata");}
            if(parts.data[part]!=null){if(!Arrays.equals(parts.data[part],content)){pending.remove(key);throw new IOException("Conflicting duplicate chunk");}return Optional.empty();}
            parts.data[part]=content;parts.have++;if(parts.have<count)return Optional.empty();pending.remove(key);
            ByteArrayOutputStream all=new ByteArrayOutputStream(total);for(byte[] b:parts.data)all.write(b);byte[] compressed=all.toByteArray();if(!digest.equals(TownCodec.hex(MessageDigest.getInstance("SHA-256").digest(compressed))))throw new IOException("Chunk digest mismatch");
            return Optional.of(new Message(kind,mid,town,stamp,target,decompress(compressed)));
        }
    }
}
