package com.nocturne.towns

import java.io.*
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

/** Existing version-one integrity checked private container. Hash detects corruption,
 * not encryption/authentication. The payload and file framing do not change. */
internal class AtomicTownFile(@JvmField val file: File) {
    fun interface Writer {
        @Throws(IOException::class) fun write(out: DataOutputStream)
    }
    fun interface Reader<T> {
        @Throws(IOException::class) fun read(input: DataInputStream): T
    }

    fun exists(): Boolean = file.isFile

    @Throws(IOException::class)
    fun <T> read(reader: Reader<T>): T {
        val size = file.length()
        if (size < HEADER_BYTES || size > MAX_BYTES + HEADER_BYTES.toLong()) throw IOException("Invalid local state size")
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            if (input.readInt() != MAGIC || input.readInt() != VERSION) throw IOException("Unsupported local state format")
            val count = input.readInt()
            if (count < 0 || count > MAX_BYTES || size != count + HEADER_BYTES.toLong()) throw IOException("Corrupt local state length")
            val checksum = ByteArray(32)
            input.readFully(checksum)
            val bytes = ByteArray(count)
            // Keep the original framing, digest comparison, exact reader consumption and payload wipe.
            input.readFully(bytes)
            try {
                if (!MessageDigest.isEqual(checksum, hash(bytes))) throw IOException("Local state checksum mismatch")
                return DataInputStream(ByteArrayInputStream(bytes)).use { payload ->
                    val result = reader.read(payload)
                    if (payload.read() != -1) throw IOException("Unconsumed local state")
                    result
                }
            } finally {
                bytes.fill(0)
            }
        }
    }

    @Throws(IOException::class)
    fun write(writer: Writer) {
        val directory = file.parentFile
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create private state directory")
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { writer.write(it) }
        val bytes = buffer.toByteArray()
        val temp = File(directory, file.name + ".pending")
        try {
            if (bytes.size > MAX_BYTES) throw IOException("Local state limit exceeded; no partial commit")
            FileOutputStream(temp).use { fileOut ->
                DataOutputStream(BufferedOutputStream(fileOut)).use { data ->
                    data.writeInt(MAGIC)
                    data.writeInt(VERSION)
                    data.writeInt(bytes.size)
                    data.write(hash(bytes))
                    data.write(bytes)
                    data.flush()
                    fileOut.fd.sync()
                }
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            // Same-folder atomic replacement and best-effort directory sync; no stronger claim about power loss.
            try {
                FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) }
            } catch (_: IOException) {
            } catch (_: UnsupportedOperationException) {
            }
        } finally {
            bytes.fill(0)
            if (temp.exists()) temp.delete()
        }
    }

    internal class Lease @Throws(IOException::class) constructor(path: File) : AutoCloseable {
        private val file: RandomAccessFile
        private val lock: FileLock
        init {
            val parent = path.parentFile
            if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create local lease directory")
            val candidate = RandomAccessFile(path, "rw")
            try {
                lock = candidate.channel.tryLock() ?: throw IOException("Authority store already open")
            } catch (error: OverlappingFileLockException) {
                candidate.close()
                throw IOException("Authority store already open", error)
            } catch (error: IOException) {
                candidate.close()
                throw error
            } catch (error: RuntimeException) {
                candidate.close()
                throw error
            }
            file = candidate
        }
        @Throws(IOException::class)
        override fun close() {
            try {
                lock.release()
            } finally {
                file.close()
            }
        }
    }

    private companion object {
        private const val MAGIC = 0x4e544f57
        private const val VERSION = 1
        private const val MAX_BYTES = 64 * 1024 * 1024
        private const val HEADER_BYTES = 44
        @Throws(IOException::class)
        fun hash(bytes: ByteArray): ByteArray = try {
            MessageDigest.getInstance("SHA-256").digest(bytes)
        } catch (error: Exception) {
            throw IOException("Missing checksum primitive", error)
        }
    }
}
