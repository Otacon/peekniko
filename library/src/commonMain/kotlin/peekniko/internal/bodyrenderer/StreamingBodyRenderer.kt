package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.Lexer
import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import peekniko.internal.json.generated.FormUrlEncodedLexer
import peekniko.internal.json.generated.HTMLLexer
import peekniko.internal.json.generated.JSONLexer
import peekniko.internal.json.generated.XMLLexer

internal interface CharSource {
    fun substring(startInclusive: Int, endExclusive: Int): String
    fun charAt(index: Int): Char
}

internal abstract class StreamingBodyRenderer(
    protected val prettyPrint: Boolean,
    protected val theme: BodyRendererTheme,
) {
    private val indents = mutableListOf("")

    protected var cursor = 0

    val retainFrom: Int get() = cursor

    abstract fun append(builder: SpannedTextBuilder, token: Token, source: CharSource)

    open fun finish(builder: SpannedTextBuilder, end: Int, source: CharSource): Boolean {
        if (prettyPrint || end <= cursor) return false
        appendVerbatim(builder, end, source)
        return true
    }

    protected fun appendVerbatim(builder: SpannedTextBuilder, end: Int, source: CharSource) {
        if (end > cursor) builder.append(source.substring(cursor, end))
    }

    protected fun indent(depth: Int): String {
        while (indents.size <= depth) indents.add(" ".repeat(indents.size * INDENT))
        return indents[depth]
    }

    private companion object {
        const val INDENT = 2
    }
}

internal class SyntaxHighlighter(val lexer: Lexer, val renderer: StreamingBodyRenderer)

internal fun BodySyntax.highlighter(
    input: CharStream,
    prettyPrint: Boolean,
    theme: BodyRendererTheme,
): SyntaxHighlighter? {
    val (lexer, renderer) = when (this) {
        BodySyntax.Json -> JSONLexer(input) to StreamingJsonRenderer(prettyPrint, theme)
        BodySyntax.Xml -> XMLLexer(input) to StreamingMarkupRenderer(prettyPrint, theme, XmlMarkupKind)
        BodySyntax.Html -> HTMLLexer(input) to StreamingMarkupRenderer(prettyPrint, theme, HtmlMarkupKind)
        BodySyntax.FormUrlEncoded -> FormUrlEncodedLexer(input) to StreamingFormUrlEncodedRenderer(prettyPrint, theme)
        BodySyntax.None -> return null
    }
    lexer.removeErrorListeners()
    return SyntaxHighlighter(lexer, renderer)
}
