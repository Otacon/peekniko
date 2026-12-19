package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Lexer
import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.Charset

internal class StreamingBodyReader(
    private val filePath: String,
    private val charset: Charset,
    private val syntax: BodySyntax,
    private val prettyPrint: Boolean,
    private val theme: BodyRendererTheme,
    private val renderers: StreamingBodyRendererFactory,
    private val tokensPerChunk: Int = DEFAULT_TOKENS_PER_CHUNK,
    private val charsPerChunk: Int = DEFAULT_CHARS_PER_CHUNK,
) : Closeable {

    private val highlight = syntax != BodySyntax.None
    private var pipeline: Pipeline? = null
    private var finished = false

    fun next(): SpannedText? {
        if (finished) return null
        val chunk = (pipeline ?: open().also { pipeline = it }).next()
        if (chunk == null) finished = true
        return chunk
    }

    private fun open(): Pipeline {
        val reader = InputStreamReader(File(filePath).inputStream().buffered(), charset)
        val renderer = if (highlight) renderers.renderer(syntax, prettyPrint, theme) else null
        if (renderer == null) return Verbatim(reader, charsPerChunk)

        val stream = ReaderCharStream(reader)
        val lexer = renderers.lexer(syntax, stream) ?: return Verbatim(reader, charsPerChunk)
        return Highlighted(reader, stream, lexer, renderer, { start, end -> stream.text(start, end) }, tokensPerChunk)
    }

    override fun close() {
        runCatching { pipeline?.close() }
        pipeline = null
        finished = true
    }

    private sealed interface Pipeline : Closeable {
        fun next(): SpannedText?
    }

    private class Verbatim(private val reader: Reader, charsPerChunk: Int) : Pipeline {
        private val buffer = CharArray(charsPerChunk)

        override fun next(): SpannedText? {
            val read = reader.read(buffer)
            if (read < 0) return null
            return spannedText { append(String(buffer, 0, read)) }
        }

        override fun close() {
            runCatching { reader.close() }
        }
    }

    private class Highlighted(
        private val reader: Reader,
        private val stream: ReaderCharStream,
        private val lexer: Lexer,
        private val renderer: StreamingBodyRenderer,
        private val source: CharSource,
        private val tokensPerChunk: Int,
    ) : Pipeline {

        private var drained = false

        override fun next(): SpannedText? {
            if (drained) return null
            var produced = 0
            var flushed = false
            val chunk = spannedText {
                while (produced < tokensPerChunk) {
                    val token = lexer.nextToken()
                    if (token.type == Token.EOF) {
                        drained = true
                        // The whole input has now been read, so size() just reports the length without draining further.
                        flushed = renderer.finish(this, stream.size(), source)
                        break
                    }
                    renderer.append(this, token, source)
                    stream.dropBefore(renderer.retainFrom - BACKWARD_MARGIN)
                    produced++
                }
            }
            return if (produced == 0 && !flushed) null else chunk
        }

        override fun close() {
            runCatching { reader.close() }
        }
    }

    private companion object {
        const val DEFAULT_TOKENS_PER_CHUNK = 600
        const val DEFAULT_CHARS_PER_CHUNK = 8 * 1024
        const val BACKWARD_MARGIN = 1_024
    }
}

internal fun String?.bodyCharset(): Charset {
    val name = this
        ?.substringAfter("charset=", "")
        ?.substringBefore(';')
        ?.trim()
        ?.trim('"')
        ?.takeIf { it.isNotEmpty() }
        ?: return Charsets.UTF_8
    return try {
        Charset.forName(name)
    } catch (_: Exception) {
        Charsets.UTF_8
    }
}
