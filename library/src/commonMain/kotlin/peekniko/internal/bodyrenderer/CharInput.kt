package peekniko.internal.bodyrenderer

import kotlinx.io.RawSource
import kotlinx.io.Source

internal interface CharInput : AutoCloseable {
    fun read(buffer: CharArray): Int
}

internal expect fun openCharInput(source: RawSource, charset: String?): CharInput

internal class DecodingCharInput(
    private val source: Source,
    charset: String?,
    private val blockSize: Int = 8 * 1024,
) : CharInput {

    private val singleByte = charset?.lowercase()?.replace("_", "-") in SINGLE_BYTE_CHARSETS

    // Room after the block for a UTF-8 sequence cut by its end, carried over to the start of the next block.
    private val block = ByteArray(blockSize + MAX_INCOMPLETE_UTF8_BYTES)
    private var carried = 0
    private var decoded = ""
    private var decodedIndex = 0
    private var endOfInput = false

    override fun read(buffer: CharArray): Int = when {
        buffer.isEmpty() -> 0
        singleByte -> readSingleBytes(buffer)
        else -> readUtf8(buffer)
    }

    override fun close() {
        source.close()
    }

    private fun readSingleBytes(buffer: CharArray): Int {
        val count = source.readAtMostTo(block, 0, minOf(buffer.size, blockSize))
        for (index in 0 until count) buffer[index] = (block[index].toInt() and 0xFF).toChar()
        return count
    }

    private fun readUtf8(buffer: CharArray): Int {
        while (decodedIndex >= decoded.length) {
            if (endOfInput) return -1
            decodeNextBlock()
        }
        val count = minOf(buffer.size, decoded.length - decodedIndex)
        decoded.toCharArray(buffer, destinationOffset = 0, startIndex = decodedIndex, endIndex = decodedIndex + count)
        decodedIndex += count
        return count
    }

    private fun decodeNextBlock() {
        val read = source.readAtMostTo(block, carried, carried + blockSize)
        val size = carried + maxOf(read, 0)
        endOfInput = read < 0
        val end = if (endOfInput) size else completeUtf8Prefix(block, size)
        decoded = block.decodeToString(0, end)
        decodedIndex = 0
        carried = size - end
        block.copyInto(block, destinationOffset = 0, startIndex = end, endIndex = size)
    }

    private companion object {
        const val MAX_INCOMPLETE_UTF8_BYTES = 3
        val SINGLE_BYTE_CHARSETS = setOf("iso-8859-1", "latin1", "us-ascii", "ascii")
    }
}

internal fun completeUtf8Prefix(bytes: ByteArray, size: Int = bytes.size): Int {
    var lead = size - 1
    while (lead >= 0 && lead > size - 4 && bytes[lead].toInt() and 0xC0 == 0x80) lead--
    if (lead < 0) return size
    val byte = bytes[lead].toInt()
    val length = when {
        byte and 0x80 == 0 -> 1
        byte and 0xE0 == 0xC0 -> 2
        byte and 0xF0 == 0xE0 -> 3
        byte and 0xF8 == 0xF0 -> 4
        else -> 1
    }
    return if (lead + length > size) lead else size
}
