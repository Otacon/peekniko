package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.json.generated.JSONLexer

internal class StreamingJsonRenderer(
    prettyPrint: Boolean,
    theme: BodyRendererTheme,
) : StreamingBodyRenderer(prettyPrint, theme) {

    private val nesting = ArrayDeque<Int>()
    private var justOpened = false

    override fun append(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        if (prettyPrint) appendPretty(builder, token, source) else appendHighlighted(builder, token, source)
        cursor = token.endIndex
    }

    private fun appendHighlighted(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val start = token.startIndex
        val end = token.endIndex
        appendVerbatim(builder, start, source)
        if (token.type == JSONLexer.Tokens.KEY) {
            val quoteEnd = keyQuoteEnd(token, source)
            builder.append(source.substring(start, quoteEnd), theme.key)
            if (quoteEnd < end - 1) builder.append(source.substring(quoteEnd, end - 1))
            builder.append(":", theme.separator)
        } else {
            builder.append(source.substring(start, end), colorOf(token, source))
        }
    }

    private fun appendPretty(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val type = token.type
        val closes = type == JSONLexer.Tokens.RBRACE || type == JSONLexer.Tokens.RBRACKET
        if (closes) {
            if (nesting.isNotEmpty()) nesting.removeLast()
            if (!justOpened) newline(builder)
        } else if (justOpened) {
            newline(builder)
        }
        when (type) {
            JSONLexer.Tokens.KEY -> {
                builder.append(source.substring(token.startIndex, keyQuoteEnd(token, source)), theme.key)
                builder.append(": ", theme.separator)
            }

            JSONLexer.Tokens.COMMA -> {
                builder.append(",", theme.separator)
                newline(builder)
            }

            else -> builder.append(source.substring(token.startIndex, token.endIndex), colorOf(token, source))
        }
        justOpened = type == JSONLexer.Tokens.LBRACE || type == JSONLexer.Tokens.LBRACKET
        if (justOpened) nesting.addLast(type)
    }

    private fun newline(builder: SpannedTextBuilder) {
        builder.append("\n")
        builder.append(indent(nesting.size))
    }

    private fun keyQuoteEnd(token: Token, source: CharSource): Int {
        var index = token.endIndex - 1
        while (index > token.startIndex && source.charAt(index) != '"') index--
        return index + 1
    }

    private fun colorOf(token: Token, source: CharSource): Color = when (token.type) {
        JSONLexer.Tokens.STRING -> theme.string
        JSONLexer.Tokens.NUMBER -> if (isInteger(token, source)) theme.integer else theme.number
        JSONLexer.Tokens.BOOLEAN -> theme.boolean
        JSONLexer.Tokens.NULL -> theme.nullValue
        else -> theme.separator
    }

    private fun isInteger(token: Token, source: CharSource): Boolean {
        for (index in token.startIndex until token.endIndex) {
            val character = source.charAt(index)
            if (character == '.' || character == 'e' || character == 'E') return false
        }
        return true
    }
}
