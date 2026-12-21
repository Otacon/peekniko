package peekniko.internal.bodyrenderer

import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.json.generated.HTMLLexer
import peekniko.internal.json.generated.XMLLexer

internal class StreamingMarkupRenderer(
    prettyPrint: Boolean,
    theme: BodyRendererTheme,
    private val kindOf: (Int) -> MarkupKind,
) : StreamingBodyRenderer(prettyPrint, theme) {

    private var tagStart: Int? = null
    private var depth = 0
    private var lastChar: Char? = null

    override fun append(builder: SpannedTextBuilder, token: Token, source: CharSource) {
        val kind = kindOf(token.type)
        val openStart = tagStart
        when {
            kind == MarkupKind.Open -> tagStart = token.startIndex
            openStart != null && kind == MarkupKind.Close -> {
                emit(builder, MarkupToken(openStart, token.endIndex - 1, MarkupKind.Tag), source)
                tagStart = null
            }

            openStart == null -> emit(builder, MarkupToken(token.startIndex, token.endIndex - 1, kind), source)
        }
    }

    override fun finish(builder: SpannedTextBuilder, end: Int, source: CharSource): Boolean {
        val unclosedTagStart = tagStart
        return when {
            unclosedTagStart != null -> {
                emit(builder, MarkupToken(unclosedTagStart, end - 1, MarkupKind.Tag), source)
                tagStart = null
                true
            }

            end > cursor -> {
                val trailing = source.substring(cursor, end)
                if (prettyPrint) appendPrettyText(builder, trailing) else appendRaw(builder, trailing)
                cursor = end
                true
            }

            else -> false
        }
    }

    private fun emit(builder: SpannedTextBuilder, markup: MarkupToken, source: CharSource) {
        val end = markup.end + 1
        if (prettyPrint) {
            if (markup.start > cursor) appendPrettyText(builder, source.substring(cursor, markup.start))
            cursor = end
            val text = source.substring(markup.start, end).trim()
            if (text.isEmpty()) return
            if (markup.kind == MarkupKind.Tag && text.startsWith("</")) depth = (depth - 1).coerceAtLeast(0)
            if (lastChar != null && lastChar != '\n') appendRaw(builder, "\n")
            appendRaw(builder, indent(depth))
            appendPiece(builder, text, markup.kind)
            if (markup.kind == MarkupKind.Tag && isOpeningContainer(text)) depth++
        } else {
            if (markup.start > cursor) appendRaw(builder, source.substring(cursor, markup.start))
            appendPiece(builder, source.substring(markup.start, end), markup.kind)
            cursor = end
        }
    }

    private fun appendPrettyText(builder: SpannedTextBuilder, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (lastChar != null && lastChar != '\n') appendRaw(builder, "\n")
        appendRaw(builder, trimmed, theme.text)
    }

    private fun appendPiece(builder: SpannedTextBuilder, text: String, kind: MarkupKind) = when (kind) {
        MarkupKind.Tag -> appendTag(builder, text)
        MarkupKind.Comment -> appendRaw(builder, text, theme.comment)
        MarkupKind.Doctype -> appendRaw(builder, text, theme.doctype)
        else -> appendRaw(builder, text, theme.text)
    }

    private fun appendTag(builder: SpannedTextBuilder, text: String) {
        val end = text.length
        var index = 0
        if (index < end && text[index] == '<') {
            appendRaw(builder, "<", theme.separator)
            index++
        }
        if (index < end && (text[index] == '/' || text[index] == '?')) {
            appendRaw(builder, text[index].asSeparator(), theme.separator)
            index++
        }
        val nameStart = index
        while (index < end && !text[index].isWhitespace() && text[index] !in "/>?") index++
        if (index > nameStart) appendRaw(builder, text.substring(nameStart, index), theme.tag)
        while (index < end) {
            val character = text[index]
            when {
                character.isWhitespace() -> {
                    val whitespaceStart = index
                    while (index < end && text[index].isWhitespace()) index++
                    appendRaw(builder, text.substring(whitespaceStart, index))
                }

                character == '>' || character == '/' || character == '?' || character == '=' -> {
                    appendRaw(builder, character.asSeparator(), theme.separator)
                    index++
                }

                character == '\'' || character == '"' -> {
                    val valueStart = index
                    index++
                    while (index < end && text[index] != character) index++
                    if (index < end) index++
                    appendRaw(builder, text.substring(valueStart, index), theme.attributeValue)
                }

                else -> {
                    val attributeStart = index
                    while (index < end && !text[index].isWhitespace() && text[index] !in "=/>?") index++
                    if (index == attributeStart) index++
                    appendRaw(builder, text.substring(attributeStart, index), theme.attributeName)
                }
            }
        }
    }

    private fun appendRaw(builder: SpannedTextBuilder, text: String, color: Color? = null) {
        if (text.isEmpty()) return
        builder.append(text, color)
        lastChar = text.last()
    }

    private fun isOpeningContainer(tag: String): Boolean {
        if (tag.startsWith("</") || tag.endsWith("/>") || tag.startsWith("<!") || tag.startsWith("<?")) return false
        val name = tag.drop(1).takeWhile { it.isLetterOrDigit() || it in "-:_" }.lowercase()
        return name !in VOID_ELEMENTS
    }
}

private fun Char.asSeparator(): String = when (this) {
    '>' -> ">"
    '/' -> "/"
    '?' -> "?"
    '=' -> "="
    else -> toString()
}

private val VOID_ELEMENTS = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr",
)

internal val XmlMarkupKind: (Int) -> MarkupKind = { type ->
    when (type) {
        XMLLexer.Tokens.OPEN -> MarkupKind.Open
        XMLLexer.Tokens.CLOSE, XMLLexer.Tokens.SLASH_CLOSE -> MarkupKind.Close
        XMLLexer.Tokens.PI -> MarkupKind.Tag
        XMLLexer.Tokens.COMMENT -> MarkupKind.Comment
        XMLLexer.Tokens.CDATA -> MarkupKind.Cdata
        XMLLexer.Tokens.DTD -> MarkupKind.Doctype
        else -> MarkupKind.Text
    }
}

internal val HtmlMarkupKind: (Int) -> MarkupKind = { type ->
    when (type) {
        HTMLLexer.Tokens.TAG_OPEN -> MarkupKind.Open
        HTMLLexer.Tokens.TAG_CLOSE, HTMLLexer.Tokens.TAG_SLASH_CLOSE -> MarkupKind.Close
        HTMLLexer.Tokens.SCRIPT_OPEN, HTMLLexer.Tokens.STYLE_OPEN, HTMLLexer.Tokens.XML, HTMLLexer.Tokens.SCRIPTLET ->
            MarkupKind.Tag

        HTMLLexer.Tokens.HTML_COMMENT, HTMLLexer.Tokens.HTML_CONDITIONAL_COMMENT -> MarkupKind.Comment
        HTMLLexer.Tokens.CDATA -> MarkupKind.Cdata
        HTMLLexer.Tokens.DTD -> MarkupKind.Doctype
        else -> MarkupKind.Text
    }
}
