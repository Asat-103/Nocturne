package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.util.*
import java.util.concurrent.CompletableFuture
import java.io.IOException

/** UI reads cached public state. Remote actions complete asynchronously. */
interface TownClient : AutoCloseable {
    data class GameSummary(private val gameId: UUID, private val title: String, private val storyteller: String, private val stage: Stage, private val localHost: Boolean) {
        fun gameId() = gameId; fun title() = title; fun storyteller() = storyteller; fun stage() = stage; fun localHost() = localHost
    }
    fun liveGames(town: UUID): List<GameSummary> = snapshot(town).pinnedGame().map { g -> Collections.singletonList(GameSummary(g.gameId(),g.title(),snapshot(town).members().firstOrNull { it.peerId() == g.storytellerId() }?.displayName() ?: "Storyteller",g.stage(),canHost(town))) }.orElse(emptyList())
    fun selectGame(town: UUID,gameId: UUID) { if (!game(town, gameId).isPresent) throw Failure(Code.INVALID_INPUT) }
    fun game(town: UUID,gameId: UUID): Optional<GameView> = snapshot(town).pinnedGame().filter { it.gameId() == gameId }
    fun gameHistory(town: UUID): List<ArchiveView> = snapshot(town).archivedGames()
    fun canInvite(town: UUID) = canHost(town)
    fun isGameSynchronized(town: UUID,game: UUID) = isSynchronized(town) && game(town,game).isPresent
    fun canCreateGame(town: UUID) = canHost(town) && !snapshot(town).pinnedGame().isPresent
    fun canHost(town: UUID,gameId: UUID) = canHost(town) && game(town,gameId).isPresent
    fun digitalRevealAvailable(town: UUID,gameId: UUID) = digitalRevealAvailable(town) && game(town,gameId).isPresent
    data class ChatLine(private val itemId: Long, private val peerId: UUID?, private val author: String, private val text: String, private val mine: Boolean, private val timestampMillis: Long, private val deliveryState: String) {
        constructor(itemId:Long,peerId:UUID?,author:String,text:String,mine:Boolean):this(itemId,peerId,author,text,mine,0,if(mine) "accepted" else "received")
        fun itemId() = itemId; fun peerId() = peerId; fun author() = author; fun text() = text; fun mine() = mine; fun timestampMillis() = timestampMillis; fun deliveryState() = deliveryState
    }
    fun peerId(): UUID
    fun peerId(town: UUID): UUID = peerId()
    fun displayName(): String
    fun listTowns(): List<TownSummary>
    fun snapshot(town: UUID): TownView
    fun catchUp(town: UUID,after: Long,max: Int): CatchUp
    fun storytellerSnapshot(town: UUID,game: UUID): PrivateGrim
    fun createTownAsync(name: String?): CompletableFuture<TownCreated>
    fun submitAsync(town: UUID, command: Command): CompletableFuture<Reply>
    fun claimAsync(town: UUID,game: UUID,token: UUID): CompletableFuture<ClaimOutcome>
    fun sendChatAsync(town: UUID,text: String?): CompletableFuture<Void> = submitAsync(town,SendChat(text)).thenApply { null }
    fun sendChatTrackedAsync(town: UUID,text: String?): CompletableFuture<Long> = sendChatAsync(town,text).thenApply { -1L }
    fun queueCompletedArchive(socialTown: UUID,archive: ArchiveView): CompletableFuture<Void> = failed("Social archive queue unavailable")
    fun pendingCompletedArchives(socialTown: UUID) = 0
    fun chatHistory(town: UUID): List<ChatLine> = emptyList()
    fun inviteAsync(town: UUID): CompletableFuture<String> = failed("Remote invitations unavailable")
    fun joinInviteAsync(link: String?): CompletableFuture<Void> = failed("Remote invitations unavailable")
    fun isSynchronized(town: UUID) = true
    fun isRemote() = false
    fun canHost(town: UUID) = true
    fun digitalRevealAvailable(town: UUID) = true
    fun status() = "Local"
    fun onChanged(callback: Runnable?) {}
    fun isVolatileRevealPrepared() = true
    fun prepareVolatileReveal() {}
    fun clearVolatileReveal()
    @Throws(IOException::class) override fun close()
    private fun <T> failed(message: String): CompletableFuture<T> = CompletableFuture<T>().apply { completeExceptionally(UnsupportedOperationException(message)) }
}
