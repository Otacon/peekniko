package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.io.Buffer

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

    test("decodes multi-byte characters that straddle the blocks it reads") {
        val payload = "café ☕ built with piñata — ☃ 𝄞".repeat(8)
        for (blockSize in 1..6) readAll(payload.encodeToByteArray(), blockSize = blockSize) shouldBe payload
    }

    test("decodes single byte charsets byte by byte") {
        val latin1 = byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte())
        readAll(latin1, charset = "ISO-8859-1") shouldBe "café"
    }

    test("falls back to UTF-8 for an unknown charset") {
        readAll("café".encodeToByteArray(), charset = "no-such-charset") shouldBe "café"
    }

    test("replaces a truncated sequence at the end of the input") {
        // How many replacement characters a malformed sequence gets differs between platforms.
        readAll(byteArrayOf(0x61, 0xE2.toByte(), 0x98.toByte())).trimEnd('\uFFFD') shouldBe "a"
    }

    test("ends straight away for an empty input") {
        DecodingCharInput(Buffer(), null).read(CharArray(4)) shouldBe -1
    }

    test("finds the end of the last complete UTF-8 sequence") {
        completeUtf8Prefix("a☕".encodeToByteArray()) shouldBe 4
        completeUtf8Prefix("a☕".encodeToByteArray().copyOf(3)) shouldBe 1
        completeUtf8Prefix("a𝄞".encodeToByteArray().copyOf(4)) shouldBe 1
        completeUtf8Prefix(ByteArray(0)) shouldBe 0
    }
})
