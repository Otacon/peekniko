package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.json.generated.JSONLexer

internal class StreamingJsonRenderer(
    private val prettyPrint: Boolean,
    private val theme: BodyRendererTheme,
) : StreamingBodyRenderer {

    private val nesting = ArrayDeque<Int>()
    private var justOpened = false
    private var cursor = 0

    override val retainFrom: Int get() = cursor

    override fun append(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        if (prettyPrint) appendPretty(builder, token, source) else appendHighlighted(builder, token, source)
        cursor = token.endIndex
    }

    override fun finish(builder: SpannedTextBuilder, end: Int, source: CharSource): Boolean {
        // Highlighting preserves the full text (the batch renderer flushes trailing bytes); pretty-printing
        // reconstructs the document from tokens, so trailing whitespace is intentionally dropped there.
        if (prettyPrint || end <= cursor) return false
        builder.append(source.substring(cursor, end))
        cursor = end
        return true
    }

    private fun appendHighlighted(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val start = token.startIndex
        val end = token.endIndex
        if (start > cursor) builder.append(source.substring(cursor, start))
        if (token.type == JSONLexer.Tokens.KEY) {
            val quoteEnd = start + source.substring(start, end).lastIndexOf('"') + 1
            builder.append(source.substring(start, quoteEnd), theme.key)
            if (quoteEnd < end - 1) builder.append(source.substring(quoteEnd, end - 1))
            builder.append(source.substring(end - 1, end), theme.separator)
        } else {
            builder.append(source.substring(start, end), colorOf(token, source))
        }
        cursor = end
    }

    private fun appendPretty(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val type = token.type
        val closes = type == JSONLexer.Tokens.RBRACE || type == JSONLexer.Tokens.RBRACKET
        if (closes) {
            if (nesting.isNotEmpty()) nesting.removeLast()
            if (!justOpened) newline(builder, nesting.size)
        } else if (justOpened) {
            newline(builder, nesting.size)
        }
        when (type) {
            JSONLexer.Tokens.KEY -> {
                val quoteEnd = token.startIndex + source.substring(token.startIndex, token.endIndex).lastIndexOf('"') + 1
                builder.append(source.substring(token.startIndex, quoteEnd), theme.key)
                builder.append(": ", theme.separator)
            }

            JSONLexer.Tokens.COMMA -> {
                builder.append(",", theme.separator)
                newline(builder, nesting.size)
            }

            else -> builder.append(source.substring(token.startIndex, token.endIndex), colorOf(token, source))
        }
        justOpened = type == JSONLexer.Tokens.LBRACE || type == JSONLexer.Tokens.LBRACKET
        if (justOpened) nesting.addLast(type)
    }

    private fun newline(builder: SpannedTextBuilder, depth: Int) {
        builder.append("\n" + " ".repeat(depth * STREAMING_INDENT))
    }

    private fun colorOf(token: Token, source: CharSource): Color = when (token.type) {
        JSONLexer.Tokens.STRING -> theme.string
        JSONLexer.Tokens.NUMBER ->
            if (source.substring(token.startIndex, token.endIndex).none { it == '.' || it == 'e' || it == 'E' }) {
                theme.integer
            } else {
                theme.number
            }

        JSONLexer.Tokens.BOOLEAN -> theme.boolean
        JSONLexer.Tokens.NULL -> theme.nullValue
        else -> theme.separator
    }
}
