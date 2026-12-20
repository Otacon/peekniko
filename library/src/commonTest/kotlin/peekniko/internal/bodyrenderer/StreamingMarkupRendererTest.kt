package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import peekniko.internal.http.BodySyntax

internal class StreamingMarkupRendererTest : FunSpec({

    fun highlightXml(payload: String) = streamed(BodySyntax.Xml, prettyPrint = false, payload)
    fun prettyXml(payload: String) = streamed(BodySyntax.Xml, prettyPrint = true, payload).plainText()
    fun highlightHtml(payload: String) = streamed(BodySyntax.Html, prettyPrint = false, payload)
    fun prettyHtml(payload: String) = streamed(BodySyntax.Html, prettyPrint = true, payload).plainText()

    context("highlighting") {
        test("reproduces every character of the source") {
            val payload = "<note id=\"1\"><to>Ada</to><!-- hi --><empty/></note>"
            highlightXml(payload).plainText() shouldBe payload
        }

        test("colours a tag's angle brackets, name, attribute name and value apart") {
            highlightXml("<note id=\"1\">Ada</note>") shouldBe
                "[c=Light.separator]<[/c][c=Light.tag]note[/c] [c=Light.attributeName]id[/c]" +
                "[c=Light.separator]=[/c][c=Light.boolean]\"1\"[/c][c=Light.separator]>[/c]" +
                "[c=Light.text]Ada[/c][c=Light.separator]<[/c][c=Light.separator]/[/c]" +
                "[c=Light.tag]note[/c][c=Light.separator]>[/c]"
        }

        test("colours comments as a whole") {
            highlightXml("<a><!-- secret --></a>") shouldContain "[c=Light.comment]<!-- secret -->[/c]"
        }

        test("colours a self-closing tag's name and slash") {
            val out = highlightXml("<empty/>")
            out shouldContain "[c=Light.tag]empty[/c]"
            out shouldContain "[c=Light.separator]/[/c]"
        }

        test("treats an html void element as a plain tag and keeps the text around it") {
            val payload = "<p class=\"c\">Hi</p><br>"
            highlightHtml(payload).plainText() shouldBe payload
            highlightHtml(payload) shouldContain "[c=Light.attributeName]class[/c]"
            highlightHtml(payload) shouldContain "[c=Light.tag]br[/c]"
        }

        test("emits a final tag that never closed, to the end of the input") {
            val payload = "<note><partial attr=\"x\""
            highlightXml(payload).plainText() shouldBe payload
            highlightXml(payload) shouldContain "[c=Light.tag]partial[/c]"
        }
    }

    context("pretty printing") {
        test("indents nested elements and their text two spaces per level") {
            prettyXml("<a><b>text</b></a>") shouldBe """
                <a>
                  <b>
                    text
                  </b>
                </a>
            """.trimIndent()
        }

        test("drops insignificant whitespace between tags") {
            prettyXml("<a>\n  <b>x</b>\n</a>") shouldBe """
                <a>
                  <b>
                    x
                  </b>
                </a>
            """.trimIndent()
        }

        test("does not indent children under an html void element") {
            prettyHtml("<p>a<br>b</p>") shouldBe """
                <p>
                  a
                  <br>
                  b
                </p>
            """.trimIndent()
        }

        test("lays out a list, closing each item before the next") {
            prettyHtml("<ul><li>one</li><li>two</li></ul>") shouldBe """
                <ul>
                  <li>
                    one
                  </li>
                  <li>
                    two
                  </li>
                </ul>
            """.trimIndent()
        }

        test("still emits a final tag that never closed") {
            prettyXml("<a><b attr=\"x\"") shouldBe "<a>\n  <b attr=\"x\""
        }
    }
})
