package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.json.generated.FormUrlEncodedLexer

internal class StreamingFormUrlEncodedRenderer(
    prettyPrint: Boolean,
    theme: BodyRendererTheme,
) : StreamingBodyRenderer(prettyPrint, theme) {

    private var isValue = false

    private val fieldColor: Color get() = if (isValue) theme.attributeValue else theme.key

    override fun append(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        if (prettyPrint) appendPretty(builder, token, source) else appendHighlighted(builder, token, source)
        cursor = token.endIndex
    }

    private fun appendHighlighted(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        appendVerbatim(builder, token.startIndex, source)
        val text = source.substring(token.startIndex, token.endIndex)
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

            else -> builder.append(text, fieldColor)
        }
    }

    private fun appendPretty(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        when (token.type) {
            FormUrlEncodedLexer.Tokens.AMPERSAND, FormUrlEncodedLexer.Tokens.LINE_BREAK -> {
                isValue = false
                builder.append("\n")
            }

            FormUrlEncodedLexer.Tokens.EQUALS -> {
                isValue = true
                builder.append(" = ", theme.separator)
            }

            FormUrlEncodedLexer.Tokens.PLUS -> builder.append(" ", fieldColor)

            else -> builder.append(source.substring(token.startIndex, token.endIndex), fieldColor)
        }
    }
}
