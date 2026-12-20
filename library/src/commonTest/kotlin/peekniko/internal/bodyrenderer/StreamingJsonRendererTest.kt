package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import peekniko.internal.http.BodySyntax

internal class StreamingJsonRendererTest : FunSpec({

    fun highlight(payload: String) = streamed(BodySyntax.Json, prettyPrint = false, payload)
    fun pretty(payload: String) = streamed(BodySyntax.Json, prettyPrint = true, payload).plainText()

    context("highlighting") {
        test("reproduces every character of the source, whitespace included") {
            val payload = """{ "name" : "Ada" , "nums" : [ 1, 2 ] }"""
            highlight(payload).plainText() shouldBe payload
        }

        test("colours the key and the key/value separator apart from the string value") {
            val out = highlight("""{"name":"Ada"}""")
            out shouldContain "[c=Light.key]\"name\"[/c]"
            out shouldContain "[c=Light.separator]:[/c]"
            out shouldContain "[c=Light.string]\"Ada\"[/c]"
        }

        test("colours integers, decimals and exponents as numeric values") {
            val out = highlight("""{"i":7,"d":3.14,"e":1e9}""")
            out shouldContain "[c=Light.integer]7[/c]"
            out shouldContain "[c=Light.integer]3.14[/c]"
            out shouldContain "[c=Light.integer]1e9[/c]"
        }

        test("colours booleans and null as literals") {
            val out = highlight("""{"ok":true,"no":false,"x":null}""")
            out shouldContain "[c=Light.boolean]true[/c]"
            out shouldContain "[c=Light.boolean]false[/c]"
            out shouldContain "[c=Light.boolean]null[/c]"
        }

        test("flushes trailing whitespace left after the final token") {
            highlight("{\"a\":1}\n\n  ").plainText() shouldBe "{\"a\":1}\n\n  "
        }
    }

    context("pretty printing") {
        test("expands an object onto indented lines") {
            pretty("""{"a":1,"b":2}""") shouldBe """
                {
                  "a": 1,
                  "b": 2
                }
            """.trimIndent()
        }

        test("indents nested objects and arrays two spaces per level") {
            pretty("""{"a":{"b":[1,2]}}""") shouldBe """
                {
                  "a": {
                    "b": [
                      1,
                      2
                    ]
                  }
                }
            """.trimIndent()
        }

        test("keeps empty objects and arrays on one line") {
            pretty("""{"o":{},"a":[]}""") shouldBe """
                {
                  "o": {},
                  "a": []
                }
            """.trimIndent()
        }

        test("reconstructs from tokens, dropping trailing whitespace rather than reflowing it") {
            pretty("{\"a\":1}\n\n   ") shouldBe """
                {
                  "a": 1
                }
            """.trimIndent()
        }
    }
})
