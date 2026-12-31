package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.UUID

/** Queue only already-completed public game archives. Sender/town/publication
 * identities continue to isolate deduplication; live role data is never queued. */
internal class SocialArchiveStore @Throws(IOException::class) constructor(dir: File) {
    @JvmRecord data class Entry(val town: UUID, val author: UUID, val publication: UUID, val archive: ArchiveView, val pending: Boolean)

    private val file = AtomicTownFile(File(dir, "nearby-public-archives.bin"))
    private val entries = ArrayList<Entry>()

    init {
        if (file.exists()) file.read { input ->
            val n = TownCodec.count(input)
            TownCodec.check(n <= 1000, "Too many nearby archives")
            repeat(n) {
                val entry = Entry(TownCodec.id(input), TownCodec.id(input), TownCodec.id(input), TownCodec.archive(input), input.readBoolean())
                validate(entry.archive)
                if (find(entry.town, entry.author, entry.publication) != null) throw IOException("Duplicate archive publication")
                entries.add(entry)
            }
            true
        }
    }

    private fun find(town: UUID, author: UUID, publication: UUID): Entry? =
        entries.firstOrNull { it.town == town && it.author == author && it.publication == publication }

    @Throws(IOException::class)
    private fun save() = file.write { out ->
        TownCodec.rows(out, entries.size)
        for (entry in entries) {
            TownCodec.uuid(out, entry.town)
            TownCodec.uuid(out, entry.author)
            TownCodec.uuid(out, entry.publication)
            TownCodec.archive(out, entry.archive)
            out.writeBoolean(entry.pending)
        }
    }

    @Synchronized @Throws(IOException::class)
    fun queue(town: UUID, author: UUID, archive: ArchiveView?): Entry {
        validate(archive)
        val completed = archive!!
        for (entry in entries) {
            if (entry.town == town && entry.author == author && entry.archive.gameId() == completed.gameId()) {
                if (entry.archive != completed) throw IOException("Conflicting completed archive")
                return entry
            }
        }
        if (entries.size >= 1000) throw IOException("Archive storage full")
        val entry = Entry(town, author, UUID.randomUUID(), completed, true)
        entries.add(entry)
        try {
            save()
        } catch (error: IOException) {
            entries.remove(entry)
            throw error
        }
        return entry
    }

    @Synchronized @Throws(IOException::class)
    fun accept(town: UUID, author: UUID, publication: UUID, archive: ArchiveView?) {
        validate(archive)
        val completed = archive!!
        val old = find(town, author, publication)
        if (old != null) {
            if (old.archive != completed) throw IOException("Conflicting archive publication")
            if (old.pending) markSent(old)
            return
        }
        for (entry in entries) {
            if (entry.town == town && entry.author == author && entry.archive.gameId() == completed.gameId()) {
                if (entry.archive != completed) throw IOException("Conflicting archive game")
                return
            }
        }
        if (entries.size >= 1000) throw IOException("Archive storage full")
        val entry = Entry(town, author, publication, completed, false)
        entries.add(entry)
        try {
            save()
        } catch (error: IOException) {
            entries.remove(entry)
            throw error
        }
    }

    @Synchronized @Throws(IOException::class)
    fun markSent(old: Entry) {
        val current = find(old.town, old.author, old.publication) ?: return
        if (!current.pending) return
        val index = entries.indexOf(current)
        entries[index] = current.copy(pending = false)
        try {
            save()
        } catch (error: IOException) {
            entries[index] = current
            throw error
        }
    }

    @Synchronized fun pending(town: UUID?, author: UUID?): List<Entry> =
        Collections.unmodifiableList(entries.filter { it.pending && it.town == town && it.author == author })

    @Synchronized fun archives(town: UUID?): List<ArchiveView> {
        val result = ArrayList<ArchiveView>()
        val seen = HashSet<UUID>()
        for (entry in entries) {
            if (entry.town == town && seen.add(entry.archive.gameId())) result.add(entry.archive)
        }
        return Collections.unmodifiableList(result)
    }

    companion object {
        @JvmStatic @Throws(IOException::class)
        fun validate(a: ArchiveView?) {
            if (a == null || a.gameId() == null || a.storytellerId() == null || a.title() == null || a.title().length > 200 ||
                a.script() == null || a.winner() == null || a.playerCount() < 5 || a.playerCount() > 20 || a.finalCycle() < 1 ||
                a.seats().size < a.playerCount() || a.seats().size > 20 || a.seats().size - a.playerCount() > 5) {
                throw IOException("Invalid completed nearby archive")
            }
            val seats = HashSet<UUID>()
            for (seat in a.seats()) {
                if (seat.peerId() == null || seat.displayName() == null || !seats.add(seat.peerId())) throw IOException("Invalid archive seat")
            }
            if (a.publishedGrim().isPresent) {
                val roles = a.publishedGrim().get()
                val ids = HashSet<UUID>()
                if (roles.size != seats.size) throw IOException("Invalid explicit final reveal")
                for (role in roles) {
                    if (role == null || role.roleId() == null || role.roleLabel() == null || role.team() == null ||
                        !seats.contains(role.peerId()) || !ids.add(role.peerId())) throw IOException("Invalid explicit published assignment")
                }
            }
        }
    }
}
