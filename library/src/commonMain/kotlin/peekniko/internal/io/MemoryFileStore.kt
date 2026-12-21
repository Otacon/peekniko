package peekniko.internal.io

import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.files.FileNotFoundException
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
internal class MemoryFileStore : FileStore {
    private val files = AtomicReference(emptyMap<String, ByteArray>())
    private val lockOwner = AtomicLong(NO_OWNER)
    private var lockDepth = 0

    override fun write(path: String, bytes: ByteArray) {
        path.requireValidPath()
        val copy = bytes.copyOf()
        update { files ->
            files.requireNoClashWith(path)
            files + (path to copy)
        }
    }

    override fun read(path: String): ByteArray {
        path.requireValidPath()
        return (files.load()[path] ?: throw FileNotFoundException("No such file: $path")).copyOf()
    }

    override fun size(path: String): Long? {
        path.requireValidPath()
        return files.load()[path]?.size?.toLong()
    }

    override fun list(path: String): List<String> {
        path.requireValidPath(allowRoot = true)
        val prefix = if (path.isEmpty()) "" else "$path/"
        return files.load().keys
            .filter { it.startsWith(prefix) }
            .map { it.substring(prefix.length).substringBefore('/') }
            .distinct()
            .sorted()
    }

    override fun delete(path: String) {
        path.requireValidPath()
        val prefix = "$path/"
        update { files -> files.filterKeys { it != path && !it.startsWith(prefix) } }
    }

    override fun absolutePath(path: String): String? = null

    override fun source(path: String): RawSource {
        path.requireValidPath()
        val bytes = files.load()[path] ?: throw FileNotFoundException("No such file: $path")
        // The stored arrays are never changed, only replaced, so the buffer can copy from it without locking.
        return Buffer().apply { write(bytes) }
    }

    override fun <T> withLock(block: () -> T): T {
        val thread = currentThreadId()
        if (lockOwner.load() != thread) {
            while (!lockOwner.compareAndSet(expectedValue = NO_OWNER, newValue = thread)) {
                // Wait for the holder.
            }
        }
        lockDepth++
        try {
            return block()
        } finally {
            if (--lockDepth == 0) lockOwner.store(NO_OWNER)
        }
    }

    private fun Map<String, ByteArray>.requireNoClashWith(path: String) {
        for (existing in keys) {
            if (path.isInside(existing)) throw IOException("Not a folder: $existing")
            if (existing.isInside(path)) throw IOException("Is a folder: $path")
        }
    }
    
    private fun String.isInside(folder: String): Boolean =
        length > folder.length && this[folder.length] == '/' && startsWith(folder)

    private inline fun update(transform: (Map<String, ByteArray>) -> Map<String, ByteArray>) {
        while (true) {
            val current = files.load()
            if (files.compareAndSet(current, transform(current))) return
        }
    }
}

private const val NO_OWNER = Long.MIN_VALUE

internal expect fun currentThreadId(): Long
