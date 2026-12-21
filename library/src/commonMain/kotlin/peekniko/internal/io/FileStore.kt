package peekniko.internal.io

import kotlinx.io.RawSource

internal interface FileStore {

    fun write(path: String, bytes: ByteArray)

    fun read(path: String): ByteArray

    fun size(path: String): Long?

    fun list(path: String): List<String>

    fun delete(path: String)

    fun absolutePath(path: String): String?

    fun source(path: String): RawSource

    fun <T> withLock(block: () -> T): T
}

internal fun String.requireValidPath(allowRoot: Boolean = false) {
    if (isEmpty()) {
        require(allowRoot) { "The path is empty" }
        return
    }
    var segmentStart = 0
    for (index in 0..length) {
        if (index == length || this[index] == '/') {
            require(index > segmentStart && this[segmentStart] != '.') { "Invalid path: $this" }
            segmentStart = index + 1
        } else {
            require(this[index] != '\\') { "Invalid path: $this" }
        }
    }
}
