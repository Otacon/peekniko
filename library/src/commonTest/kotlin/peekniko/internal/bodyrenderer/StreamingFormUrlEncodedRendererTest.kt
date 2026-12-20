package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import peekniko.internal.http.BodySyntax

internal class StreamingFormUrlEncodedRendererTest : FunSpec({

    fun highlight(payload: String) = streamed(BodySyntax.FormUrlEncoded, prettyPrint = false, payload)
    fun pretty(payload: String) = streamed(BodySyntax.FormUrlEncoded, prettyPrint = true, payload).plainText()

    context("highlighting") {
        test("reproduces every character of the source, plus-escapes included") {
            val payload = "name=Ada+Lovelace&age=7"
            highlight(payload).plainText() shouldBe payload
        }

        test("colours keys, values and the separators apart") {
            highlight("name=Ada&age=7") shouldBe
                "[c=Light.key]name[/c][c=Light.separator]=[/c][c=Light.boolean]Ada[/c]" +
                "[c=Light.separator]&[/c][c=Light.key]age[/c][c=Light.separator]=[/c][c=Light.boolean]7[/c]"
        }

        test("colours a valueless field as a key") {
            highlight("flag") shouldContain "[c=Light.key]flag[/c]"
        }

        test("flushes a trailing separator left after the final pair") {
            highlight("a=1&").plainText() shouldBe "a=1&"
        }
    }

    context("pretty printing") {
        test("puts each pair on its own line with a spaced equals") {
            pretty("name=Ada&age=7") shouldBe "name = Ada\nage = 7"
        }

        test("decodes plus to a space") {
            pretty("q=Ada+Lovelace") shouldBe "q = Ada Lovelace"
        }

        test("keeps a valueless field on its own line") {
            pretty("flag&x=1") shouldBe "flag\nx = 1"
        }
    }
})
