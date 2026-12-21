package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import peekniko.bbText
import peekniko.internal.http.BodySyntax

internal class StreamingBodyRendererIntegrationTest : FunSpec({

    context("highlighting a whole body matches the batch renderer") {
        test("json") {
            val payload = """{"name":"Ada","age":7,"ok":true,"x":null,"pi":3.14,"list":[1,"two"]}"""
            streamed(BodySyntax.Json, prettyPrint = false, payload, BodyRendererTheme.Light) shouldBe
                BodyRendererJson().syntaxHighlight(BodyRendererTheme.Light, payload, "application/json").bbText
        }

        test("xml") {
            val payload = "<note id=\"1\"><to>Ada</to><!-- hi --><empty/></note>"
            streamed(BodySyntax.Xml, prettyPrint = false, payload, BodyRendererTheme.Light) shouldBe
                BodyRendererXml().syntaxHighlight(BodyRendererTheme.Light, payload, "application/xml").bbText
        }

        test("html") {
            val payload = "<html><body class=\"c\"><p>Hello</p><br></body></html>"
            streamed(BodySyntax.Html, prettyPrint = false, payload, BodyRendererTheme.Light) shouldBe
                BodyRendererHtml().syntaxHighlight(BodyRendererTheme.Light, payload, "text/html").bbText
        }

        test("form url encoded") {
            val payload = "name=Ada+Lovelace&age=7&flag"
            streamed(BodySyntax.FormUrlEncoded, prettyPrint = false, payload, BodyRendererTheme.Light) shouldBe
                BodyRendererFormUrlEncoded()
                    .syntaxHighlight(BodyRendererTheme.Light, payload, "application/x-www-form-urlencoded").bbText
        }
    }

    context("pretty printing a whole body matches the batch formatter") {
        test("json") {
            val payload = """{"a":1,"b":[1,2],"c":{"d":"e"},"f":[]}"""
            streamed(BodySyntax.Json, prettyPrint = true, payload).plainText() shouldBe
                BodyRendererJson().format(payload, "application/json")
        }

        test("xml") {
            val payload = "<note id=\"1\"><to>Ada</to><body><p>Hello</p><br/></body><!-- end --></note>"
            streamed(BodySyntax.Xml, prettyPrint = true, payload).plainText() shouldBe
                BodyRendererXml().format(payload, "application/xml")
        }

        test("html") {
            val payload = "<html><head><title>T</title></head><body><ul><li>one</li><li>two</li></ul></body></html>"
            streamed(BodySyntax.Html, prettyPrint = true, payload).plainText() shouldBe
                BodyRendererHtml().format(payload, "text/html")
        }

        test("form url encoded") {
            val payload = "name=Ada+Lovelace&age=7"
            streamed(BodySyntax.FormUrlEncoded, prettyPrint = true, payload).plainText() shouldBe
                BodyRendererFormUrlEncoded().format(payload, "application/x-www-form-urlencoded")
        }
    }

    context("a truncated body still matches the batch renderer once the tail is flushed") {
        test("xml whose final tag never closes") {
            val payload = "<note id=\"1\"><to>Ada</to><partial attr=\"x\""
            streamed(BodySyntax.Xml, prettyPrint = false, payload, BodyRendererTheme.Light) shouldBe
                BodyRendererXml().syntaxHighlight(BodyRendererTheme.Light, payload, "application/xml").bbText
        }
    }
})
