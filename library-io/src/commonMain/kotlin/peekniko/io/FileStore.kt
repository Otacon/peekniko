package peekniko.io

public interface FileStore {

    public fun write(path: String, bytes: ByteArray)

    public fun read(path: String): ByteArray

    public fun size(path: String): Long?

    public fun list(path: String): List<String>

    public fun delete(path: String)

    public fun <T> withLock(block: () -> T): T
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
