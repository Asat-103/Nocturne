package com.nocturne.towns.transport;
import android.content.Context;import com.nocturne.towns.TownNetworkPort;import java.util.*;import java.util.concurrent.CompletableFuture;import java.util.function.Consumer;
/** Model-facing adapter. IDs and role/status originate in core metadata. */
public final class SimplexTownPort implements TownNetworkPort {
 private final SimplexTransport transport;
 public SimplexTownPort(Context c){transport=new SimplexTransport(c);}
 private static Group group(SimplexTransport.Group g){return new Group(g.id(),g.name(),g.ownMemberId(),g.owner());}
 private static Member member(SimplexTransport.Member m){return new Member(m.groupId(),m.localMemberId(),m.memberId(),m.contactId(),m.name(),m.role(),m.status(),Arrays.asList("creator","connected","complete").contains(m.status()),"owner".equals(m.role()));}
 private static Inbound inbound(SimplexTransport.Inbound m){return new Inbound(m.localGroupId(),m.memberId(),m.localContactId(),m.peerName(),m.text(),m.itemId(),m.group(),m.incoming(),m.timestampMillis(),m.deliveryState());}
 @Override public boolean supportsLiveGames(){return false;} // remote social chat + completed public archive only
 @Override public CompletableFuture<Void> connect(String displayName,boolean consent){return transport.connect(displayName,consent);}
 @Override public CompletableFuture<Group> createTown(String name){return transport.createTown(name).thenApply(SimplexTownPort::group);}
 @Override public CompletableFuture<String> createJoinInvite(long id){return transport.createJoinInvite(id);}
 @Override public CompletableFuture<Void> joinInvite(String link){return transport.joinInvite(link);}
 @Override public CompletableFuture<List<Group>> groups(){return transport.groups().thenApply(xs->xs.stream().map(SimplexTownPort::group).collect(java.util.stream.Collectors.toList()));}
 @Override public CompletableFuture<List<Member>> members(long id){return transport.members(id).thenApply(xs->xs.stream().map(SimplexTownPort::member).collect(java.util.stream.Collectors.toList()));}
 @Override public CompletableFuture<List<Inbound>> history(long id){return transport.history(id).thenApply(xs->xs.stream().map(SimplexTownPort::inbound).collect(java.util.stream.Collectors.toList()));}
 @Override public CompletableFuture<Void> sendGroup(long id,String text){return transport.sendGroup(id,text);}
 @Override public CompletableFuture<Long> sendGroupTracked(long id,String text){return transport.sendGroupTracked(id,text);}
 @Override public CompletableFuture<Void> sendDirect(long id,String text){return transport.sendDirect(id,text);}
 @Override public CompletableFuture<Void> ensureDirect(long gid,String member){return transport.ensureDirect(gid,member);}
 @Override public CompletableFuture<Void> resume(){return transport.resume();}
 @Override public String diagnostics(){return transport.diagnostics();}
 @Override public void onStatus(Consumer<Status> cb){transport.onStatus(s->cb.accept(new Status(s.state(),s.detail())));}
 @Override public void onMessage(Consumer<Inbound> cb){transport.onMessage(m->cb.accept(inbound(m)));}
 @Override public void onGroupChanged(Runnable cb){transport.onGroupChanged(cb);}
 @Override public void close(){transport.close();}
}
