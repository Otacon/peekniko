package peekniko.internal.bodyrenderer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.fwrite
import platform.posix.rename
import kotlin.random.Random

/** Keeps each byte array as a file in [directory], through the C standard library. */
@OptIn(ExperimentalForeignApi::class)
internal class PosixBodyFileStore(private val directory: String) : BodyFileStore {
    override fun write(name: String, bytes: ByteArray) {
        NSFileManager.defaultManager.createDirectoryAtPath(directory, true, null, null)
        // Write a file of our own, then swap it in whole.
        val temporary = "$directory/$name.${Random.nextLong().toULong()}.tmp"
        val file = fopen(temporary, "wb") ?: error("Cannot write $name")
        try {
            val written = if (bytes.isEmpty()) 0uL else bytes.usePinned {
                fwrite(it.addressOf(0), 1u, bytes.size.convert(), file).convert<ULong>()
            }
            check(written == bytes.size.toULong()) { "Cannot write $name" }
        } finally {
            fclose(file)
        }
        check(rename(temporary, "$directory/$name") == 0) { "Cannot write $name" }
    }

    override fun read(name: String, position: Int, count: Int): ByteArray {
        val file = fopen("$directory/$name", "rb") ?: error("Cannot read $name")
        try {
            fseek(file, position.convert(), SEEK_SET)
            val bytes = ByteArray(count)
            if (count == 0) return bytes
            val read = bytes.usePinned { fread(it.addressOf(0), 1u, count.convert(), file).convert<ULong>() }
            check(read == count.toULong()) { "Cannot read $name" }
            return bytes
        } finally {
            fclose(file)
        }
    }

    override fun size(name: String): Int {
        val file = fopen("$directory/$name", "rb") ?: error("Cannot read $name")
        try {
            fseek(file, 0, SEEK_END)
            return ftell(file).toInt()
        } finally {
            fclose(file)
        }
    }

    override fun delete(prefix: String) {
        val manager = NSFileManager.defaultManager
        manager.contentsOfDirectoryAtPath(directory, null)
            ?.filterIsInstance<String>()
            ?.filter { it.startsWith(prefix) }
            ?.forEach { manager.removeItemAtPath("$directory/$it", null) }
    }
}

internal actual fun createBodyFileStore(): BodyFileStore {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String
    return PosixBodyFileStore("$caches/peekniko-bodies")
}
