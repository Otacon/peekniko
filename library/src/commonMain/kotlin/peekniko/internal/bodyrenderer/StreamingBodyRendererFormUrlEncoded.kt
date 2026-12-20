package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.json.generated.FormUrlEncodedLexer

internal class StreamingFormUrlEncodedRenderer(
    private val prettyPrint: Boolean,
    private val theme: BodyRendererTheme,
) : StreamingBodyRenderer {

    private var isValue = false
    private var cursor = 0

    override val retainFrom: Int get() = cursor

    override fun append(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        if (prettyPrint) appendPretty(builder, token, source) else appendHighlighted(builder, token, source)
        cursor = token.endIndex
    }

    override fun finish(builder: SpannedTextBuilder, end: Int, source: CharSource): Boolean {
        if (prettyPrint || end <= cursor) return false
        builder.append(source.substring(cursor, end))
        cursor = end
        return true
    }

    private fun appendHighlighted(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val start = token.startIndex
        val end = token.endIndex
        if (start > cursor) builder.append(source.substring(cursor, start))
        val text = source.substring(start, end)
        when (token.type) {
            FormUrlEncodedLexer.Tokens.AMPERSAND -> {
                isValue = false
                builder.append(text, theme.separator)
            }

            FormUrlEncodedLexer.Tokens.LINE_BREAK -> {
                isValue = false
                builder.append(text)
            }

            FormUrlEncodedLexer.Tokens.EQUALS -> {
                isValue = true
                builder.append(text, theme.separator)
            }

            else -> builder.append(text, if (isValue) theme.attributeValue else theme.key)
        }
        cursor = end
    }

    private fun appendPretty(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        when (token.type) {
            FormUrlEncodedLexer.Tokens.AMPERSAND -> {
                isValue = false
                builder.append("\n")
            }

            FormUrlEncodedLexer.Tokens.LINE_BREAK -> {
                isValue = false
                builder.append("\n")
            }

            FormUrlEncodedLexer.Tokens.EQUALS -> {
                isValue = true
                builder.append(" = ", theme.separator)
            }

            FormUrlEncodedLexer.Tokens.PLUS -> builder.append(" ", if (isValue) theme.attributeValue else theme.key)

            else -> builder.append(
                source.substring(token.startIndex, token.endIndex),
                if (isValue) theme.attributeValue else theme.key,
            )
        }
    }
}
