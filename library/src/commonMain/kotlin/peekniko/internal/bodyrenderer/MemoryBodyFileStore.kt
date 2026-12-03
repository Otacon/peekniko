package peekniko.internal.bodyrenderer

/** Keeps the bytes in memory: for platforms without a file system to spare, and for tests. */
internal class MemoryBodyFileStore : BodyFileStore {
    private val files = mutableMapOf<String, ByteArray>()

    override fun write(name: String, bytes: ByteArray) {
        files[name] = bytes
    }

    override fun read(name: String, position: Int, count: Int): ByteArray =
        files.getValue(name).copyOfRange(position, position + count)

    override fun size(name: String): Int = files.getValue(name).size

    override fun delete(prefix: String) {
        files.keys.removeAll { it.startsWith(prefix) }
    }
}
