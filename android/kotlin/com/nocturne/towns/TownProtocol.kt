package com.nocturne.towns

import java.util.*
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Transport independent immutable Town contracts. Private role data never forms a public event. */
class TownProtocol private constructor() {
    companion object {
        @JvmStatic fun <T> immutableList(source: List<T>): List<T> = Collections.unmodifiableList(ArrayList(source).also { copy -> copy.forEach { Objects.requireNonNull(it) } })
        @JvmStatic fun standardSplit(count: Int, kind: ScriptKind?): Distribution {
            if (kind == null || count < 5 || count > (if (kind == ScriptKind.TEENSYVILLE) 7 else 20)) throw Failure(Code.PLAYER_LIMIT)
            val base = minOf(15, count)
            val row = arrayOf(intArrayOf(3,0,1,1),intArrayOf(3,1,1,1),intArrayOf(5,0,1,1),intArrayOf(5,1,1,1),intArrayOf(5,2,1,1),intArrayOf(7,0,2,1),intArrayOf(7,1,2,1),intArrayOf(7,2,2,1),intArrayOf(9,0,3,1),intArrayOf(9,1,3,1),intArrayOf(9,2,3,1))[base-5]
            return Distribution(row[0],row[1],row[2],row[3], count-base)
        }
    }
    class Failure(private val code: Code) : RuntimeException(code.name) { fun code() = code }
    fun interface AuthVerifier { fun require(session: Session?): Peer }
    sealed interface Command
    sealed interface Reply
    sealed interface DurableEvent
    enum class Code { NOT_AUTHENTICATED, NOT_AUTHORIZED, INVALID_INPUT, REQUEST_CONFLICT, STALE_MEMBERSHIP, STALE_GAME, STALE_REVISION, STALE_CURSOR, INVITE_INVALID, ALREADY_MEMBER, PARTICIPANT_ACTIVE, GAME_PINNED, WRONG_STAGE, NOT_PLAYER, PLAYER_LIMIT, COUNT_MISMATCH, BAG_INVALID, TOKEN_UNAVAILABLE, ALREADY_CLAIMED, NOT_CLAIMANT, REVEAL_CONSUMED, UNCLAIMED, STALE_AUTHORITY, REPLICA_CONFLICT, REPLICA_REVOKED }
    enum class ScriptKind { FULL, TEENSYVILLE }
    enum class Team { TOWNSFOLK, OUTSIDER, MINION, DEMON, TRAVELLER }
    enum class Stage { JOINING, LOCKED, DRAWING, PLAYING }
    enum class Phase { NIGHT, DAY }
    enum class Winner { GOOD, EVIL, OTHER }
    enum class Change { GAME_CREATED, JOINED, LEFT, LOCKED, PREPARING, BAG_PUBLISHED, CLAIMED, PLAY_STARTED, SEATING, PHASE, STATUS }
    data class AuthorityStamp(private val authorityId: UUID, private val generation: Long, private val hostSession: UUID) {
        fun authorityId() = authorityId
        fun generation() = generation
        fun hostSession() = hostSession
    }
    data class Session(private val handle: UUID?) {
        fun handle() = handle
        override fun toString() = "Session[private]"
    }
    data class Peer(private val id: UUID, private val displayName: String) {
        fun id() = id
        fun displayName() = displayName
    }
    data class PublicCharacter(private val id: String?, private val name: String?, private val team: String?, private val ability: String?) {
        fun id() = id
        fun name() = name
        fun team() = team
        fun ability() = ability
    }
    class ScriptRef(private val id: String?, private val title: String?, private val kind: ScriptKind?, roster: List<PublicCharacter>?) {
        fun id() = id
        fun title() = title
        fun kind() = kind
        private val roster = immutableList(roster ?: emptyList())
        fun roster() = roster
        constructor(id: String?, title: String?, kind: ScriptKind?) : this(id, title, kind, emptyList())
        override fun equals(other: Any?) = other is ScriptRef && id == other.id && title == other.title && kind == other.kind && roster == other.roster
        override fun hashCode(): Int = listOf(id, title, kind, roster).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "ScriptRef[id=$id, title=$title, kind=$kind, roster=$roster]"
    }
    data class Distribution(private val townsfolk: Int, private val outsiders: Int, private val minions: Int, private val demons: Int, private val travellers: Int) {
        fun townsfolk() = townsfolk
        fun outsiders() = outsiders
        fun minions() = minions
        fun demons() = demons
        fun travellers() = travellers
        fun total() = townsfolk + outsiders + minions + demons + travellers
        fun count(team: Team) = when (team) { Team.TOWNSFOLK -> townsfolk; Team.OUTSIDER -> outsiders; Team.MINION -> minions; Team.DEMON -> demons; Team.TRAVELLER -> travellers }
    }
    data class RoleSpec(private val id: String?, private val label: String?, private val team: Team?) {
        fun id() = id
        fun label() = label
        fun team() = team
        override fun toString() = "RoleSpec[private]"
    }
    data class CreateTown(private val name: String?) : Command {
        fun name() = name
    }
    data class InviteMember(private val peerId: UUID?) : Command {
        fun peerId() = peerId
    }
    data class AcceptInvite(private val inviteId: UUID?) : Command {
        fun inviteId() = inviteId
    }
    data class RemoveMember(private val peerId: UUID?) : Command {
        fun peerId() = peerId
    }
    data class SendChat(private val text: String?) : Command {
        fun text() = text
    }
    data class CreateGame(private val title: String?, private val script: ScriptRef?) : Command {
        fun title() = title
        fun script() = script
    }
    data class JoinGame(private val gameId: UUID?) : Command {
        fun gameId() = gameId
    }
    data class LeaveGame(private val gameId: UUID?) : Command {
        fun gameId() = gameId
    }
    data class LockGame(private val gameId: UUID?, private val expectedRevision: Long, private val count: Int) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun count() = count
    }
    class SetBag(private val gameId: UUID?, private val expectedRevision: Long, roles: List<RoleSpec>?, private val adjustmentReason: String?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        private val roles = roles?.let { immutableList(it) }
        fun roles() = roles
        fun adjustmentReason() = adjustmentReason
        override fun equals(other: Any?) = other is SetBag && gameId == other.gameId && expectedRevision == other.expectedRevision && roles == other.roles && adjustmentReason == other.adjustmentReason
        override fun hashCode(): Int = listOf(gameId, expectedRevision, roles, adjustmentReason).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "SetBag[private]"
    }
    data class BagEntry(private val actual: RoleSpec?, private val shown: RoleSpec?) {
        fun actual() = actual
        fun shown() = shown
        override fun toString() = "BagEntry[private]"
    }
    class SetPrivateBag(private val gameId: UUID?, private val expectedRevision: Long, entries: List<BagEntry>?, private val adjustmentReason: String?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        private val entries = entries?.let { immutableList(it) }
        fun entries() = entries
        fun adjustmentReason() = adjustmentReason
        override fun equals(other: Any?) = other is SetPrivateBag && gameId == other.gameId && expectedRevision == other.expectedRevision && entries == other.entries && adjustmentReason == other.adjustmentReason
        override fun hashCode(): Int = listOf(gameId, expectedRevision, entries, adjustmentReason).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "SetPrivateBag[private]"
    }
    data class UpdatePrivateRole(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?, private val actual: RoleSpec?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
        fun actual() = actual
        override fun toString() = "UpdatePrivateRole[private]"
    }
    data class PublishBag(private val gameId: UUID?, private val expectedRevision: Long) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
    }
    class PublishGardenedBag(private val gameId: UUID?, private val expectedRevision: Long, seats: List<UUID>?, entries: List<BagEntry>?, private val adjustmentReason: String?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        private val seats = seats?.let { immutableList(it) }
        fun seats() = seats
        private val entries = entries?.let { immutableList(it) }
        fun entries() = entries
        fun adjustmentReason() = adjustmentReason
        override fun equals(other: Any?) = other is PublishGardenedBag && gameId == other.gameId && expectedRevision == other.expectedRevision && seats == other.seats && entries == other.entries && adjustmentReason == other.adjustmentReason
        override fun hashCode(): Int = listOf(gameId, expectedRevision, seats, entries, adjustmentReason).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "PublishGardenedBag[private]"
    }
    data class ClaimToken(private val gameId: UUID?, private val tokenId: UUID?) : Command {
        fun gameId() = gameId
        fun tokenId() = tokenId
    }
    data class StartGame(private val gameId: UUID?, private val expectedRevision: Long) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
    }
    class ReorderSeats(private val gameId: UUID?, private val expectedRevision: Long, seatOrder: List<UUID>?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        private val seatOrder = seatOrder?.let { immutableList(it) }
        fun seatOrder() = seatOrder
        override fun equals(other: Any?) = other is ReorderSeats && gameId == other.gameId && expectedRevision == other.expectedRevision && seatOrder == other.seatOrder
        override fun hashCode(): Int = listOf(gameId, expectedRevision, seatOrder).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "ReorderSeats[gameId=$gameId, expectedRevision=$expectedRevision, seatOrder=$seatOrder]"
    }
    data class AdvancePhase(private val gameId: UUID?, private val expectedRevision: Long) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
    }
    data class SetPublicPhase(private val gameId: UUID?, private val expectedRevision: Long, private val phase: Phase?, private val cycle: Int) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun phase() = phase
        fun cycle() = cycle
    }
    data class SetPublicSeatName(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?, private val name: String?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
        fun name() = name
    }
    data class SetSeatStatus(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?, private val alive: Boolean, private val deadVoteAvailable: Boolean) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
        fun alive() = alive
        fun deadVoteAvailable() = deadVoteAvailable
    }
    data class AddTraveller(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?, private val character: PublicCharacter?, private val evil: Boolean) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
        fun character() = character
        fun evil() = evil
        override fun toString() = "AddTraveller[private]"
    }
    data class RemoveTraveller(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
    }
    data class UpdateTraveller(private val gameId: UUID?, private val expectedRevision: Long, private val peerId: UUID?, private val character: PublicCharacter?, private val evil: Boolean) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun peerId() = peerId
        fun character() = character
        fun evil() = evil
        override fun toString() = "UpdateTraveller[private]"
    }
    data class TravellerInfo(private val peerId: UUID, private val character: PublicCharacter, private val evil: Boolean) {
        fun peerId() = peerId
        fun character() = character
        fun evil() = evil
        override fun toString() = "TravellerInfo[private alignment]"
    }
    data class FinishGame(private val gameId: UUID?, private val expectedRevision: Long, private val winner: Winner?, private val publishGrim: Boolean) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
        fun winner() = winner
        fun publishGrim() = publishGrim
    }
    data class CancelGame(private val gameId: UUID?, private val expectedRevision: Long) : Command {
        fun gameId() = gameId
        fun expectedRevision() = expectedRevision
    }
    data class Request(private val requestId: UUID?, private val townId: UUID?, private val membershipEpoch: Long, private val command: Command?) {
        fun requestId() = requestId
        fun townId() = townId
        fun membershipEpoch() = membershipEpoch
        fun command() = command
        override fun toString() = "Request[id=$requestId, town=$townId, command=${command?.javaClass?.simpleName}]"
    }
    data class ClaimRequest(private val requestId: UUID?, private val townId: UUID?, private val membershipEpoch: Long, private val gameId: UUID?, private val tokenId: UUID?) {
        fun requestId() = requestId
        fun townId() = townId
        fun membershipEpoch() = membershipEpoch
        fun gameId() = gameId
        fun tokenId() = tokenId
    }
    data class TownCreated(private val townId: UUID, private val sequence: Long, private val membershipEpoch: Long) : Reply {
        fun townId() = townId
        fun sequence() = sequence
        fun membershipEpoch() = membershipEpoch
    }
    data class Invitation(private val townId: UUID, private val inviteId: UUID, private val intendedPeer: UUID) : Reply {
        fun townId() = townId
        fun inviteId() = inviteId
        fun intendedPeer() = intendedPeer
        override fun toString() = "Invitation[private, town=$townId]"
    }
    data class Receipt(private val sequence: Long, private val membershipEpoch: Long, private val gameId: UUID?, private val revision: Long) : Reply {
        fun sequence() = sequence
        fun membershipEpoch() = membershipEpoch
        fun gameId() = gameId
        fun revision() = revision
    }
    data class Claimed(private val gameId: UUID, private val tokenId: UUID, private val sequence: Long, private val membershipEpoch: Long, private val revision: Long) : Reply {
        fun gameId() = gameId
        fun tokenId() = tokenId
        fun sequence() = sequence
        fun membershipEpoch() = membershipEpoch
        fun revision() = revision
    }
    data class ClaimOutcome(private val receipt: Claimed, private val reveal: Optional<EphemeralReveal>) {
        fun receipt() = receipt
        fun reveal() = reveal
        override fun toString() = "ClaimOutcome[receipt=$receipt, reveal=private]"
    }
    data class MemberView(private val peerId: UUID, private val displayName: String, private val owner: Boolean) {
        fun peerId() = peerId
        fun displayName() = displayName
        fun owner() = owner
    }
    data class SeatView(private val peerId: UUID, private val displayName: String, private val alive: Boolean, private val deadVoteAvailable: Boolean, private val claimed: Boolean) {
        fun peerId() = peerId
        fun displayName() = displayName
        fun alive() = alive
        fun deadVoteAvailable() = deadVoteAvailable
        fun claimed() = claimed
    }
    data class SlotView(private val number: Int, private val tokenId: UUID, private val claimed: Boolean) {
        fun number() = number
        fun tokenId() = tokenId
        fun claimed() = claimed
    }
    class GameView(private val gameId: UUID, private val storytellerId: UUID, private val title: String, private val script: ScriptRef, private val stage: Stage, private val lockedCount: Int, private val revision: Long, private val phase: Phase?, private val cycle: Int, seats: List<SeatView>, availableTokens: List<UUID>, slots: List<SlotView>) {
        fun gameId() = gameId
        fun storytellerId() = storytellerId
        fun title() = title
        fun script() = script
        fun stage() = stage
        fun lockedCount() = lockedCount
        fun revision() = revision
        fun phase() = phase
        fun cycle() = cycle
        private val seats = immutableList(seats)
        fun seats() = seats
        private val availableTokens = immutableList(availableTokens)
        fun availableTokens() = availableTokens
        private val slots = immutableList(slots)
        fun slots() = slots
        override fun equals(other: Any?) = other is GameView && gameId == other.gameId && storytellerId == other.storytellerId && title == other.title && script == other.script && stage == other.stage && lockedCount == other.lockedCount && revision == other.revision && phase == other.phase && cycle == other.cycle && seats == other.seats && availableTokens == other.availableTokens && slots == other.slots
        override fun hashCode(): Int = listOf(gameId, storytellerId, title, script, stage, lockedCount, revision, phase, cycle, seats, availableTokens, slots).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "GameView[gameId=$gameId, storytellerId=$storytellerId, title=$title, script=$script, stage=$stage, lockedCount=$lockedCount, revision=$revision, phase=$phase, cycle=$cycle, seats=$seats, availableTokens=$availableTokens, slots=$slots]"
    }
    data class PublishedRole(private val peerId: UUID, private val roleId: String, private val roleLabel: String, private val team: Team) {
        fun peerId() = peerId
        fun roleId() = roleId
        fun roleLabel() = roleLabel
        fun team() = team
    }
    class ArchiveView(private val gameId: UUID, private val storytellerId: UUID, private val title: String, private val script: ScriptRef, private val playerCount: Int, private val finalCycle: Int, private val winner: Winner, seats: List<SeatView>, publishedGrim: Optional<List<PublishedRole>>) {
        fun gameId() = gameId
        fun storytellerId() = storytellerId
        fun title() = title
        fun script() = script
        fun playerCount() = playerCount
        fun finalCycle() = finalCycle
        fun winner() = winner
        private val seats = immutableList(seats)
        fun seats() = seats
        private val publishedGrim = publishedGrim.map { immutableList(it) }
        fun publishedGrim() = publishedGrim
        override fun equals(other: Any?) = other is ArchiveView && gameId == other.gameId && storytellerId == other.storytellerId && title == other.title && script == other.script && playerCount == other.playerCount && finalCycle == other.finalCycle && winner == other.winner && seats == other.seats && publishedGrim == other.publishedGrim
        override fun hashCode(): Int = listOf(gameId, storytellerId, title, script, playerCount, finalCycle, winner, seats, publishedGrim).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "ArchiveView[gameId=$gameId, storytellerId=$storytellerId, title=$title, script=$script, playerCount=$playerCount, finalCycle=$finalCycle, winner=$winner, seats=$seats, publishedGrim=$publishedGrim]"
    }
    data class TownOpened(private val name: String, private val owner: MemberView) : DurableEvent {
        fun name() = name
        fun owner() = owner
    }
    data class MemberJoined(private val member: MemberView) : DurableEvent {
        fun member() = member
    }
    data class MemberRemoved(private val peerId: UUID) : DurableEvent {
        fun peerId() = peerId
    }
    data class ChatPosted(private val author: UUID, private val text: String) : DurableEvent {
        fun author() = author
        fun text() = text
    }
    data class GameChanged(private val kind: Change, private val game: GameView) : DurableEvent {
        fun kind() = kind
        fun game() = game
    }
    data class GameArchived(private val archive: ArchiveView) : DurableEvent {
        fun archive() = archive
    }
    data class GameCancelled(private val gameId: UUID, private val storytellerId: UUID, private val title: String, private val script: ScriptRef, private val joinedCount: Int) : DurableEvent {
        fun gameId() = gameId
        fun storytellerId() = storytellerId
        fun title() = title
        fun script() = script
        fun joinedCount() = joinedCount
    }
    data class EventFrame(private val townId: UUID, private val sequence: Long, private val membershipEpoch: Long, private val payload: DurableEvent) {
        fun townId() = townId
        fun sequence() = sequence
        fun membershipEpoch() = membershipEpoch
        fun payload() = payload
    }
    data class TownSummary(private val townId: UUID, private val name: String, private val membershipEpoch: Long, private val sequence: Long) {
        fun townId() = townId
        fun name() = name
        fun membershipEpoch() = membershipEpoch
        fun sequence() = sequence
    }
    class TownView(private val townId: UUID, private val name: String, private val membershipEpoch: Long, private val sequence: Long, members: List<MemberView>, private val pinnedGame: Optional<GameView>, archivedGames: List<ArchiveView>) {
        fun townId() = townId
        fun name() = name
        fun membershipEpoch() = membershipEpoch
        fun sequence() = sequence
        private val members = immutableList(members)
        fun members() = members
        fun pinnedGame() = pinnedGame
        private val archivedGames = immutableList(archivedGames)
        fun archivedGames() = archivedGames
        override fun equals(other: Any?) = other is TownView && townId == other.townId && name == other.name && membershipEpoch == other.membershipEpoch && sequence == other.sequence && members == other.members && pinnedGame == other.pinnedGame && archivedGames == other.archivedGames
        override fun hashCode(): Int = listOf(townId, name, membershipEpoch, sequence, members, pinnedGame, archivedGames).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "TownView[townId=$townId, name=$name, membershipEpoch=$membershipEpoch, sequence=$sequence, members=$members, pinnedGame=$pinnedGame, archivedGames=$archivedGames]"
    }
    class CatchUp(private val earliestVisibleSequence: Long, private val nextCursor: Long, private val headSequence: Long, private val membershipEpoch: Long, events: List<EventFrame>) {
        fun earliestVisibleSequence() = earliestVisibleSequence
        fun nextCursor() = nextCursor
        fun headSequence() = headSequence
        fun membershipEpoch() = membershipEpoch
        private val events = immutableList(events)
        fun events() = events
        override fun equals(other: Any?) = other is CatchUp && earliestVisibleSequence == other.earliestVisibleSequence && nextCursor == other.nextCursor && headSequence == other.headSequence && membershipEpoch == other.membershipEpoch && events == other.events
        override fun hashCode(): Int = listOf(earliestVisibleSequence, nextCursor, headSequence, membershipEpoch, events).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "CatchUp[earliestVisibleSequence=$earliestVisibleSequence, nextCursor=$nextCursor, headSequence=$headSequence, membershipEpoch=$membershipEpoch, events=$events]"
    }
    data class PrivateSeat(private val peerId: UUID, private val tokenId: UUID, private val role: RoleSpec, private val shownRole: RoleSpec, private val revealConsumed: Boolean) {
        fun peerId() = peerId
        fun tokenId() = tokenId
        fun role() = role
        fun shownRole() = shownRole
        fun revealConsumed() = revealConsumed
        override fun toString() = "PrivateSeat[private]"
    }
    class PrivateGrim(private val townId: UUID, private val gameId: UUID, private val revision: Long, private val standardSplit: Distribution?, selectedBag: List<RoleSpec>, shownBag: List<RoleSpec>, private val adjustmentReason: String?, assigned: List<PrivateSeat>) {
        fun townId() = townId
        fun gameId() = gameId
        fun revision() = revision
        fun standardSplit() = standardSplit
        private val selectedBag = immutableList(selectedBag)
        fun selectedBag() = selectedBag
        private val shownBag = immutableList(shownBag)
        fun shownBag() = shownBag
        fun adjustmentReason() = adjustmentReason
        private val assigned = immutableList(assigned)
        fun assigned() = assigned
        override fun equals(other: Any?) = other is PrivateGrim && townId == other.townId && gameId == other.gameId && revision == other.revision && standardSplit == other.standardSplit && selectedBag == other.selectedBag && shownBag == other.shownBag && adjustmentReason == other.adjustmentReason && assigned == other.assigned
        override fun hashCode(): Int = listOf(townId, gameId, revision, standardSplit, selectedBag, shownBag, adjustmentReason, assigned).fold(0) { h, value -> 31 * h + (value?.hashCode() ?: 0) }
        override fun toString() = "PrivateGrim[private, game=$gameId]"
    }
    class EphemeralReveal internal constructor(role: RoleSpec) : AutoCloseable {
        companion object {
            const val REVEAL_MILLIS = 7000L
            private val timer = ScheduledThreadPoolExecutor(1) { r -> Thread(r, "Nocturne-Ephemeral-Reveal").apply { isDaemon = true } }.apply { removeOnCancelPolicy = true }
        }
        private val id = role.id()!!.toCharArray()
        private val label = role.label()!!.toCharArray()
        private var deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REVEAL_MILLIS)
        private var team = role.team()
        private var closed = false
        private var expiration: ScheduledFuture<*>? = timer.schedule(::close, REVEAL_MILLIS, TimeUnit.MILLISECONDS)
        private fun open() { if (System.nanoTime() - deadline >= 0) close(); if (closed) throw IllegalStateException("Reveal closed") }
        @Synchronized fun limitToLocalTap(tapNanos: Long) {
            if (closed) return
            val now = System.nanoTime()
            val elapsed = (now - tapNanos).let { if (it < 0) REVEAL_MILLIS * 1_000_000L else it }
            val left = REVEAL_MILLIS * 1_000_000L - elapsed
            if (left <= 0) { close(); return }
            if (left < deadline - now) { deadline = now + left; expiration?.cancel(false); expiration = timer.schedule(::close, left, TimeUnit.NANOSECONDS) }
        }
        @Synchronized fun remainingMillis(): Long { if (closed) return 0; val nanos = deadline - System.nanoTime(); if (nanos <= 0) { close(); return 0 }; return minOf(REVEAL_MILLIS, TimeUnit.NANOSECONDS.toMillis(nanos)+1) }
        @Synchronized fun copyRoleId(): CharArray { open(); return id.clone() }
        @Synchronized fun copyRoleLabel(): CharArray { open(); return label.clone() }
        @Synchronized fun team(): Team { open(); return team!! }
        @Synchronized override fun close() { if (closed) return; id.fill('\u0000'); label.fill('\u0000'); team = null; closed = true; expiration?.cancel(false); expiration = null }
        override fun toString() = "EphemeralReveal[private]"
    }
    interface TownTransport {
        fun submit(session: Session?, request: Request?): Reply
        fun listTowns(session: Session?): List<TownSummary>
        fun snapshot(session: Session?, town: UUID?): TownView
        fun catchUp(session: Session?, town: UUID?, afterSequence: Long, limit: Int): CatchUp
        fun storytellerSnapshot(session: Session?, town: UUID?, game: UUID?): PrivateGrim
        fun claimAndReveal(session: Session?, request: ClaimRequest?): ClaimOutcome
    }
}
