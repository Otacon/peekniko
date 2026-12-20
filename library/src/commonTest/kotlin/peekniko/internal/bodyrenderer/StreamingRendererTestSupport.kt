package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.StringCharStream
import org.antlr.v4.kotlinruntime.Token
import peekniko.bbText
import peekniko.internal.http.BodySyntax

private val streamingFactory = StreamingBodyRendererFactory()

internal fun streamed(syntax: BodySyntax, prettyPrint: Boolean, payload: String): String {
    val renderer = checkNotNull(streamingFactory.renderer(syntax, prettyPrint, BodyRendererTheme.Light))
    val lexer = checkNotNull(streamingFactory.lexer(syntax, StringCharStream(payload)))
    val source = CharSource { start, end -> payload.substring(start, end) }
    return spannedText {
        while (true) {
            val token = lexer.nextToken()
            if (token.type == Token.EOF) {
                renderer.finish(this, payload.length, source)
                break
            }
            renderer.append(this, token, source)
        }
    }.bbText
}

internal fun String.plainText(): String {
    val output = StringBuilder()
    var index = 0
    while (index < length) {
        val character = this[index]
        when {
            character == '\\' && index + 1 < length -> {
                output.append(this[index + 1])
                index += 2
            }

            character == '[' -> {
                index = indexOf(']', index).let { if (it < 0) length else it + 1 }
            }

            else -> {
                output.append(character)
                index++
            }
        }
    }
    return output.toString()
}
