package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.Charset

internal interface ChunkReader : Closeable {
    fun next(): SpannedText?
}

internal class StreamingBodyReader(
    private val filePath: String,
    private val charset: String?,
    private val syntax: BodySyntax,
    private val prettyPrint: Boolean,
    private val theme: BodyRendererTheme,
    private val tokensPerChunk: Int = DEFAULT_TOKENS_PER_CHUNK,
    private val charsPerChunk: Int = DEFAULT_CHARS_PER_CHUNK,
) : ChunkReader {

    private var pipeline: Pipeline? = null
    private var finished = false

    override fun next(): SpannedText? {
        if (finished) return null
        val chunk = (pipeline ?: open().also { pipeline = it }).next()
        if (chunk == null) finished = true
        return chunk
    }

    private fun open(): Pipeline {
        val reader = InputStreamReader(File(filePath).inputStream().buffered(), charset.toCharset())
        val stream = ReaderCharStream(reader)
        val highlighter = syntax.highlighter(stream, prettyPrint, theme) ?: return Verbatim(reader, charsPerChunk)
        return Highlighted(reader, stream, highlighter, tokensPerChunk)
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
            reader.close()
        }
    }

    private class Highlighted(
        private val reader: Reader,
        private val stream: ReaderCharStream,
        private val highlighter: SyntaxHighlighter,
        private val tokensPerChunk: Int,
    ) : Pipeline {

        private var drained = false

        override fun next(): SpannedText? {
            if (drained) return null
            val renderer = highlighter.renderer
            var produced = 0
            var flushed = false
            val chunk = spannedText {
                while (produced < tokensPerChunk) {
                    val token = highlighter.lexer.nextToken()
                    if (token.type == Token.EOF) {
                        drained = true
                        flushed = renderer.finish(this, end = token.startIndex, source = stream)
                        break
                    }
                    renderer.append(this, token, stream)
                    stream.dropBefore(renderer.retainFrom - LOOK_BEHIND)
                    produced++
                }
            }
            return if (produced == 0 && !flushed) null else chunk
        }

        override fun close() {
            reader.close()
        }
    }

    private companion object {
        const val DEFAULT_TOKENS_PER_CHUNK = 600
        const val DEFAULT_CHARS_PER_CHUNK = 8 * 1024

        // Room for lexer rules that read characters behind the token being matched.
        const val LOOK_BEHIND = 1_024
    }
}

private fun String?.toCharset(): Charset =
    this?.let { name -> runCatching { Charset.forName(name) }.getOrNull() } ?: Charsets.UTF_8
