package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import peekniko.bbText
import peekniko.internal.http.BodySyntax
import java.io.File

internal class StreamingBodyReaderTest : FunSpec({

    val factory = StreamingBodyRendererFactory()

    fun tempFile(bytes: ByteArray): String =
        File.createTempFile("peekniko-body", ".bin").apply { deleteOnExit(); writeBytes(bytes) }.path

    fun readAll(reader: StreamingBodyReader): String = buildString {
        while (true) {
            val chunk = reader.next() ?: break
            append(chunk.bbText.plainText())
        }
    }

    fun chunks(reader: StreamingBodyReader): List<SpannedText> = buildList {
        while (true) add(reader.next() ?: break)
    }

    test("streams a verbatim body in character chunks") {
        val payload = "line one\nline two\nthe quick brown fox jumps over the lazy dog\nend"
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray()),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.None,
            prettyPrint = false,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            charsPerChunk = 7,
        )
        readAll(reader) shouldBe payload
    }

    test("streams highlighted json across many token chunks without changing the text") {
        val payload = """{"name":"Ada","age":7,"items":[1,2,3,"four"],"ok":true,"x":null}"""
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray()),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.Json,
            prettyPrint = false,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            tokensPerChunk = 2,
        )
        readAll(reader) shouldBe payload
    }

    test("streams pretty printed json across many token chunks") {
        val payload = """{"a":1,"b":[1,2],"c":{"d":"e"}}"""
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray()),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.Json,
            prettyPrint = true,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            tokensPerChunk = 2,
        )
        readAll(reader) shouldBe BodyRendererJson().format(payload, "application/json")
    }

    test("decodes multi-byte characters that straddle block boundaries") {
        val payload = "café ☕ built with piñata — ☃".repeat(8)
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray(Charsets.UTF_8)),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.None,
            prettyPrint = false,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            charsPerChunk = 6,
        )
        readAll(reader) shouldBe payload
    }

    test("streams highlighted xml across many windowed chunks, matching the batch renderer") {
        val payload = "<note id=\"1\"><to>Ada</to><body><p>Hello world</p><empty/></body></note>".repeat(8)
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray()),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.Xml,
            prettyPrint = false,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            tokensPerChunk = 3,
        )
        val produced = chunks(reader)
        (produced.size > 1) shouldBe true
        produced.joinToString("") { it.bbText } shouldBe
            BodyRendererXml().syntaxHighlight(BodyRendererTheme.Light, payload, "application/xml").bbText
    }

    test("streams pretty printed html across chunks, matching the batch formatter") {
        val payload = "<html><body><ul><li>one</li><li>two</li><li>three</li></ul></body></html>".repeat(4)
        val reader = StreamingBodyReader(
            filePath = tempFile(payload.toByteArray()),
            charset = Charsets.UTF_8,
            syntax = BodySyntax.Html,
            prettyPrint = true,
            theme = BodyRendererTheme.Light,
            renderers = factory,
            tokensPerChunk = 3,
        )
        val produced = chunks(reader)
        (produced.size > 1) shouldBe true
        produced.joinToString("") { it.bbText.plainText() } shouldBe BodyRendererHtml().format(payload, "text/html")
    }
})

private fun String.plainText(): String {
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
