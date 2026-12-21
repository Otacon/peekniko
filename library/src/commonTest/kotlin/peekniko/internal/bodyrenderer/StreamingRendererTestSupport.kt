package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.StringCharStream
import org.antlr.v4.kotlinruntime.Token
import peekniko.bbText
import peekniko.internal.http.BodySyntax

internal fun streamed(
    syntax: BodySyntax,
    prettyPrint: Boolean,
    payload: String,
    theme: BodyRendererTheme = DistinctTheme,
): String {
    val highlighter = checkNotNull(syntax.highlighter(StringCharStream(payload), prettyPrint, theme))
    val source = StringCharSource(payload)
    return spannedText {
        while (true) {
            val token = highlighter.lexer.nextToken()
            if (token.type == Token.EOF) {
                highlighter.renderer.finish(this, payload.length, source)
                break
            }
            highlighter.renderer.append(this, token, source)
        }
    }.bbText
}

private class StringCharSource(private val text: String) : CharSource {
    override fun substring(startInclusive: Int, endExclusive: Int): String = text.substring(startInclusive, endExclusive)
    override fun charAt(index: Int): Char = text[index]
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
