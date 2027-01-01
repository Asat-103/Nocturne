package com.nocturne.towns.transport

import com.nocturne.towns.TownNetworkPort
import com.nocturne.towns.TownNetworkPort.*
import java.io.*
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.concurrent.*
import java.util.function.Consumer

/** Local game-only authenticated group adapter. TLS admission authenticates
 * every socket; private direct frames never become group frames. No relay,
 * Internet, social chat store or role persistence is implemented here. */
class NearbyTownPort private constructor(
    private val endpoint:NearbyLink.Endpoint?,
    private val boundServer:ServerSocket?,
    private val identity:NearbyLink.TlsIdentity?,
    private val radioHint:NearbyLink.RadioHint?,
    private val connector:NearbyLink.SocketConnector?
):TownNetworkPort {
    private data class Peer(val id:UUID,val name:String,val connected:Boolean)
    private val io=Executors.newSingleThreadScheduledExecutor{r->Thread(r,"Nocturne-Nearby-Port").apply{isDaemon=true}}
    private var host:NearbyLink.Host?=null
    private var client:NearbyLink.Client?=null
    private var session:UUID?=null
    private var own:UUID?=null
    private var hostId:UUID?=null
    private var townName:String?=null
    private var displayName:String?=null
    private val roster=LinkedHashMap<UUID,Peer>()
    private val connected=HashSet<UUID>()
    private var joining:CompletableFuture<Void?>?=null
    private var itemId=0L
    @Volatile private var ready=false
    @Volatile private var closed=false
    @Volatile private var live=false
    @Volatile private var status:Consumer<Status> = Consumer{}
    @Volatile private var inbound:Consumer<Inbound> = Consumer{}
    @Volatile private var changed=Runnable{}

    override fun supportsSocialChat():Boolean=false
    fun localConnectionReady():Boolean=live&&!closed
    private fun <T> call(job:()->T):CompletableFuture<T>{
        val f=CompletableFuture<T>();if(closed){f.completeExceptionally(IllegalStateException("Nearby table closed"));return f}
        try{io.execute{try{f.complete(job())}catch(e:Exception){f.completeExceptionally(e)}}}
        catch(e:RejectedExecutionException){f.completeExceptionally(e)};return f
    }
    private fun post(job:()->Void?){
        if(closed)return;call(job).exceptionally{emit("nearby-update","Nearby table update unavailable");null}
    }
    private fun emit(state:String,detail:String){try{status.accept(Status(state,detail))}catch(_:RuntimeException){}}
    private fun notifyRoster(){try{changed.run()}catch(_:RuntimeException){}}
    override fun onStatus(c:Consumer<Status>?){status=c?:Consumer{}}
    override fun onMessage(c:Consumer<Inbound>?){inbound=c?:Consumer{}}
    override fun onGroupChanged(c:Runnable?){changed=c?:Runnable{}}
    override fun connect(name:String?,consent:Boolean):CompletableFuture<Void?> = call{
        if(!consent)throw SecurityException("Nearby game consent required")
        displayName=label(name,48);ready=true;emit("nearby-ready","Local table ready");null
    }
    private fun requireReady(){if(!ready||closed)throw IllegalStateException("Open nearby table first")}
    private fun requireGroup(gid:Long){requireReady();if(session==null||gid!=groupId())throw IllegalArgumentException("Unknown nearby table")}
    private fun groupId():Long=(session!!.mostSignificantBits and Long.MAX_VALUE).let{if(it==0L)1L else it}
    private fun contactId(p:UUID):Long=(p.leastSignificantBits and Long.MAX_VALUE).let{if(it==0L)1L else it}
    private fun label(value:String?,max:Int):String{
        if(value==null)throw IOException("Missing local name")
        val s=value.trim{it.code<=32};if(s.isEmpty()||s.length>max||s.codePoints().anyMatch{Character.isISOControl(it)})throw IOException("Invalid local name");return s
    }
    private fun isHost():Boolean=host!=null&&own!=null&&own==hostId
    private fun group():Group=Group(groupId(),townName!!,own!!.toString(),own==hostId)
    private fun routed(peer:UUID):Boolean=peer!=own&&(if(isHost())connected.contains(peer)&&roster.containsKey(peer)else live&&peer==hostId)
    private fun member(p:Peer):Member{
        val owner=p.id==hostId
        return Member(groupId(),contactId(p.id),p.id.toString(),if(routed(p.id))contactId(p.id)else -1L,p.name,if(owner)"owner" else "member",if(owner)"creator" else if(p.connected)"connected" else "complete",true,owner)
    }
    private fun unique(peer:UUID?){
        if(peer==null)throw IOException("Missing authenticated peer")
        for(p in roster.keys)if(p!=peer&&contactId(p)==contactId(peer))throw IOException("Local peer identifier collision")
    }
    override fun createTown(name:String?):CompletableFuture<Group> = call{
        requireReady();if(endpoint==null||host!=null||client!=null||session!=null)throw IllegalStateException("This nearby table already opened")
        townName=label(name,96)
        val listener=object:NearbyLink.Listener{
            override fun onPeer(peer:UUID,online:Boolean){post{hostPeer(peer,online);null}}
            override fun onFrame(peer:UUID,frame:ByteArray){val copy=frame.clone();post{hostFrame(peer,copy);null}}
        }
        val table=if(boundServer==null)NearbyLink.Host.start(endpoint,identity!!,listener)else NearbyLink.Host.start(endpoint,boundServer,identity!!,listener)
        host=table;session=table.sessionId();own=table.hostPeerId();hostId=own;unique(own)
        roster[own!!]=Peer(own!!,displayName!!,true);live=true;emit("nearby-host","Nearby table open");notifyRoster();group()
    }
    override fun createJoinInvite(gid:Long):CompletableFuture<String> = call{
        requireGroup(gid);if(!isHost()||!live)throw IllegalStateException("Only nearby Storyteller may admit a player")
        host!!.invite(radioHint!!).use{it.encode()}
    }
    override fun joinInvite(link:String?):CompletableFuture<Void?>{
        val result=CompletableFuture<Void?>()
        call<Void?>{
            requireReady();if(connector==null||host!=null||client!=null||session!=null||joining!=null)throw IllegalStateException("This nearby table already opened")
            NearbyLink.Invite.decode(link).use{invite->
                joining=result
                val guest=NearbyLink.Client.connect(invite,connector,object:NearbyLink.Listener{
                    override fun onPeer(peer:UUID,online:Boolean){post{clientPeer(peer,online);null}}
                    override fun onFrame(peer:UUID,frame:ByteArray){val copy=frame.clone();post{clientFrame(peer,copy);null}}
                })
                client=guest;session=guest.sessionId();own=guest.peerId();hostId=guest.hostPeerId()
                if(session!=invite.sessionId()||hostId!=invite.hostPeerId()||own==hostId)throw SecurityException("Nearby session identity mismatch")
            }
            live=true;client!!.send(encode(HELLO){string(it,displayName,192)}).whenComplete{_,e->if(e!=null)post{failJoin(e);null}}
            io.schedule({if(joining===result)failJoin(TimeoutException("Nearby admission not confirmed"))},30,TimeUnit.SECONDS);null
        }.exceptionally{e->post{failJoin(e);result.completeExceptionally(e);null};null};return result
    }
    private fun failJoin(e:Throwable){
        val f=joining;joining=null;f?.completeExceptionally(e);live=false
        try{client?.close()}catch(_:Exception){}
        client=null;session=null;own=null;hostId=null;roster.clear();emit("nearby-error","Nearby admission not completed");notifyRoster()
    }
    private fun hostPeer(peer:UUID,online:Boolean){
        if(!isHost())return;unique(peer);if(peer==own)return
        val old=roster[peer]
        if(online){connected.add(peer);if(old!=null){roster[peer]=Peer(peer,old.name,true);publishRoster()}}
        else{connected.remove(peer);if(old!=null){roster[peer]=Peer(peer,old.name,false);publishRoster()}}
        notifyRoster()
    }
    private fun clientPeer(peer:UUID,online:Boolean){
        if(hostId!=null&&hostId!=peer)return;live=online
        if(!online)emit("nearby-reconnecting","Storyteller connection interrupted")else emit("nearby-ready","Nearby link connected")
        notifyRoster()
    }
    private fun frame(raw:ByteArray?):DataInputStream{
        if(raw==null||raw.isEmpty()||raw.size>MAX_FRAME)throw IOException("Bad nearby frame")
        return DataInputStream(ByteArrayInputStream(raw))
    }
    private fun publishRoster(){
        if(!isHost())return
        val raw=encode(ROSTER){o->
            id(o,session!!);id(o,hostId!!);string(o,townName,384);o.writeInt(roster.size)
            for(p in roster.values){id(o,p.id);string(o,p.name,192);o.writeBoolean(p.connected)}
        }
        for(p in connected)if(roster.containsKey(p))host!!.sendPrivate(p,raw).exceptionally{null};notifyRoster()
    }
    private fun hostFrame(peer:UUID,raw:ByteArray){
        if(!isHost()||!connected.contains(peer)||peer==own)return
        frame(raw).use{i->
            when(val kind=i.readUnsignedByte()){
                HELLO->{
                    val n=label(string(i,192),48);end(i);val existing=roster[peer]
                    if(existing==null){if(roster.size>=MAX_MEMBERS)throw IOException("Nearby table full");unique(peer);roster[peer]=Peer(peer,n,true)}
                    else if(existing.name!=n)throw SecurityException("Nearby participant identity changed")
                    publishRoster()
                }
                else->{
                    val sender=roster[peer]?:return
                    when(kind){
                        DIRECT->{val text=wire(string(i,MAX_TEXT));end(i);deliver(sender,text,false)}
                        GROUP_TO_HOST->{val text=wire(string(i,MAX_TEXT));end(i);deliver(sender,text,true);forwardGroup(sender,text)}
                        else->throw SecurityException("Invalid participant frame direction")
                    }
                }
            }
        }
    }
    private fun clientFrame(peer:UUID,raw:ByteArray){
        if(client==null||hostId==null||hostId!=peer)return
        frame(raw).use{i->
            val kind=i.readUnsignedByte()
            if(kind==ROSTER){
                val sid=id(i);val hid=id(i);if(sid!=session||hid!=hostId)throw SecurityException("Roster session mismatch")
                val name=label(string(i,384),96);val count=i.readInt();if(count<2||count>MAX_MEMBERS)throw IOException("Bad nearby roster size")
                val next=LinkedHashMap<UUID,Peer>();val ids=HashSet<Long>()
                repeat(count){val p=id(i);val n=label(string(i,192),48);val up=i.readBoolean();if(next.put(p,Peer(p,n,up))!=null||!ids.add(contactId(p)))throw IOException("Duplicate nearby member")}
                end(i)
                if(!next.containsKey(own)||!next.containsKey(hostId)||next[own]!!.name!=displayName)throw SecurityException("Local admission mismatch")
                roster.clear();roster.putAll(next);townName=name;live=true;emit("nearby-ready","Nearby table connected")
                val f=joining;joining=null;notifyRoster();f?.complete(null);return
            }
            val authority=roster[hostId]?:return
            when(kind){
                DIRECT->{val text=wire(string(i,MAX_TEXT));end(i);deliver(authority,text,false)}
                GROUP_FROM_HOST->{val senderId=id(i);val text=wire(string(i,MAX_TEXT));end(i);val sender=roster[senderId];if(sender!=null&&sender.id!=own)deliver(sender,text,true)}
                else->throw SecurityException("Invalid Storyteller frame direction")
            }
        }
    }
    private fun deliver(sender:Peer,text:String,group:Boolean){
        try{inbound.accept(Inbound(if(group)groupId()else -1L,if(group)sender.id.toString()else "",if(routed(sender.id))contactId(sender.id)else -1L,sender.name,text,++itemId,group,true,System.currentTimeMillis(),"received"))}
        catch(_:RuntimeException){}
    }
    private fun forwardGroup(sender:Peer,text:String):CompletableFuture<Void?>{
        val raw=encode(GROUP_FROM_HOST){o->id(o,sender.id);string(o,text,MAX_TEXT)}
        val futures=ArrayList<CompletableFuture<Void?>>()
        for(p in connected)if(roster.containsKey(p)&&p!=sender.id)futures.add(host!!.sendPrivate(p,raw))
        return CompletableFuture.allOf(*futures.toTypedArray())
    }
    override fun groups():CompletableFuture<List<Group>> = call{if(session!=null&&townName!=null&&roster.containsKey(own))listOf(group())else emptyList()}
    override fun members(gid:Long):CompletableFuture<List<Member>> = call{requireGroup(gid);Collections.unmodifiableList(roster.values.map(::member))}
    override fun history(gid:Long):CompletableFuture<List<Inbound>> = call{requireGroup(gid);emptyList()}
    override fun sendGroup(gid:Long,text:String?):CompletableFuture<Void?> = call{
        requireGroup(gid);val value=wire(text);if(!live)throw IOException("Nearby connection unavailable")
        if(isHost())forwardGroup(roster[own]!!,value)else client!!.send(encode(GROUP_TO_HOST){string(it,value,MAX_TEXT)})
    }.thenCompose{it}
    override fun sendDirect(cid:Long,text:String?):CompletableFuture<Void?> = call{
        requireReady();val value=wire(text);if(!live)throw IOException("Nearby connection unavailable")
        val peer=roster.keys.firstOrNull{contactId(it)==cid&&routed(it)}?:throw IllegalStateException("Private nearby route unavailable")
        val raw=encode(DIRECT){string(it,value,MAX_TEXT)}
        if(isHost())host!!.sendPrivate(peer,raw)else client!!.send(raw)
    }.thenCompose{it}
    override fun ensureDirect(gid:Long,member:String?):CompletableFuture<Void?> = call{
        requireGroup(gid);val peer=UUID.fromString(member);if(!routed(peer))throw IOException("Private nearby route not ready");null
    }
    override fun resume():CompletableFuture<Void?> = call{
        requireReady();val guest=client;if(guest!=null&&!live){guest.reconnect(connector!!);emit("nearby-reconnecting","Rejoining nearby Storyteller")};null
    }
    override fun diagnostics():String=if(live)"Local authenticated game socket ready" else "Nearby game socket not connected"
    override fun close(){
        if(closed)return;closed=true
        try{io.execute{
            live=false;joining?.completeExceptionally(IllegalStateException("Nearby table closed"))
            try{host?.close();client?.close()}catch(_:Exception){}
            if(host==null&&identity!=null)try{identity.close()}catch(_:Exception){}
            if(host==null&&boundServer!=null)try{boundServer.close()}catch(_:Exception){}
        }}catch(_:RejectedExecutionException){};io.shutdown()
    }

    companion object{
        private const val MAX_FRAME=16384
        private const val MAX_TEXT=4096
        private const val MAX_MEMBERS=40
        private const val HELLO=1
        private const val ROSTER=2
        private const val GROUP_TO_HOST=3
        private const val GROUP_FROM_HOST=4
        private const val DIRECT=5
        private const val WIRE="NOCTURNE1:"
        @JvmStatic fun host(endpoint:NearbyLink.Endpoint,identity:NearbyLink.TlsIdentity,hint:NearbyLink.RadioHint):NearbyTownPort=NearbyTownPort(endpoint,null,identity,hint,null)
        @JvmStatic fun host(endpoint:NearbyLink.Endpoint,boundServer:ServerSocket,identity:NearbyLink.TlsIdentity,hint:NearbyLink.RadioHint):NearbyTownPort=NearbyTownPort(endpoint,boundServer,identity,hint,null)
        @JvmStatic fun guest(connector:NearbyLink.SocketConnector):NearbyTownPort=NearbyTownPort(null,null,null,null,connector)
        private fun encode(kind:Int,write:(DataOutputStream)->Unit):ByteArray{
            val bytes=ByteArrayOutputStream();DataOutputStream(bytes).use{o->o.writeByte(kind);write(o)}
            if(bytes.size()>MAX_FRAME)throw IOException("Nearby frame too large");return bytes.toByteArray()
        }
        private fun string(o:DataOutputStream,s:String?,max:Int){
            if(s==null)throw IOException("Missing local frame text");val b=s.toByteArray(StandardCharsets.UTF_8)
            if(b.size>max)throw IOException("Nearby frame text too large");o.writeInt(b.size);o.write(b)
        }
        private fun string(i:DataInputStream,max:Int):String{
            val n=i.readInt();if(n<0||n>max)throw IOException("Bad local frame length");return String(ByteArray(n).also{i.readFully(it)},StandardCharsets.UTF_8)
        }
        private fun id(o:DataOutputStream,id:UUID){o.writeLong(id.mostSignificantBits);o.writeLong(id.leastSignificantBits)}
        private fun id(i:DataInputStream):UUID=UUID(i.readLong(),i.readLong())
        private fun end(i:DataInputStream){if(i.read()!=-1)throw IOException("Trailing local frame")}
        private fun wire(text:String?):String{
            if(text==null||!text.startsWith(WIRE)||text.toByteArray(StandardCharsets.UTF_8).size>MAX_TEXT)throw IOException("Only local game envelopes allowed; use Town chat for messages")
            return text
        }
    }
}
