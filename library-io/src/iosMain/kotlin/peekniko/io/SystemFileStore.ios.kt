package peekniko.io

import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.posix.EINTR
import platform.posix.LOCK_EX
import platform.posix.LOCK_UN
import platform.posix.O_CREAT
import platform.posix.O_RDWR
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.close
import platform.posix.errno
import platform.posix.flock
import platform.posix.mkdir
import platform.posix.open

internal actual fun <T> Path.withFileLock(block: () -> T): T {
    val descriptor = open(toString(), O_RDWR or O_CREAT, S_IRUSR or S_IWUSR)
    if (descriptor < 0) throw IOException("Cannot open $this: errno $errno")
    try {
        while (flock(descriptor, LOCK_EX) != 0) {
            if (errno != EINTR) throw IOException("Cannot lock $this: errno $errno")
        }
        try {
            return block()
        } finally {
            flock(descriptor, LOCK_UN)
        }
    } finally {
        close(descriptor)
    }
}

internal actual fun Path.replace(target: Path) {
    SystemFileSystem.atomicMove(this, target)
}

// kotlinx-io's createDirectories finds the missing folders through Path.parent, which calls dirname(): its result
// lives in memory every thread shares, so threads creating folders at once get each other's paths. Walk the path
// as text instead, and make each folder with mkdir. Walk up only to the deepest folder that exists, so a new call
// folder costs one mkdir rather than one per folder up to "/".
internal actual fun Path.createFolders() {
    val path = toString()
    var end = path.length
    while (end > 0 && !isFolder(path.substring(0, end))) end = path.lastIndexOf('/', startIndex = end - 1)
    while (end < path.length) {
        end = path.indexOf('/', startIndex = end + 1).let { if (it < 0) path.length else it }
        createFolder(path.substring(0, end))
    }
}

private fun isFolder(path: String): Boolean = SystemFileSystem.metadataOrNull(Path(path))?.isDirectory == true

private fun createFolder(path: String) {
    if (mkdir(path, FOLDER_MODE) != 0 && !isFolder(path)) throw IOException("Failed to create the folder $path")
}

private const val FOLDER_MODE: UShort = 0x1EDu
