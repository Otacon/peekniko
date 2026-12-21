package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe
import org.antlr.v4.kotlinruntime.CharStream
import org.antlr.v4.kotlinruntime.StringCharStream
import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import java.io.StringReader

internal class ReaderCharStreamTest : FunSpec({

    data class Lexed(val type: Int, val start: Int, val end: Int, val text: String)

    fun lex(syntax: BodySyntax, input: CharStream, source: CharSource, afterToken: (Token) -> Unit = {}): List<Lexed> {
        val lexer = checkNotNull(syntax.highlighter(input, prettyPrint = false, BodyRendererTheme.Light)).lexer
        return buildList {
            while (true) {
                val token = lexer.nextToken()
                if (token.type == Token.EOF) break
                add(Lexed(token.type, token.startIndex, token.endIndex, source.substring(token.startIndex, token.endIndex)))
                afterToken(token)
            }
        }
    }

    fun inMemory(syntax: BodySyntax, payload: String): List<Lexed> {
        val stream = ReaderCharStream(StringReader(payload).asCharInput())
        return lex(syntax, StringCharStream(payload), stream)
    }

    fun trimmedAfterEveryToken(syntax: BodySyntax, payload: String): List<Lexed> {
        val stream = ReaderCharStream(StringReader(payload).asCharInput(), blockSize = 4, trimThreshold = 1)
        return lex(syntax, stream, stream) { token -> stream.dropBefore(token.startIndex) }
    }

    context("lexing while the window slides and trims after every token yields the in-memory tokens") {
        withData(
            nameFn = { (syntax, _) -> syntax.name },
            BodySyntax.Json to """{"name":"Ada","age":7,"nested":{"list":[1,2,"three"],"ok":true}}""",
            BodySyntax.Xml to "<note id=\"1\"><to>Ada</to><!-- note --><empty/></note>",
            BodySyntax.Html to "<html><body class=\"c\"><p>Hello world</p><br></body></html>",
            BodySyntax.FormUrlEncoded to "name=Ada+Lovelace&age=7&flag&city=London",
        ) { (syntax, payload) ->
            trimmedAfterEveryToken(syntax, payload) shouldBe inMemory(syntax, payload)
        }
    }

    test("reads text that spans several blocks") {
        val payload = "0123456789abcdefghijklmnopqrstuvwxyz"
        val stream = ReaderCharStream(StringReader(payload).asCharInput(), blockSize = 4)
        stream.substring(2, 30) shouldBe payload.substring(2, 30)
        stream.substring(0, payload.length) shouldBe payload
        stream.charAt(31) shouldBe 'v'
    }

    test("forgets text before a trim once past the threshold, keeping what follows") {
        val stream = ReaderCharStream(StringReader("0123456789").asCharInput(), blockSize = 4, trimThreshold = 4)
        stream.seek(6)

        stream.dropBefore(3)
        stream.substring(0, 6) shouldBe "012345"

        stream.dropBefore(5)
        stream.substring(0, 6) shouldBe "5"
        stream.substring(5, 10) shouldBe "56789"
    }

    test("never trims past the current position") {
        val stream = ReaderCharStream(StringReader("0123456789").asCharInput(), trimThreshold = 1)
        stream.seek(2)
        stream.dropBefore(8)
        stream.substring(2, 4) shouldBe "23"
    }

    test("reports the full length once the input is drained") {
        ReaderCharStream(StringReader("0123456789").asCharInput(), blockSize = 3).size() shouldBe 10
    }
})
