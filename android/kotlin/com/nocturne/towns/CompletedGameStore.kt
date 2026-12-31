package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.File
import java.io.IOException
import java.util.UUID

/** Only completed public archives enter this device-local history.
 * Explicit final publication is the sole source of published assignments. */
class CompletedGameStore @Throws(IOException::class) constructor(privateDir: File) : AutoCloseable {
    @JvmRecord data class Saved(val socialTown: UUID?, val archive: ArchiveView, val publicationPending: Boolean)

    private val file: AtomicTownFile
    private val lease: AtomicTownFile.Lease
    private val games = ArrayList<Saved>()
    private var closed = false

    init {
        lease = AtomicTownFile.Lease(File(privateDir, "completed-games.lock"))
        file = AtomicTownFile(File(privateDir, "completed-games.bin"))
        try {
            if (file.exists()) file.read { input ->
                val n = TownCodec.count(input)
                TownCodec.check(n <= 1000, "Too many local completed games")
                repeat(n) {
                    val saved = Saved(TownCodec.uuid(input), TownCodec.archive(input), input.readBoolean())
                    SocialArchiveStore.validate(saved.archive)
                    if ((saved.publicationPending && saved.socialTown == null) || find(saved.archive.gameId()) != null) {
                        throw IOException("Invalid completed game record")
                    }
                    games.add(saved)
                }
                true
            }
        } catch (error: IOException) {
            lease.close()
            throw error
        } catch (error: RuntimeException) {
            lease.close()
            throw error
        }
    }

    private fun ready() {
        if (closed) throw IllegalStateException("Completed game store closed")
    }

    private fun find(game: UUID?): Saved? = games.firstOrNull { it.archive.gameId() == game }

    @Throws(IOException::class)
    private fun write() = file.write { out ->
        TownCodec.rows(out, games.size)
        for (entry in games) {
            TownCodec.uuid(out, entry.socialTown)
            TownCodec.archive(out, entry.archive)
            out.writeBoolean(entry.publicationPending)
        }
    }

    @Synchronized @Throws(IOException::class)
    fun save(socialTown: UUID?, completed: ArchiveView?, storytellerPublish: Boolean): Saved {
        ready()
        SocialArchiveStore.validate(completed)
        if (storytellerPublish && socialTown == null) throw IllegalArgumentException("No social Town selected")
        val archive = completed!!
        val prior = find(archive.gameId())
        if (prior != null) {
            if (prior.archive != archive || prior.socialTown != socialTown) throw IOException("Conflicting completed game")
            return prior
        }
        if (games.size >= 1000) throw IOException("Completed game storage full")
        val saved = Saved(socialTown, archive, storytellerPublish)
        games.add(saved)
        try {
            write()
        } catch (error: IOException) {
            games.remove(saved)
            throw error
        }
        return saved
    }

    @Synchronized fun all(): List<Saved> {
        ready()
        return TownProtocol.immutableList(ArrayList(games))
    }
    @Synchronized fun pending(socialTown: UUID?): List<Saved> {
        ready()
        return TownProtocol.immutableList(games.filter { it.publicationPending && socialTown == it.socialTown })
    }
    @Synchronized fun archives(socialTown: UUID?): List<ArchiveView> {
        ready()
        return TownProtocol.immutableList(games.filter { socialTown == it.socialTown }.map { it.archive })
    }

    /** Mark only after a durable social queue accepts the exact public archive. */
    @Synchronized @Throws(IOException::class)
    fun markQueued(gameId: UUID?, socialTown: UUID?) {
        ready()
        val old = find(gameId) ?: return
        if (!old.publicationPending || old.socialTown != socialTown) return
        val index = games.indexOf(old)
        games[index] = old.copy(publicationPending = false)
        try {
            write()
        } catch (error: IOException) {
            games[index] = old
            throw error
        }
    }

    @Synchronized @Throws(IOException::class)
    override fun close() {
        if (!closed) {
            closed = true
            lease.close()
        }
    }
}
