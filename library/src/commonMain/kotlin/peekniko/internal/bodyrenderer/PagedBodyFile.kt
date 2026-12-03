package peekniko.internal.bodyrenderer

/*
 * A paged body file holds a styled text split into pages, so a view can read one page without the rest.
 * Everything is big-endian:
 *
 *   page 0 … page N-1
 *   int[N]  offset in the file of each page
 *   int     N
 *
 * and each page is:
 *
 *   int     char count C
 *   char[C] the page's text, UTF-16
 *   int     style count S
 *   S × { int start, int end, int color, byte flags }   offsets within the page; color and flags as in StyleRuns
 *
 * Pages end after a line break where possible. A blank text has no pages.
 */

private const val PAGE_LENGTH = 16 * 1024
private const val STYLE_SIZE = 3 * Int.SIZE_BYTES + 1

internal interface BodyFileStore {

    fun write(name: String, bytes: ByteArray)

    fun read(name: String, position: Int, count: Int): ByteArray

    fun size(name: String): Int

    fun delete(prefix: String)
}

internal expect fun createBodyFileStore(): BodyFileStore

/** Writes bodies as paged body files into [store]. */
internal class PagedBodyFileWriter(private val store: BodyFileStore) : BodyFileWriter {
    override fun write(name: String, text: SpannedText): PagedBodyFile {
        store.write(name, (text as StyledText).toPagedBody())
        // Read the page offsets now, off the main thread, rather than when a view first asks.
        return PagedBodyFile(store, name).also { it.pageCount }
    }

    override fun delete(prefix: String) {
        store.delete(prefix)
    }
}

internal class PagedBodyFile(
    private val store: BodyFileStore,
    val name: String
) {
    private val pageOffsets: IntArray by lazy {
        val size = store.size(name)
        val pageCount = store.read(name, size - Int.SIZE_BYTES, Int.SIZE_BYTES).intAt(0)
        val indexStart = size - Int.SIZE_BYTES - pageCount * Int.SIZE_BYTES
        val index = store.read(name, indexStart, pageCount * Int.SIZE_BYTES)
        IntArray(pageCount + 1) { page -> if (page < pageCount) index.intAt(page * Int.SIZE_BYTES) else indexStart }
    }

    val pageCount: Int get() = pageOffsets.size - 1

    fun readPage(page: Int): StyledText {
        val start = pageOffsets[page]
        val bytes = store.read(name, start, pageOffsets[page + 1] - start)
        val length = bytes.intAt(0)
        val text = CharArray(length) { index -> bytes.charAt(Int.SIZE_BYTES + index * Char.SIZE_BYTES) }
        var position = Int.SIZE_BYTES + length * Char.SIZE_BYTES
        val runs = StyleRuns.Builder()
        repeat(bytes.intAt(position)) {
            val style = position + Int.SIZE_BYTES
            runs.add(
                start = bytes.intAt(style),
                end = bytes.intAt(style + Int.SIZE_BYTES),
                color = bytes.intAt(style + 2 * Int.SIZE_BYTES),
                flags = bytes[style + 3 * Int.SIZE_BYTES].toInt(),
            )
            position += STYLE_SIZE
        }
        return StyledText(text.concatToString(), runs.build())
    }

    override fun equals(other: Any?): Boolean = other is PagedBodyFile && other.store === store && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = "PagedBodyFile($name)"
}

internal fun StyledText.toPagedBody(): ByteArray {
    val pageStarts = text.pageStarts()
    val output = BigEndianOutput(text.length * Char.SIZE_BYTES + runs.size * STYLE_SIZE)
    val pageOffsets = IntArray(pageStarts.size)
    var firstRun = 0
    for (page in pageStarts.indices) {
        val start = pageStarts[page]
        val end = pageStarts.getOrElse(page + 1) { text.length }
        pageOffsets[page] = output.size
        output.writeInt(end - start)
        for (index in start until end) output.writeChar(text[index])
        while (firstRun < runs.size && runs.end(firstRun) <= start) firstRun++
        var lastRun = firstRun
        while (lastRun < runs.size && runs.start(lastRun) < end) lastRun++
        output.writeInt(lastRun - firstRun)
        for (run in firstRun until lastRun) {
            output.writeInt(maxOf(runs.start(run), start) - start)
            output.writeInt(minOf(runs.end(run), end) - start)
            output.writeInt(runs.color(run))
            output.writeByte(runs.flags(run))
        }
    }
    pageOffsets.forEach(output::writeInt)
    output.writeInt(pageOffsets.size)
    return output.toByteArray()
}

private fun String.pageStarts(): IntArray {
    if (isBlank()) return IntArray(0)
    val starts = mutableListOf<Int>()
    var start = 0
    while (start < length) {
        starts += start
        start = pageEnd(start)
    }
    return starts.toIntArray()
}

private fun String.pageEnd(start: Int): Int {
    val limit = start + PAGE_LENGTH
    if (limit >= length) return length
    val lineBreak = lastIndexOf('\n', limit - 1)
    if (lineBreak >= start) return lineBreak + 1
    return if (this[limit - 1].isHighSurrogate()) limit - 1 else limit
}

private class BigEndianOutput(initialCapacity: Int) {
    private var bytes = ByteArray(maxOf(initialCapacity, 64))

    var size: Int = 0
        private set

    fun writeByte(value: Int) {
        if (size == bytes.size) bytes = bytes.copyOf(bytes.size * 2)
        bytes[size++] = value.toByte()
    }

    fun writeChar(value: Char) {
        writeByte(value.code shr 8)
        writeByte(value.code)
    }

    fun writeInt(value: Int) {
        writeByte(value shr 24)
        writeByte(value shr 16)
        writeByte(value shr 8)
        writeByte(value)
    }

    fun toByteArray(): ByteArray = bytes.copyOf(size)
}

private fun ByteArray.intAt(index: Int): Int =
    (this[index].toInt() and 0xFF shl 24) or
        (this[index + 1].toInt() and 0xFF shl 16) or
        (this[index + 2].toInt() and 0xFF shl 8) or
        (this[index + 3].toInt() and 0xFF)

private fun ByteArray.charAt(index: Int): Char =
    ((this[index].toInt() and 0xFF shl 8) or (this[index + 1].toInt() and 0xFF)).toChar()
