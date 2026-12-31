package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.File
import java.io.IOException
import java.util.UUID

/** Persistent device-local authority. Private role data stays on the Storyteller.
 * TownAuthority owns game rules and TownCodec owns the existing wire/disk payload.
 * This adapter commits before returning any receipt or volatile reveal. */
class DurableTownService private constructor(folder: File, auth: AuthVerifier) : TownTransport, AutoCloseable {
    class StorageFailure internal constructor(cause: Throwable) : RuntimeException("Town storage unavailable; no role reissue", cause)

    interface StampedAuthority {
        fun stamp(): AuthorityStamp
        fun submitStamped(authSession: Session?, host: AuthorityStamp?, request: Request?): Reply
        fun claimStamped(authSession: Session?, host: AuthorityStamp?, request: ClaimRequest?): ClaimOutcome
        fun snapshotStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?): TownView
        fun catchUpStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?, cursor: Long, limit: Int): CatchUp
        fun storytellerSnapshotStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?, game: UUID?): PrivateGrim
    }

    private data class Loaded(val authorityId: UUID, val generation: Long, val engine: TownAuthority)

    private val file: AtomicTownFile
    private val lease: AtomicTownFile.Lease
    private val engine: TownAuthority
    private val authorityStamp: AuthorityStamp
    private var closed = false
    private var failed = false

    init {
        lease = AtomicTownFile.Lease(File(folder, LOCK))
        file = AtomicTownFile(File(folder, STATE))
        try {
            val state = if (file.exists()) file.read { input ->
                Loaded(TownCodec.id(input), input.readLong(), TownAuthority.readBody(input, auth))
            } else Loaded(UUID.randomUUID(), 0, TownAuthority(auth))
            if (state.generation < 0 || state.generation == Long.MAX_VALUE) throw IOException("Invalid authority generation")
            engine = state.engine
            authorityStamp = AuthorityStamp(state.authorityId, state.generation + 1, UUID.randomUUID())
            save()
        } catch (error: IOException) {
            lease.close()
            throw error
        } catch (error: RuntimeException) {
            lease.close()
            throw error
        }
    }

    private fun usable() {
        if (closed || failed) throw StorageFailure(IOException("Authority closed or uncertain commit"))
    }

    private fun requireStamp(host: AuthorityStamp?) {
        usable()
        if (authorityStamp != host) throw Failure(Code.STALE_AUTHORITY)
    }

    @Throws(IOException::class)
    private fun save() = file.write { out ->
        TownCodec.uuid(out, authorityStamp.authorityId())
        out.writeLong(authorityStamp.generation())
        engine.writeBody(out)
    }

    private fun commit() {
        try {
            save()
        } catch (error: IOException) {
            failed = true
            throw StorageFailure(error)
        } catch (error: RuntimeException) {
            failed = true
            throw StorageFailure(error)
        }
    }

    private inline fun <T> mutate(operation: () -> T): T {
        usable()
        val result = try {
            operation()
        } catch (failure: Failure) {
            commit()
            throw failure
        } catch (failure: RuntimeException) {
            failed = true
            throw failure
        }
        commit()
        return result
    }

    @Synchronized fun stamp(): AuthorityStamp {
        usable()
        return authorityStamp
    }

    @Synchronized fun submitStamped(session: Session?, host: AuthorityStamp?, request: Request?): Reply {
        requireStamp(host)
        return mutate { engine.submit(session, request) }
    }

    @Synchronized fun claimStamped(session: Session?, host: AuthorityStamp?, request: ClaimRequest?): ClaimOutcome {
        requireStamp(host)
        val outcome = try {
            engine.claimAndReveal(session, request)
        } catch (failure: Failure) {
            commit()
            throw failure
        } catch (failure: RuntimeException) {
            failed = true
            throw failure
        }
        // Do not return a private reveal for a claim with an uncertain durable commit.
        try {
            commit()
            return outcome
        } catch (failure: RuntimeException) {
            outcome.reveal().ifPresent { it.close() }
            throw failure
        }
    }

    @Synchronized fun snapshotStamped(s: Session?, host: AuthorityStamp?, town: UUID?): TownView {
        requireStamp(host)
        return engine.snapshot(s, town)
    }
    @Synchronized fun catchUpStamped(s: Session?, host: AuthorityStamp?, town: UUID?, cursor: Long, limit: Int): CatchUp {
        requireStamp(host)
        return engine.catchUp(s, town, cursor, limit)
    }
    @Synchronized fun storytellerSnapshotStamped(s: Session?, host: AuthorityStamp?, town: UUID?, game: UUID?): PrivateGrim {
        requireStamp(host)
        return engine.storytellerSnapshot(s, town, game)
    }

    /** A network adapter receives only the authenticated, stamped entry point. */
    fun remoteEndpoint(): StampedAuthority = object : StampedAuthority {
        override fun stamp(): AuthorityStamp = this@DurableTownService.stamp()
        override fun submitStamped(authSession: Session?, host: AuthorityStamp?, request: Request?): Reply =
            this@DurableTownService.submitStamped(authSession, host, request)
        override fun claimStamped(authSession: Session?, host: AuthorityStamp?, request: ClaimRequest?): ClaimOutcome =
            this@DurableTownService.claimStamped(authSession, host, request)
        override fun snapshotStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?): TownView =
            this@DurableTownService.snapshotStamped(authSession, host, town)
        override fun catchUpStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?, cursor: Long, limit: Int): CatchUp =
            this@DurableTownService.catchUpStamped(authSession, host, town, cursor, limit)
        override fun storytellerSnapshotStamped(authSession: Session?, host: AuthorityStamp?, town: UUID?, game: UUID?): PrivateGrim =
            this@DurableTownService.storytellerSnapshotStamped(authSession, host, town, game)
    }

    @Synchronized override fun submit(session: Session?, request: Request?): Reply =
        submitStamped(session, authorityStamp, request)
    @Synchronized override fun claimAndReveal(session: Session?, request: ClaimRequest?): ClaimOutcome =
        claimStamped(session, authorityStamp, request)
    @Synchronized override fun snapshot(session: Session?, town: UUID?): TownView =
        snapshotStamped(session, authorityStamp, town)
    @Synchronized override fun catchUp(session: Session?, town: UUID?, afterSequence: Long, limit: Int): CatchUp =
        catchUpStamped(session, authorityStamp, town, afterSequence, limit)
    @Synchronized override fun storytellerSnapshot(session: Session?, town: UUID?, game: UUID?): PrivateGrim =
        storytellerSnapshotStamped(session, authorityStamp, town, game)
    @Synchronized fun storytellerTravellers(session: Session?, town: UUID?, game: UUID?): List<TravellerInfo> {
        usable()
        return engine.storytellerTravellers(session, town, game)
    }
    @Synchronized override fun listTowns(session: Session?): List<TownSummary> {
        usable()
        return engine.listTowns(session)
    }

    @Synchronized @Throws(IOException::class)
    override fun close() {
        if (!closed) {
            closed = true
            lease.close()
        }
    }

    companion object {
        private const val STATE = "storyteller-authority.bin"
        private const val LOCK = "storyteller-authority.lock"

        @JvmStatic @Throws(IOException::class)
        fun open(privateAuthorityDir: File, auth: AuthVerifier): DurableTownService =
            DurableTownService(privateAuthorityDir, auth)
    }
}
