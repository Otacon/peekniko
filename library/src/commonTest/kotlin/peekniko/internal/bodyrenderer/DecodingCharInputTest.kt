package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.buffered

internal class DecodingCharInputTest : FunSpec({

    fun readAll(bytes: ByteArray, charset: String? = null, blockSize: Int = 8 * 1024, bufferSize: Int = 5): String {
        val input = DecodingCharInput(Buffer().apply { write(bytes) }, charset, blockSize)
        val buffer = CharArray(bufferSize)
        return buildString {
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                appendRange(buffer, 0, read)
            }
        }
    }

    fun String.latin1Bytes() = ByteArray(length) { this[it].code.toByte() }

    // How many replacement characters a malformed sequence gets differs between platforms.
    fun String.shouldBeReplacementCharacters() {
        (isNotEmpty() && all { it == '\uFFFD' }) shouldBe true
    }

    test("decodes multi-byte characters that straddle the blocks it reads") {
        val payload = "café ☕ built with piñata — ☃ 𝄞".repeat(8)
        for (blockSize in 1..6) readAll(payload.encodeToByteArray(), blockSize = blockSize) shouldBe payload
    }

    context("decodes single byte charsets byte by byte, whatever their spelling") {
        withData("ISO-8859-1", "iso-8859-1", "ISO_8859_1", "latin1", "LATIN1") { charset ->
            readAll("café".latin1Bytes(), charset = charset) shouldBe "café"
        }
    }

    test("decodes US-ASCII") {
        readAll("plain text".encodeToByteArray(), charset = "US-ASCII") shouldBe "plain text"
    }

    test("decodes bytes above 0x7F as ISO-8859-1 for US-ASCII, where the JVM replaces them") {
        readAll("café".latin1Bytes(), charset = "us-ascii") shouldBe "café"
    }

    test("decodes a charset it has no decoder for, such as windows-1252, as UTF-8") {
        readAll("café".encodeToByteArray(), charset = "windows-1252") shouldBe "café"
    }

    test("falls back to UTF-8 for an unknown charset") {
        readAll("café".encodeToByteArray(), charset = "no-such-charset") shouldBe "café"
    }

    test("replaces a truncated sequence at the end of the input") {
        val decoded = readAll(byteArrayOf(0x61, 0xE2.toByte(), 0x98.toByte()))

        decoded.first() shouldBe 'a'
        decoded.drop(1).shouldBeReplacementCharacters()
    }

    test("replaces a malformed sequence in the middle and keeps decoding after it") {
        for (blockSize in 1..4) {
            val decoded = readAll(byteArrayOf(0x61, 0xE2.toByte(), 0x41, 0x62), blockSize = blockSize)

            decoded.first() shouldBe 'a'
            decoded.takeLast(2) shouldBe "Ab"
            decoded.drop(1).dropLast(2).shouldBeReplacementCharacters()
        }
    }

    test("reads nothing into an empty buffer") {
        DecodingCharInput(Buffer().apply { write("text".encodeToByteArray()) }, null).read(CharArray(0)) shouldBe 0
    }

    test("ends straight away for an empty input") {
        DecodingCharInput(Buffer(), null).read(CharArray(4)) shouldBe -1
    }

    test("closes the source it decodes") {
        var closed = false
        val source = object : RawSource {
            override fun readAtMostTo(sink: Buffer, byteCount: Long): Long = -1

            override fun close() {
                closed = true
            }
        }

        DecodingCharInput(source.buffered(), null).close()

        closed shouldBe true
    }

    test("finds the end of the last complete UTF-8 sequence") {
        completeUtf8Prefix("a☕".encodeToByteArray()) shouldBe 4
        completeUtf8Prefix("a☕".encodeToByteArray().copyOf(3)) shouldBe 1
        completeUtf8Prefix("a𝄞".encodeToByteArray().copyOf(4)) shouldBe 1
        completeUtf8Prefix("a☕b".encodeToByteArray(), size = 3) shouldBe 1
        completeUtf8Prefix(ByteArray(0)) shouldBe 0
    }
})
