package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import org.json.JSONObject
import java.io.*
import java.security.MessageDigest
import java.util.Base64
import java.util.Optional
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Bounded versioned JSON envelope. Actual sender identity comes only from authenticated transport. */
object RemoteWire {
    const val PREFIX="NOCTURNE1:"
    const val CHUNK_BYTES=2100;const val MAX_COMPRESSED=512*1024;const val MAX_PLAIN=2*1024*1024;const val MAX_PARTS=250
    enum class Kind { SYNC,SNAPSHOT,EVENT,COMMAND,CLAIM,REPLY,DISCOVER,HOST,NEARBY_ARCHIVE }
    @JvmRecord data class Message(val kind:Kind,val mid:UUID,val town:UUID?,val stamp:AuthorityStamp?,val target:String?,val body:ByteArray?){override fun toString()="Message[kind=$kind, mid=$mid, town=$town, body=private]"}
    @JvmRecord data class HostNotice(val gameId:UUID?,val title:String?,val stage:Stage?)
    @JvmRecord data class Snapshot(val view:TownView,val floor:Long,val cursor:Long,val head:Long,val events:List<EventFrame>)
    @JvmRecord data class Claim(val request:ClaimRequest,val recipientKey:ByteArray?){override fun toString()="Claim[request=$request, recipientKey=private]"}
    @JvmRecord data class Response(val request:UUID,val receipt:Reply?,val error:Code?,val sealed:ByteArray?,val update:EventFrame?){override fun toString()="Response[request=$request, receipt=$receipt, error=$error, sealed=private, update=$update]"}
    fun interface Writer{@Throws(Exception::class) fun write(out:DataOutputStream)}
    fun interface Reader<T>{@Throws(Exception::class) fun read(input:DataInputStream):T}
    @JvmStatic @Throws(Exception::class) fun body(write:Writer):ByteArray{
        val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{write.write(it)}
        if(bytes.size()>MAX_PLAIN)throw IOException("Envelope too large");return bytes.toByteArray()
    }
    @JvmStatic @Throws(Exception::class) fun <T> read(body:ByteArray,read:Reader<T>):T=DataInputStream(ByteArrayInputStream(body)).use{i->
        val result=read.read(i);if(i.read()!=-1)throw IOException("Trailing payload");result
    }
    @JvmStatic @Throws(Exception::class) fun completedArchive(archive:ArchiveView):ByteArray{SocialArchiveStore.validate(archive);return body{TownCodec.archive(it,archive)}}
    @JvmStatic @Throws(Exception::class) fun completedArchive(data:ByteArray):ArchiveView=read(data){TownCodec.archive(it)}.also{SocialArchiveStore.validate(it)}
    @JvmStatic @Throws(Exception::class) fun hostNotice(g:GameView?)=body{TownCodec.uuid(it,g?.gameId());TownCodec.str(it,g?.title());TownCodec.en(it,g?.stage())}
    @JvmStatic @Throws(Exception::class) fun hostNotice(data:ByteArray)=read(data){HostNotice(TownCodec.uuid(it),TownCodec.str(it),TownCodec.en(it,Stage::class.java))}
    @JvmStatic @Throws(Exception::class) fun sync(cursor:Long)=body{it.writeLong(cursor)}
    @JvmStatic @Throws(Exception::class) fun sync(data:ByteArray)=read(data){it.readLong()}
    @JvmStatic @Throws(Exception::class) fun snapshot(view:TownView,catchUp:CatchUp)=body{o->
        TownCodec.town(o,view);o.writeLong(catchUp.earliestVisibleSequence());o.writeLong(catchUp.nextCursor());o.writeLong(catchUp.headSequence());TownCodec.rows(o,catchUp.events().size);for(frame in catchUp.events())TownCodec.event(o,frame)
    }
    @JvmStatic @Throws(Exception::class) fun snapshot(data:ByteArray)=read(data){i->
        val v=TownCodec.town(i);val floor=i.readLong();val cursor=i.readLong();val head=i.readLong();val n=TownCodec.count(i);TownCodec.check(n<=256,"Oversize sync page");val frames=ArrayList<EventFrame>();repeat(n){frames.add(TownCodec.event(i))};Snapshot(v,floor,cursor,head,frames)
    }
    @JvmStatic @Throws(Exception::class) fun event(frame:EventFrame)=body{TownCodec.event(it,frame)}
    @JvmStatic @Throws(Exception::class) fun event(data:ByteArray)=read(data){TownCodec.event(it)}
    @JvmStatic @Throws(Exception::class) fun command(r:Request)=body{o->
        TownCodec.uuid(o,r.requestId());TownCodec.uuid(o,r.townId());o.writeLong(r.membershipEpoch())
        when(val cmd=r.command()){is JoinGame->{o.writeByte(1);TownCodec.uuid(o,cmd.gameId())};is LeaveGame->{o.writeByte(2);TownCodec.uuid(o,cmd.gameId())};else->throw IOException("Remote command not allowed")}
    }
    @JvmStatic @Throws(Exception::class) fun command(data:ByteArray)=read(data){i->
        val req=TownCodec.id(i);val town=TownCodec.id(i);val epoch=i.readLong();val type=i.readUnsignedByte();val game=TownCodec.id(i)
        val cmd=when(type){1->JoinGame(game);2->LeaveGame(game);else->throw IOException("Remote command not allowed")};Request(req,town,epoch,cmd)
    }
    @JvmStatic @Throws(Exception::class) fun claim(r:ClaimRequest,key:ByteArray?)=body{o->
        TownCodec.uuid(o,r.requestId());TownCodec.uuid(o,r.townId());o.writeLong(r.membershipEpoch());TownCodec.uuid(o,r.gameId());TownCodec.uuid(o,r.tokenId());bytes(o,key,600)
    }
    @JvmStatic @Throws(Exception::class) fun claim(data:ByteArray)=read(data){i->Claim(ClaimRequest(TownCodec.id(i),TownCodec.id(i),i.readLong(),TownCodec.id(i),TownCodec.id(i)),bytes(i,600))}
    @JvmStatic @Throws(Exception::class) fun reply(request:UUID,receipt:Reply?,error:Code?,sealed:ByteArray?)=reply(request,receipt,error,sealed,null)
    @JvmStatic @Throws(Exception::class) fun reply(request:UUID,receipt:Reply?,error:Code?,sealed:ByteArray?,update:EventFrame?)=body{o->
        TownCodec.uuid(o,request);if(receipt!=null&&receipt !is Receipt&&receipt !is Claimed)throw IOException("Private reply not allowed")
        TownCodec.reply(o,receipt);TownCodec.en(o,error);bytes(o,sealed,256);o.writeBoolean(update!=null);if(update!=null)TownCodec.event(o,update)
    }
    @JvmStatic @Throws(Exception::class) fun reply(data:ByteArray)=read(data){i->
        val id=TownCodec.id(i);val rep=TownCodec.reply(i);if(rep!=null&&rep !is Receipt&&rep !is Claimed)throw IOException("Private reply not allowed")
        val error=TownCodec.en(i,Code::class.java);val sealed=bytes(i,256)
        if((rep==null)==(error==null)||sealed!=null&&rep !is Claimed)throw IOException("Invalid response")
        val update=if(i.readBoolean())TownCodec.event(i)else null;Response(id,rep,error,sealed,update)
    }
    private fun bytes(o:DataOutputStream,b:ByteArray?,max:Int){if(b==null){o.writeInt(-1);return};if(b.size>max)throw IOException("Oversize bytes");o.writeInt(b.size);o.write(b)}
    private fun bytes(i:DataInputStream,max:Int):ByteArray?{val n=i.readInt();if(n==-1)return null;if(n<0||n>max)throw IOException("Oversize bytes");return ByteArray(n).also{i.readFully(it)}}
    @JvmStatic @Throws(Exception::class) fun packets(msg:Message):List<String>{
        if(msg.target!=null&&msg.target.length>256)throw IOException("Target too long")
        val compressed=compress(msg.body);if(compressed.size>MAX_COMPRESSED)throw IOException("Compressed envelope too large")
        val count=maxOf(1,(compressed.size+CHUNK_BYTES-1)/CHUNK_BYTES);if(count>MAX_PARTS)throw IOException("Too many chunks")
        val digest=digest(compressed);val packets=ArrayList<String>()
        for(k in 0 until count){
            val from=k*CHUNK_BYTES;val to=minOf(compressed.size,from+CHUNK_BYTES)
            val o=JSONObject().put("v",1).put("kind",msg.kind.name).put("mid",msg.mid.toString()).put("town",msg.town?.toString().orEmpty()).put("target",msg.target.orEmpty()).put("part",k).put("parts",count).put("total",compressed.size).put("sha256",digest).put("data",Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.copyOfRange(from,to)))
            msg.stamp?.let{o.put("authority",it.authorityId().toString()).put("generation",it.generation()).put("session",it.hostSession().toString())}
            val encoded=PREFIX+o.toString();if(encoded.toByteArray(Charsets.UTF_8).size>4096)throw IOException("Packet exceeds transport cap");packets.add(encoded)
        };return packets
    }
    private fun digest(bytes:ByteArray)=TownCodec.hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun compress(plain:ByteArray?):ByteArray{
        if(plain==null||plain.size>MAX_PLAIN)throw IOException("Payload too large")
        val bytes=ByteArrayOutputStream();GZIPOutputStream(bytes).use{it.write(plain)};return bytes.toByteArray()
    }
    private fun decompress(data:ByteArray):ByteArray=GZIPInputStream(ByteArrayInputStream(data)).use{gz->
        val result=ByteArrayOutputStream();val buf=ByteArray(8192)
        while(true){val n=gz.read(buf);if(n==-1)break;if(result.size()+n>MAX_PLAIN)throw IOException("Inflated payload too large");result.write(buf,0,n)};result.toByteArray()
    }
    /** Per-authenticated route/peer bounded assembly; never merge chunks from different senders. */
    class Assembler {
        private data class Header(val kind:Kind,val mid:UUID,val town:UUID?,val stamp:AuthorityStamp?,val target:String,val count:Int,val total:Int,val digest:String)
        private data class Key(val verifiedRoute:String,val mid:UUID)
        private class Parts(val header:Header){val until=System.nanoTime()+30_000_000_000L;val data=arrayOfNulls<ByteArray>(header.count);var have=0}
        private val pending=LinkedHashMap<Key,Parts>()
        @Synchronized @Throws(Exception::class) fun accept(verifiedRoute:String?,packet:String?):Optional<Message>{
            if(verifiedRoute==null||verifiedRoute.length>600||packet==null||!packet.startsWith(PREFIX)||packet.toByteArray(Charsets.UTF_8).size>4096)throw IOException("Invalid route/packet")
            val j=JSONObject(packet.substring(PREFIX.length));if(j.getInt("v")!=1)throw IOException("Wrong version")
            val kind=Kind.valueOf(j.getString("kind"));val mid=UUID.fromString(j.getString("mid"));val townText=j.getString("town");val target=j.getString("target")
            val town=if(townText.isEmpty())null else UUID.fromString(townText);if(target.length>256)throw IOException("Bad target")
            val stamp=if(j.has("authority"))AuthorityStamp(UUID.fromString(j.getString("authority")),j.getLong("generation"),UUID.fromString(j.getString("session"))).also{if(it.generation()<1)throw IOException("Bad host stamp")}else null
            val part=j.getInt("part");val count=j.getInt("parts");val total=j.getInt("total");val digest=j.getString("sha256")
            if(count !in 1..MAX_PARTS||part !in 0 until count||total !in 1..MAX_COMPRESSED||count!=(total+CHUNK_BYTES-1)/CHUNK_BYTES||!digest.matches(Regex("[0-9a-f]{64}")))throw IOException("Bad chunk metadata")
            val content=Base64.getUrlDecoder().decode(j.getString("data"));if(content.size!=minOf(CHUNK_BYTES,total-part*CHUNK_BYTES))throw IOException("Bad chunk size")
            pending.entries.removeIf{it.value.until-System.nanoTime()<=0};val key=Key(verifiedRoute,mid);val header=Header(kind,mid,town,stamp,target,count,total,digest)
            val parts=pending[key]?:run{if(pending.size>=32)throw IOException("Too many chunk assemblies");Parts(header).also{pending[key]=it}}
            if(parts.header!=header){pending.remove(key);throw IOException("Conflicting chunk metadata")}
            val previous=parts.data[part]
            if(previous!=null){if(!previous.contentEquals(content)){pending.remove(key);throw IOException("Conflicting duplicate chunk")};return Optional.empty()}
            parts.data[part]=content;parts.have++;if(parts.have<count)return Optional.empty();pending.remove(key)
            val all=ByteArrayOutputStream(total);for(b in parts.data)all.write(b!!);val compressed=all.toByteArray()
            if(digest!=RemoteWire.digest(compressed))throw IOException("Chunk digest mismatch")
            return Optional.of(Message(kind,mid,town,stamp,target,decompress(compressed)))
        }
    }
}
