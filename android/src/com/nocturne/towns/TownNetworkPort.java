package com.nocturne.towns;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
/** Engine-authenticated transport adapter boundary. All IDs/statuses must originate from trusted core metadata. */
public interface TownNetworkPort extends AutoCloseable {
    record Group(long id,String name,String ownMemberId,boolean owner){}
    record Member(long groupId,long localMemberId,String memberId,long contactId,String name,String role,String status,boolean active,boolean owner){}
    record Inbound(long localGroupId,String memberId,long localContactId,String peerName,String text,long itemId,boolean group,boolean incoming,long timestampMillis,String deliveryState){
        public Inbound(long localGroupId,String memberId,long localContactId,String peerName,String text,long itemId,boolean group,boolean incoming){this(localGroupId,memberId,localContactId,peerName,text,itemId,group,incoming,0L,incoming?"received":"sent");}
    }
    record Status(String state,String detail){}
    default boolean supportsLiveGames(){return true;}
    default boolean supportsSocialChat(){return true;}
    CompletableFuture<Void> connect(String displayName,boolean explicitRelayConsent);
    CompletableFuture<Group> createTown(String displayName);
    CompletableFuture<String> createJoinInvite(long groupId);
    CompletableFuture<Void> joinInvite(String link);
    CompletableFuture<List<Group>> groups();
    CompletableFuture<List<Member>> members(long groupId);
    CompletableFuture<List<Inbound>> history(long groupId);
    CompletableFuture<Void> sendGroup(long groupId,String text);
    default CompletableFuture<Long> sendGroupTracked(long groupId,String text){return sendGroup(groupId,text).thenApply(v->-1L);}
    CompletableFuture<Void> sendDirect(long contactId,String text);
    /** Establish an authenticated member contact before live game actions; never use inside a claim deadline. */
    default CompletableFuture<Void> ensureDirect(long groupId,String memberId){return members(groupId).thenCompose(ms->ms.stream().anyMatch(m->m.memberId().equals(memberId)&&m.active()&&m.contactId()>0)?CompletableFuture.completedFuture(null):failed(new IllegalStateException("Private connection is not ready")));}
    static <T> CompletableFuture<T> failed(Throwable e){CompletableFuture<T> f=new CompletableFuture<>();f.completeExceptionally(e);return f;}
    default CompletableFuture<Void> resume(){return CompletableFuture.completedFuture(null);}
    /** Sanitized diagnostic stages/codes only. No native payload, IDs, names, invitation or key. */
    default String diagnostics(){return "Transport details unavailable";}
    void onStatus(Consumer<Status> callback);
    void onMessage(Consumer<Inbound> callback);
    void onGroupChanged(Runnable callback);
    @Override void close();
}
