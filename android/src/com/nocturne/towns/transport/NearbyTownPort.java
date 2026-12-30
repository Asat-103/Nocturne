package com.nocturne.towns.transport;

import com.nocturne.towns.TownNetworkPort;
import java.io.*;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * A nearby table is a local game-only authenticated group. The TLS host is the real Storyteller,
 * not the social Town owner. A QR capability grants one in-person admission; the link assigns
 * the peer UUID and authenticates every socket. Display names are not social identity claims.
 * No SimpleX, Internet, relay, private role persistence or local chat history in this adapter.
 */
public final class NearbyTownPort implements TownNetworkPort {
    private static final int MAX_FRAME=16384,MAX_TEXT=4096,MAX_MEMBERS=40;
    private static final int HELLO=1,ROSTER=2,GROUP_TO_HOST=3,GROUP_FROM_HOST=4,DIRECT=5;
    private static final String WIRE="NOCTURNE1:";
    private record Peer(UUID id,String name,boolean connected){}
    private final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"Nocturne-Nearby-Port");t.setDaemon(true);return t;});
    private final NearbyLink.Endpoint endpoint;private final ServerSocket boundServer;private final NearbyLink.TlsIdentity identity;private final NearbyLink.RadioHint radioHint;private final NearbyLink.SocketConnector connector;
    private NearbyLink.Host host;private NearbyLink.Client client;private UUID session,own,hostId;private String townName,displayName;
    private final LinkedHashMap<UUID,Peer> roster=new LinkedHashMap<>();private final Set<UUID> connected=new HashSet<>();
    private CompletableFuture<Void> joining;private long itemId;private volatile boolean ready,closed,live;
    private volatile Consumer<Status> status=s->{};private volatile Consumer<Inbound> inbound=m->{};private volatile Runnable changed=()->{};
    private NearbyTownPort(NearbyLink.Endpoint endpoint,ServerSocket boundServer,NearbyLink.TlsIdentity identity,NearbyLink.RadioHint hint,NearbyLink.SocketConnector connector){this.endpoint=endpoint;this.boundServer=boundServer;this.identity=identity;this.radioHint=hint;this.connector=connector;}
    public static NearbyTownPort host(NearbyLink.Endpoint endpoint,NearbyLink.TlsIdentity identity,NearbyLink.RadioHint hint){return new NearbyTownPort(Objects.requireNonNull(endpoint),null,Objects.requireNonNull(identity),Objects.requireNonNull(hint),null);}
    public static NearbyTownPort host(NearbyLink.Endpoint endpoint,ServerSocket boundServer,NearbyLink.TlsIdentity identity,NearbyLink.RadioHint hint){return new NearbyTownPort(Objects.requireNonNull(endpoint),Objects.requireNonNull(boundServer),Objects.requireNonNull(identity),Objects.requireNonNull(hint),null);}
    public static NearbyTownPort guest(NearbyLink.SocketConnector connector){return new NearbyTownPort(null,null,null,null,Objects.requireNonNull(connector));}
    @Override public boolean supportsSocialChat(){return false;}
    public boolean localConnectionReady(){return live&&!closed;}
    private interface Work<T>{T run()throws Exception;}
    private <T> CompletableFuture<T> call(Work<T> job){CompletableFuture<T> f=new CompletableFuture<>();if(closed){f.completeExceptionally(new IllegalStateException("Nearby table closed"));return f;}try{io.execute(()->{try{f.complete(job.run());}catch(Exception e){f.completeExceptionally(e);}});}catch(RejectedExecutionException e){f.completeExceptionally(e);}return f;}
    private void post(Work<Void> job){if(closed)return;call(job).exceptionally(e->{emit("nearby-update","Nearby table update unavailable");return null;});}
    private void emit(String state,String detail){try{status.accept(new Status(state,detail));}catch(RuntimeException ignored){}}
    private void notifyRoster(){try{changed.run();}catch(RuntimeException ignored){}}
    @Override public void onStatus(Consumer<Status> c){status=c==null?s->{}:c;}
    @Override public void onMessage(Consumer<Inbound> c){inbound=c==null?m->{}:c;}
    @Override public void onGroupChanged(Runnable c){changed=c==null?()->{}:c;}
    @Override public CompletableFuture<Void> connect(String name,boolean consent){return call(()->{if(!consent)throw new SecurityException("Nearby game consent required");displayName=label(name,48);ready=true;emit("nearby-ready","Local table ready");return null;});}
    private void requireReady(){if(!ready||closed)throw new IllegalStateException("Open nearby table first");}
    private void requireGroup(long gid){requireReady();if(session==null||gid!=groupId())throw new IllegalArgumentException("Unknown nearby table");}
    private long groupId(){long x=session.getMostSignificantBits()&Long.MAX_VALUE;return x==0?1:x;}
    private long contactId(UUID p){long x=p.getLeastSignificantBits()&Long.MAX_VALUE;return x==0?1:x;}
    private String label(String value,int max)throws IOException{if(value==null)throw new IOException("Missing local name");String s=value.trim();if(s.isEmpty()||s.length()>max||s.codePoints().anyMatch(Character::isISOControl))throw new IOException("Invalid local name");return s;}
    private boolean isHost(){return host!=null&&own!=null&&own.equals(hostId);}
    private Group group(){return new Group(groupId(),townName,own.toString(),own.equals(hostId));}
    private boolean routed(UUID peer){if(peer.equals(own))return false;if(isHost())return connected.contains(peer)&&roster.containsKey(peer);return live&&peer.equals(hostId);}
    private Member member(Peer p){boolean owner=p.id.equals(hostId);return new Member(groupId(),contactId(p.id),p.id.toString(),routed(p.id)?contactId(p.id):-1,p.name,owner?"owner":"member",owner?"creator":p.connected?"connected":"complete",true,owner);}
    private void unique(UUID peer)throws IOException{if(peer==null)throw new IOException("Missing authenticated peer");for(UUID p:roster.keySet())if(!p.equals(peer)&&contactId(p)==contactId(peer))throw new IOException("Local peer identifier collision");}
    @Override public CompletableFuture<Group> createTown(String name){return call(()->{
        requireReady();if(endpoint==null||host!=null||client!=null||session!=null)throw new IllegalStateException("This nearby table already opened");townName=label(name,96);
        NearbyLink.Listener listener=new NearbyLink.Listener(){
            @Override public void onPeer(UUID peer,boolean online){post(()->{hostPeer(peer,online);return null;});}
            @Override public void onFrame(UUID peer,byte[] frame){byte[] copy=frame.clone();post(()->{hostFrame(peer,copy);return null;});}
        };host=boundServer==null?NearbyLink.Host.start(endpoint,identity,listener):NearbyLink.Host.start(endpoint,boundServer,identity,listener);session=host.sessionId();own=host.hostPeerId();hostId=own;unique(own);roster.put(own,new Peer(own,displayName,true));live=true;emit("nearby-host","Nearby table open");notifyRoster();return group();
    });}
    @Override public CompletableFuture<String> createJoinInvite(long gid){return call(()->{requireGroup(gid);if(!isHost()||!live)throw new IllegalStateException("Only nearby Storyteller may admit a player");try(NearbyLink.Invite invite=host.invite(radioHint)){return invite.encode();}});}
    @Override public CompletableFuture<Void> joinInvite(String link){
        CompletableFuture<Void> result=new CompletableFuture<>();call(()->{
            requireReady();if(connector==null||host!=null||client!=null||session!=null||joining!=null)throw new IllegalStateException("This nearby table already opened");
            try(NearbyLink.Invite invite=NearbyLink.Invite.decode(link)){joining=result;client=NearbyLink.Client.connect(invite,connector,new NearbyLink.Listener(){
                @Override public void onPeer(UUID peer,boolean online){post(()->{clientPeer(peer,online);return null;});}
                @Override public void onFrame(UUID peer,byte[] frame){byte[] copy=frame.clone();post(()->{clientFrame(peer,copy);return null;});}
            });session=client.sessionId();own=client.peerId();hostId=client.hostPeerId();if(!session.equals(invite.sessionId())||!hostId.equals(invite.hostPeerId())||own.equals(hostId))throw new SecurityException("Nearby session identity mismatch");}
            live=true;client.send(encode(HELLO,o->string(o,displayName,192))).whenComplete((v,e)->{if(e!=null)post(()->{failJoin(e);return null;});});
            io.schedule(()->{if(joining==result)failJoin(new TimeoutException("Nearby admission not confirmed"));},30,TimeUnit.SECONDS);return null;
        }).exceptionally(e->{post(()->{failJoin(e);result.completeExceptionally(e);return null;});return null;});return result;
    }
    private void failJoin(Throwable e){CompletableFuture<Void> f=joining;joining=null;if(f!=null)f.completeExceptionally(e);live=false;if(client!=null)try{client.close();}catch(Exception ignored){}client=null;session=null;own=null;hostId=null;roster.clear();emit("nearby-error","Nearby admission not completed");notifyRoster();}
    private void hostPeer(UUID peer,boolean online)throws Exception{
        if(!isHost())return;unique(peer);if(peer.equals(own))return;
        if(online){connected.add(peer);Peer existing=roster.get(peer);if(existing!=null){roster.put(peer,new Peer(peer,existing.name,true));publishRoster();}}
        else{connected.remove(peer);Peer existing=roster.get(peer);if(existing!=null){roster.put(peer,new Peer(peer,existing.name,false));publishRoster();}}
        notifyRoster();
    }
    private void clientPeer(UUID peer,boolean online){if(hostId!=null&&!hostId.equals(peer))return;live=online;if(!online)emit("nearby-reconnecting","Storyteller connection interrupted");else emit("nearby-ready","Nearby link connected");notifyRoster();}
    private interface Write{void write(DataOutputStream out)throws Exception;}
    private static byte[] encode(int kind,Write write)throws Exception{ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(bytes)){out.writeByte(kind);write.write(out);}if(bytes.size()>MAX_FRAME)throw new IOException("Nearby frame too large");return bytes.toByteArray();}
    private static void string(DataOutputStream o,String s,int max)throws IOException{if(s==null)throw new IOException("Missing local frame text");byte[] b=s.getBytes(StandardCharsets.UTF_8);if(b.length>max)throw new IOException("Nearby frame text too large");o.writeInt(b.length);o.write(b);}
    private static String string(DataInputStream i,int max)throws IOException{int n=i.readInt();if(n<0||n>max)throw new IOException("Bad local frame length");byte[] b=new byte[n];i.readFully(b);return new String(b,StandardCharsets.UTF_8);}
    private static void id(DataOutputStream o,UUID id)throws IOException{o.writeLong(id.getMostSignificantBits());o.writeLong(id.getLeastSignificantBits());}
    private static UUID id(DataInputStream i)throws IOException{return new UUID(i.readLong(),i.readLong());}
    private static void end(DataInputStream i)throws IOException{if(i.read()!=-1)throw new IOException("Trailing local frame");}
    private static String wire(String text)throws IOException{if(text==null||!text.startsWith(WIRE)||text.getBytes(StandardCharsets.UTF_8).length>MAX_TEXT)throw new IOException("Only local game envelopes allowed; use Town chat for messages");return text;}
    private DataInputStream frame(byte[] raw)throws IOException{if(raw==null||raw.length<1||raw.length>MAX_FRAME)throw new IOException("Bad nearby frame");return new DataInputStream(new ByteArrayInputStream(raw));}
    private void publishRoster()throws Exception{
        if(!isHost())return;byte[] raw=encode(ROSTER,o->{id(o,session);id(o,hostId);string(o,townName,384);o.writeInt(roster.size());for(Peer p:roster.values()){id(o,p.id);string(o,p.name,192);o.writeBoolean(p.connected);}});
        for(UUID p:connected)if(roster.containsKey(p))host.sendPrivate(p,raw).exceptionally(e->null);notifyRoster();
    }
    private void hostFrame(UUID peer,byte[] raw)throws Exception{
        if(!isHost()||!connected.contains(peer)||peer.equals(own))return;
        try(DataInputStream i=frame(raw)){int kind=i.readUnsignedByte();
            if(kind==HELLO){String n=label(string(i,192),48);end(i);Peer existing=roster.get(peer);if(existing==null){if(roster.size()>=MAX_MEMBERS)throw new IOException("Nearby table full");unique(peer);roster.put(peer,new Peer(peer,n,true));}else if(!existing.name.equals(n))throw new SecurityException("Nearby participant identity changed");publishRoster();return;}
            Peer sender=roster.get(peer);if(sender==null)return;
            if(kind==DIRECT){String text=wire(string(i,MAX_TEXT));end(i);deliver(sender,text,false);return;}
            if(kind==GROUP_TO_HOST){String text=wire(string(i,MAX_TEXT));end(i);deliver(sender,text,true);forwardGroup(sender,text);return;}
            throw new SecurityException("Invalid participant frame direction");
        }
    }
    private void clientFrame(UUID peer,byte[] raw)throws Exception{
        if(client==null||hostId==null||!hostId.equals(peer))return;
        try(DataInputStream i=frame(raw)){int kind=i.readUnsignedByte();
            if(kind==ROSTER){UUID sid=id(i),hid=id(i);if(!sid.equals(session)||!hid.equals(hostId))throw new SecurityException("Roster session mismatch");String name=label(string(i,384),96);int count=i.readInt();if(count<2||count>MAX_MEMBERS)throw new IOException("Bad nearby roster size");LinkedHashMap<UUID,Peer> next=new LinkedHashMap<>();Set<Long> ids=new HashSet<>();for(int k=0;k<count;k++){UUID p=id(i);String n=label(string(i,192),48);boolean up=i.readBoolean();if(next.put(p,new Peer(p,n,up))!=null||!ids.add(contactId(p)))throw new IOException("Duplicate nearby member");}end(i);
                if(!next.containsKey(own)||!next.containsKey(hostId)||!next.get(own).name.equals(displayName))throw new SecurityException("Local admission mismatch");roster.clear();roster.putAll(next);townName=name;live=true;emit("nearby-ready","Nearby table connected");CompletableFuture<Void> f=joining;joining=null;notifyRoster();if(f!=null)f.complete(null);return;}
            Peer authority=roster.get(hostId);if(authority==null)return;
            if(kind==DIRECT){String text=wire(string(i,MAX_TEXT));end(i);deliver(authority,text,false);return;}
            if(kind==GROUP_FROM_HOST){UUID senderId=id(i);String text=wire(string(i,MAX_TEXT));end(i);Peer sender=roster.get(senderId);if(sender!=null&&!sender.id.equals(own))deliver(sender,text,true);return;}
            throw new SecurityException("Invalid Storyteller frame direction");
        }
    }
    private void deliver(Peer sender,String text,boolean group){try{inbound.accept(new Inbound(group?groupId():-1,group?sender.id.toString():"",routed(sender.id)?contactId(sender.id):-1,sender.name,text,++itemId,group,true,System.currentTimeMillis(),"received"));}catch(RuntimeException ignored){}}
    private CompletableFuture<Void> forwardGroup(Peer sender,String text)throws Exception{
        byte[] raw=encode(GROUP_FROM_HOST,o->{id(o,sender.id);string(o,text,MAX_TEXT);});List<CompletableFuture<Void>> futures=new ArrayList<>();
        for(UUID p:connected)if(roster.containsKey(p)&&!p.equals(sender.id))futures.add(host.sendPrivate(p,raw));return CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0]));
    }
    @Override public CompletableFuture<List<Group>> groups(){return call(()->session!=null&&townName!=null&&roster.containsKey(own)?Collections.singletonList(group()):Collections.emptyList());}
    @Override public CompletableFuture<List<Member>> members(long gid){return call(()->{requireGroup(gid);List<Member> result=new ArrayList<>();for(Peer p:roster.values())result.add(member(p));return Collections.unmodifiableList(result);});}
    @Override public CompletableFuture<List<Inbound>> history(long gid){return call(()->{requireGroup(gid);return Collections.emptyList();});}
    @Override public CompletableFuture<Void> sendGroup(long gid,String text){return call(()->{requireGroup(gid);wire(text);if(!live)throw new IOException("Nearby connection unavailable");return isHost()?forwardGroup(roster.get(own),text):client.send(encode(GROUP_TO_HOST,o->string(o,text,MAX_TEXT)));}).thenCompose(x->x);}
    @Override public CompletableFuture<Void> sendDirect(long cid,String text){return call(()->{requireReady();wire(text);if(!live)throw new IOException("Nearby connection unavailable");UUID peer=roster.keySet().stream().filter(p->contactId(p)==cid&&routed(p)).findFirst().orElseThrow(()->new IllegalStateException("Private nearby route unavailable"));byte[] raw=encode(DIRECT,o->string(o,text,MAX_TEXT));return isHost()?host.sendPrivate(peer,raw):client.send(raw);}).thenCompose(x->x);}
    @Override public CompletableFuture<Void> ensureDirect(long gid,String member){return call(()->{requireGroup(gid);UUID peer=UUID.fromString(member);if(!routed(peer))throw new IOException("Private nearby route not ready");return null;});}
    @Override public CompletableFuture<Void> resume(){return call(()->{requireReady();if(client!=null&&!live){client.reconnect(connector);emit("nearby-reconnecting","Rejoining nearby Storyteller");}return null;});}
    @Override public String diagnostics(){return live?"Local authenticated game socket ready":"Nearby game socket not connected";}
    @Override public void close(){if(closed)return;closed=true;try{io.execute(()->{live=false;if(joining!=null)joining.completeExceptionally(new IllegalStateException("Nearby table closed"));try{if(host!=null)host.close();if(client!=null)client.close();}catch(Exception ignored){}if(host==null&&identity!=null)try{identity.close();}catch(Exception ignored){}if(host==null&&boundServer!=null)try{boundServer.close();}catch(Exception ignored){}});}catch(RejectedExecutionException ignored){}io.shutdown();}
}
