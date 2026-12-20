package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.Lexer
import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import peekniko.internal.json.generated.FormUrlEncodedLexer
import peekniko.internal.json.generated.HTMLLexer
import peekniko.internal.json.generated.JSONLexer
import peekniko.internal.json.generated.XMLLexer

internal const val STREAMING_INDENT = 2

internal fun interface CharSource {
    fun substring(startInclusive: Int, endExclusive: Int): String
}

internal interface StreamingBodyRenderer {
    fun append(builder: SpannedTextBuilder, token: Token, source: CharSource)

    /**
     * Flush anything left pending after the final token has been consumed — a dangling open tag that never saw its
     * close, or trailing text/whitespace past the last token — so a truncated or padded body renders identically to
     * the batch renderer. [end] is the exclusive end index of the whole input. Returns true if anything was appended.
     */
    fun finish(builder: SpannedTextBuilder, end: Int, source: CharSource): Boolean = false

    val retainFrom: Int
}

internal class StreamingBodyRendererFactory {

    fun lexer(syntax: BodySyntax, input: CharStream): Lexer? {
        val lexer = when (syntax) {
            BodySyntax.Json -> JSONLexer(input)
            BodySyntax.Xml -> XMLLexer(input)
            BodySyntax.Html -> HTMLLexer(input)
            BodySyntax.FormUrlEncoded -> FormUrlEncodedLexer(input)
            BodySyntax.None -> return null
        }
        lexer.removeErrorListeners()
        return lexer
    }

    fun renderer(syntax: BodySyntax, prettyPrint: Boolean, theme: BodyRendererTheme): StreamingBodyRenderer? =
        when (syntax) {
            BodySyntax.Json -> StreamingJsonRenderer(prettyPrint, theme)
            BodySyntax.Xml -> StreamingMarkupRenderer(prettyPrint, theme, XmlMarkupKind)
            BodySyntax.Html -> StreamingMarkupRenderer(prettyPrint, theme, HtmlMarkupKind)
            BodySyntax.FormUrlEncoded -> StreamingFormUrlEncodedRenderer(prettyPrint, theme)
            BodySyntax.None -> null
        }
}
