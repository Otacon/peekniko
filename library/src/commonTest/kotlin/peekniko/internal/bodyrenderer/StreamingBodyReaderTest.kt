package peekniko.internal.bodyrenderer

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.files.FileNotFoundException
import peekniko.bbText
import peekniko.internal.http.BodySyntax
import peekniko.internal.io.MemoryFileStore

internal class StreamingBodyReaderTest : FunSpec({

    fun reader(
        payload: ByteArray,
        syntax: BodySyntax,
        prettyPrint: Boolean = false,
        charset: String? = null,
        tokensPerChunk: Int = 600,
        charsPerChunk: Int = 8 * 1024,
    ) = StreamingBodyReader(
        openSource = { Buffer().apply { write(payload) } },
        charset = charset,
        syntax = syntax,
        prettyPrint = prettyPrint,
        theme = BodyRendererTheme.Light,
        tokensPerChunk = tokensPerChunk,
        charsPerChunk = charsPerChunk,
    )

    fun chunks(reader: StreamingBodyReader): List<SpannedText> = buildList {
        while (true) add(reader.next() ?: break)
    }

    fun readAll(reader: StreamingBodyReader): String = chunks(reader).joinToString("") { it.bbText.plainText() }

    test("streams a verbatim body in character chunks") {
        val payload = "line one\nline two\nthe quick brown fox jumps over the lazy dog\nend"
        val reader = reader(payload.encodeToByteArray(), BodySyntax.None, charsPerChunk = 7)
        val produced = chunks(reader).map { it.bbText.plainText() }
        produced.dropLast(1).forEach { it.length shouldBe 7 }
        produced.joinToString("") shouldBe payload
    }

    test("streams highlighted json across many token chunks without changing the text") {
        val payload = """{"name":"Ada","age":7,"items":[1,2,3,"four"],"ok":true,"x":null}"""
        readAll(reader(payload.encodeToByteArray(), BodySyntax.Json, tokensPerChunk = 2)) shouldBe payload
    }

    test("streams pretty printed json across many token chunks") {
        val payload = """{"a":1,"b":[1,2],"c":{"d":"e"}}"""
        readAll(reader(payload.encodeToByteArray(), BodySyntax.Json, prettyPrint = true, tokensPerChunk = 2)) shouldBe
            BodyRendererJson().format(payload, "application/json")
    }

    test("decodes multi-byte characters that straddle chunk boundaries of a verbatim body") {
        val payload = "café ☕ built with piñata — ☃".repeat(8)
        readAll(reader(payload.encodeToByteArray(), BodySyntax.None, charsPerChunk = 6)) shouldBe payload
    }

    test("highlights a body longer than the read window, with multi-byte characters across its blocks") {
        val payload = "[" + List(2_000) { """{"name":"café ☕ $it"}""" }.joinToString(",") + "]"
        val produced = chunks(reader(payload.encodeToByteArray(), BodySyntax.Json, tokensPerChunk = 7))
        (produced.size > 1) shouldBe true
        produced.joinToString("") { it.bbText } shouldBe
            BodyRendererJson().syntaxHighlight(BodyRendererTheme.Light, payload, "application/json").bbText
    }

    test("streams highlighted xml across many chunks, matching the batch renderer") {
        val payload = "<note id=\"1\"><to>Ada</to><body><p>Hello world</p><empty/></body></note>".repeat(8)
        val produced = chunks(reader(payload.encodeToByteArray(), BodySyntax.Xml, tokensPerChunk = 3))
        (produced.size > 1) shouldBe true
        produced.joinToString("") { it.bbText } shouldBe
            BodyRendererXml().syntaxHighlight(BodyRendererTheme.Light, payload, "application/xml").bbText
    }

    test("streams pretty printed html across chunks, matching the batch formatter") {
        val payload = "<html><body><ul><li>one</li><li>two</li><li>three</li></ul></body></html>".repeat(4)
        val produced = chunks(reader(payload.encodeToByteArray(), BodySyntax.Html, prettyPrint = true, tokensPerChunk = 3))
        (produced.size > 1) shouldBe true
        produced.joinToString("") { it.bbText.plainText() } shouldBe BodyRendererHtml().format(payload, "text/html")
    }

    test("decodes the body with the declared charset") {
        val payload = "café"
        val latin1 = ByteArray(payload.length) { payload[it].code.toByte() }
        readAll(reader(latin1, BodySyntax.None, charset = "ISO-8859-1")) shouldBe payload
    }

    test("falls back to UTF-8 for an unknown charset") {
        val payload = "café"
        readAll(reader(payload.encodeToByteArray(), BodySyntax.None, charset = "no-such-charset")) shouldBe payload
    }

    test("ends straight away for an empty body") {
        reader(ByteArray(0), BodySyntax.Json).next() shouldBe null
        reader(ByteArray(0), BodySyntax.None).next() shouldBe null
    }

    test("ends once closed, even halfway through the body") {
        val reader = reader("a".repeat(100).encodeToByteArray(), BodySyntax.None, charsPerChunk = 10)
        reader.next()!!.bbText shouldBe "a".repeat(10)
        reader.close()
        reader.next() shouldBe null
    }

    test("fails to read a body file that no longer exists") {
        val reader = StreamingBodyReader(
            openSource = { MemoryFileStore().source("missing") },
            charset = null,
            syntax = BodySyntax.Json,
            prettyPrint = false,
            theme = BodyRendererTheme.Light,
        )
        shouldThrow<FileNotFoundException> { reader.next() }
    }
})
