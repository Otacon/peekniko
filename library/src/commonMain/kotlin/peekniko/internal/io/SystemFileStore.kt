package peekniko.internal.io

import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemPathSeparator
import kotlinx.io.readByteArray
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.random.Random

internal class SystemFileStore(
    private val root: Path
) : FileStore {

    @OptIn(ExperimentalAtomicApi::class)
    override fun write(path: String, bytes: ByteArray) {
        val target = file(path)
        val slash = path.lastIndexOf('/')
        val folder = if (slash < 0) root else Path(root, path.substring(0, slash))
        folder.createFolders()
        val temporary = Path(folder, ".${path.substring(slash + 1)}.$PROCESS_TOKEN.${temporaryFiles.incrementAndFetch()}.tmp")
        try {
            SystemFileSystem.sink(temporary).buffered().use { it.write(bytes) }
            temporary.replace(target)
        } catch (e: Throwable) {
            try {
                SystemFileSystem.delete(temporary, mustExist = false)
            } catch (cleanup: IOException) {
                e.addSuppressed(cleanup)
            }
            throw e
        }
    }

    override fun read(path: String): ByteArray =
        SystemFileSystem.source(file(path)).buffered().use { it.readByteArray() }

    override fun size(path: String): Long? =
        SystemFileSystem.metadataOrNull(file(path))?.takeIf { it.isRegularFile }?.size

    override fun list(path: String): List<String> {
        path.requireValidPath(allowRoot = true)
        val folder = if (path.isEmpty()) root else Path(root, path)
        if (SystemFileSystem.metadataOrNull(folder)?.isDirectory != true) return emptyList()
        return SystemFileSystem.list(folder)
            .map { it.toString().substringAfterLast(SystemPathSeparator) }
            .filterNot { it.startsWith('.') }
            .sorted()
    }

    override fun delete(path: String) {
        file(path).deleteRecursively()
    }

    override fun absolutePath(path: String): String = file(path).toString()

    override fun source(path: String): RawSource = file(path).openSource()

    override fun <T> withLock(block: () -> T): T {
        root.createFolders()
        return Path(root, LOCK_FILE).withFileLock(block)
    }

    private fun file(path: String): Path {
        path.requireValidPath()
        return Path(root, path)
    }
}

internal fun Path.deleteRecursively() {
    val metadata = SystemFileSystem.metadataOrNull(this) ?: return
    if (metadata.isDirectory) SystemFileSystem.list(this).forEach { it.deleteRecursively() }
    SystemFileSystem.delete(this, mustExist = false)
}

private val PROCESS_TOKEN: ULong = Random.nextLong().toULong()

@OptIn(ExperimentalAtomicApi::class)
private val temporaryFiles = AtomicLong(0)

private const val LOCK_FILE = ".lock"

internal expect fun <T> Path.withFileLock(block: () -> T): T

internal expect fun Path.replace(target: Path)

internal expect fun Path.openSource(): RawSource

internal expect fun Path.createFolders()
