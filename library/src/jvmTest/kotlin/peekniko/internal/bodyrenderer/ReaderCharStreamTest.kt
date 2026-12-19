package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.antlr.v4.kotlinruntime.StringCharStream
import org.antlr.v4.kotlinruntime.Token
import peekniko.internal.http.BodySyntax
import java.io.StringReader

internal class ReaderCharStreamTest : FunSpec({

    val factory = StreamingBodyRendererFactory()

    data class Lexed(val type: Int, val start: Int, val end: Int, val text: String)

    fun reference(syntax: BodySyntax, payload: String): List<Lexed> {
        val lexer = checkNotNull(factory.lexer(syntax, StringCharStream(payload)))
        return buildList {
            while (true) {
                val token = lexer.nextToken()
                if (token.type == Token.EOF) break
                add(Lexed(token.type, token.startIndex, token.endIndex, payload.substring(token.startIndex, token.endIndex)))
            }
        }
    }

    fun windowed(syntax: BodySyntax, payload: String): List<Lexed> {
        // A tiny block size and aggressive trimming force the stream to slide its window every few characters.
        val stream = ReaderCharStream(StringReader(payload), blockSize = 4)
        val lexer = checkNotNull(factory.lexer(syntax, stream))
        return buildList {
            while (true) {
                val token = lexer.nextToken()
                if (token.type == Token.EOF) break
                add(Lexed(token.type, token.startIndex, token.endIndex, stream.text(token.startIndex, token.endIndex)))
                stream.dropBefore(token.startIndex - 2)
            }
        }
    }

    test("lexing a lazily windowed stream yields the same tokens as an in-memory one") {
        val payloads = mapOf(
            BodySyntax.Json to """{"name":"Ada","age":7,"nested":{"list":[1,2,"three"],"ok":true}}""",
            BodySyntax.Xml to "<note id=\"1\"><to>Ada</to><!-- note --><empty/></note>",
            BodySyntax.Html to "<html><body class=\"c\"><p>Hello world</p><br></body></html>",
            BodySyntax.FormUrlEncoded to "name=Ada+Lovelace&age=7&flag&city=London",
        )
        for ((syntax, payload) in payloads) {
            windowed(syntax, payload) shouldBe reference(syntax, payload)
        }
    }

    test("reads text that spans several blocks") {
        val payload = "0123456789abcdefghijklmnopqrstuvwxyz"
        val stream = ReaderCharStream(StringReader(payload), blockSize = 4)
        stream.text(2, 30) shouldBe payload.substring(2, 30)
        stream.text(0, payload.length) shouldBe payload
    }
})
