package com.nocturne.towns;

import java.util.*;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import static com.nocturne.towns.TownProtocol.*;

/** UI sees cached public state; actual remote actions complete asynchronously. */
public interface TownClient extends AutoCloseable {
    record GameSummary(UUID gameId,String title,String storyteller,Stage stage,boolean localHost){}
    default List<GameSummary> liveGames(UUID town){return snapshot(town).pinnedGame().map(g->Collections.singletonList(new GameSummary(g.gameId(),g.title(),snapshot(town).members().stream().filter(m->m.peerId().equals(g.storytellerId())).map(MemberView::displayName).findFirst().orElse("Storyteller"),g.stage(),canHost(town)))).orElse(Collections.emptyList());}
    default void selectGame(UUID town,UUID gameId){if(!game(town,gameId).isPresent())throw new Failure(Code.INVALID_INPUT);}
    default Optional<GameView> game(UUID town,UUID gameId){return snapshot(town).pinnedGame().filter(g->g.gameId().equals(gameId));}
    default List<ArchiveView> gameHistory(UUID town){return snapshot(town).archivedGames();}
    default boolean canInvite(UUID town){return canHost(town);}
    default boolean isGameSynchronized(UUID town,UUID game){return isSynchronized(town)&&game(town,game).isPresent();}
    default boolean canCreateGame(UUID town){return canHost(town)&&!snapshot(town).pinnedGame().isPresent();}
    default boolean canHost(UUID town,UUID gameId){return canHost(town)&&game(town,gameId).isPresent();}
    default boolean digitalRevealAvailable(UUID town,UUID gameId){return digitalRevealAvailable(town)&&game(town,gameId).isPresent();}
    record ChatLine(long itemId,UUID peerId,String author,String text,boolean mine,long timestampMillis,String deliveryState){public ChatLine(long itemId,UUID peerId,String author,String text,boolean mine){this(itemId,peerId,author,text,mine,0,mine?"accepted":"received");}}
    UUID peerId();
    default UUID peerId(UUID town){return peerId();}
    String displayName();
    List<TownSummary> listTowns();
    TownView snapshot(UUID town);
    CatchUp catchUp(UUID town,long after,int max);
    PrivateGrim storytellerSnapshot(UUID town,UUID game);
    CompletableFuture<TownCreated> createTownAsync(String name);
    CompletableFuture<Reply> submitAsync(UUID town,Command command);
    CompletableFuture<ClaimOutcome> claimAsync(UUID town,UUID game,UUID token);
    default CompletableFuture<Void> sendChatAsync(UUID town,String text){return submitAsync(town,new SendChat(text)).thenApply(r->null);}
    default CompletableFuture<Long> sendChatTrackedAsync(UUID town,String text){return sendChatAsync(town,text).thenApply(v->-1L);}
    default CompletableFuture<Void> queueCompletedArchive(UUID socialTown,ArchiveView archive){CompletableFuture<Void> f=new CompletableFuture<>();f.completeExceptionally(new UnsupportedOperationException("Social archive queue unavailable"));return f;}
    default int pendingCompletedArchives(UUID socialTown){return 0;}
    default List<ChatLine> chatHistory(UUID town){return Collections.emptyList();}
    default CompletableFuture<String> inviteAsync(UUID town){CompletableFuture<String> f=new CompletableFuture<>();f.completeExceptionally(new UnsupportedOperationException("Remote invitations unavailable"));return f;}
    default CompletableFuture<Void> joinInviteAsync(String link){CompletableFuture<Void> f=new CompletableFuture<>();f.completeExceptionally(new UnsupportedOperationException("Remote invitations unavailable"));return f;}
    default boolean isSynchronized(UUID town){return true;}
    default boolean isRemote(){return false;}
    default boolean canHost(UUID town){return true;}
    default boolean digitalRevealAvailable(UUID town){return true;}
    default String status(){return "Local";}
    default void onChanged(Runnable callback){}
    default boolean isVolatileRevealPrepared(){return true;}
    default void prepareVolatileReveal(){}
    void clearVolatileReveal();
    @Override void close() throws IOException;
}
