package peekniko.io

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

private val processMonitors = ConcurrentHashMap<String, Any>()

internal actual fun <T> Path.withFileLock(block: () -> T): T {
    val file = File(toString()).absoluteFile
    val monitor = Any().let { processMonitors.putIfAbsent(file.path, it) ?: it }
    synchronized(monitor) {
        RandomAccessFile(file, "rw").use { lockFile ->
            val lock = lockFile.channel.lock()
            try {
                return block()
            } finally {
                lock.release()
            }
        }
    }
}

// File.mkdirs underneath: a folder another thread creates at the same time is not an error.
internal actual fun Path.createFolders() {
    SystemFileSystem.createDirectories(this)
}
