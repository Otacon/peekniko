package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.IntStream
import org.antlr.v4.kotlinruntime.misc.Interval
import java.io.Reader

internal class ReaderCharStream(
    private val reader: Reader,
    blockSize: Int = 8 * 1024,
) : CharStream {

    private val buffer = StringBuilder()
    private val block = CharArray(blockSize)
    private var base = 0
    private var position = 0

    private var endOfInput = false

    override val sourceName: String = IntStream.UNKNOWN_SOURCE_NAME

    private fun fillPast(absIndex: Int) {
        while (!endOfInput && base + buffer.length <= absIndex) {
            val read = reader.read(block)
            if (read < 0) {
                endOfInput = true
            } else if (read > 0) {
                buffer.appendRange(block, 0, read)
            }
        }
    }

    private fun charAt(absIndex: Int): Int {
        if (absIndex < base) return IntStream.EOF
        if (absIndex >= base + buffer.length) {
            fillPast(absIndex)
            if (absIndex >= base + buffer.length) return IntStream.EOF
        }
        return buffer[absIndex - base].code
    }

    override fun consume() {
        check(charAt(position) != IntStream.EOF) { "cannot consume EOF" }
        position++
    }

    override fun LA(i: Int): Int {
        val absIndex = when {
            i > 0 -> position + i - 1
            i < 0 -> position + i
            else -> return 0
        }
        return charAt(absIndex)
    }

    override fun mark(): Int = -1

    override fun release(marker: Int) = Unit

    override fun index(): Int = position

    override fun seek(index: Int) {
        if (index > base + buffer.length) fillPast(index - 1)
        position = index.coerceAtLeast(base)
    }

    override fun size(): Int {
        while (!endOfInput) fillPast(base + buffer.length)
        return base + buffer.length
    }

    override fun getText(interval: Interval): String = text(interval.a, interval.b + 1)

    fun text(startInclusive: Int, endExclusive: Int): String {
        if (endExclusive <= startInclusive) return ""
        fillPast(endExclusive - 1)
        val from = (startInclusive - base).coerceIn(0, buffer.length)
        val to = (endExclusive - base).coerceIn(from, buffer.length)
        return buffer.substring(from, to)
    }

    fun dropBefore(absIndex: Int) {
        val target = absIndex.coerceIn(base, position)
        if (target - base >= TRIM_THRESHOLD) {
            buffer.delete(0, target - base)
            base = target
        }
    }

    private companion object {
        const val TRIM_THRESHOLD = 8 * 1024
    }
}
