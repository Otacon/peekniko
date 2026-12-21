package peekniko.internal.io

import kotlinx.io.IOException

internal class FakeFileStore(
    private val delegate: FileStore
) : FileStore by delegate {

    var failReads = false
    var failWrites = false
    var failDeleteAfter: Int? = null
    var failTopLevelDeletes = false

    private var bodyReadCount = 0

    val bodyReads: Int get() = bodyReadCount

    val unlockedAccesses: List<String>
        field = mutableListOf<String>()

    private var locked = false

    override fun read(path: String): ByteArray {
        if (path.endsWith(".body")) bodyReadCount++
        if (failReads) throw IOException("Too many open files")
        return delegate.read(path)
    }

    override fun write(path: String, bytes: ByteArray) {
        if (!locked) unlockedAccesses += "write $path"
        if (failWrites) throw IOException("No space left on device")
        delegate.write(path, bytes)
    }

    override fun delete(path: String) {
        if (!locked) unlockedAccesses += "delete $path"
        if (failTopLevelDeletes && path.count { it == '/' } < 2) throw IOException("Killed")
        val left = failDeleteAfter
        if (left != null) {
            failDeleteAfter = if (left == 0) null else left - 1
            if (left == 0) throw IOException("Permission denied")
        }
        delegate.delete(path)
    }

    override fun list(path: String): List<String> {
        if (!locked) unlockedAccesses += "list $path"
        return delegate.list(path)
    }

    override fun <T> withLock(block: () -> T): T = delegate.withLock {
        check(!locked) { "The lock isn't reentrant" }
        locked = true
        try {
            block()
        } finally {
            locked = false
        }
    }
}
