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
    blockSize: Int = 8 * 1024,
) : CharInput {

    private val block = ByteArray(blockSize)

    private val singleByte = charset?.lowercase()?.replace("_", "-") in SINGLE_BYTE_CHARSETS
    private var pending: ByteArray = ByteArray(0)
    private var decoded: String = ""
    private var decodedIndex = 0
    private var endOfInput = false

    override fun read(buffer: CharArray): Int {
        if (buffer.isEmpty()) return 0
        while (decodedIndex >= decoded.length) {
            if (endOfInput) return -1
            decoded = decodeNextBlock()
            decodedIndex = 0
        }
        val count = minOf(buffer.size, decoded.length - decodedIndex)
        for (offset in 0 until count) buffer[offset] = decoded[decodedIndex + offset]
        decodedIndex += count
        return count
    }

    override fun close() {
        source.close()
    }

    private fun decodeNextBlock(): String {
        val count = source.readAtMostTo(block, 0, block.size)
        if (count < 0) endOfInput = true
        val read = if (count > 0) block.copyOf(count) else ByteArray(0)
        val bytes = if (pending.isEmpty()) read else pending + read
        if (singleByte) {
            pending = ByteArray(0)
            return CharArray(bytes.size) { (bytes[it].toInt() and 0xFF).toChar() }.concatToString()
        }
        val end = if (endOfInput) bytes.size else completeUtf8Prefix(bytes)
        pending = bytes.copyOfRange(end, bytes.size)
        return bytes.decodeToString(0, end)
    }

    private companion object {
        val SINGLE_BYTE_CHARSETS = setOf("iso-8859-1", "latin1", "us-ascii", "ascii")
    }
}

internal fun completeUtf8Prefix(bytes: ByteArray): Int {
    val size = bytes.size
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
