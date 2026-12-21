package peekniko.internal.http

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.shouldBe

internal class ContentTypesTest : FunSpec({

    context("toBodySyntax") {
        withData(
            nameFn = { (contentType, syntax) -> "$contentType is $syntax" },
            "application/json" to BodySyntax.Json,
            "application/problem+json" to BodySyntax.Json,
            "Application/JSON; charset=utf-8" to BodySyntax.Json,
            "text/xml" to BodySyntax.Xml,
            "application/atom+xml" to BodySyntax.Xml,
            "text/html; charset=utf-8" to BodySyntax.Html,
            "application/xhtml+xml" to BodySyntax.Html,
            "application/x-www-form-urlencoded" to BodySyntax.FormUrlEncoded,
            "text/plain" to BodySyntax.None,
        ) { (contentType, syntax) ->
            contentType.toBodySyntax() shouldBe syntax
        }

        test("has no syntax without a content type") {
            null.toBodySyntax() shouldBe BodySyntax.None
        }
    }

    context("charset") {
        withData(
            nameFn = { (contentType, charset) -> "$contentType has charset $charset" },
            "text/plain; charset=ISO-8859-1" to "ISO-8859-1",
            "text/plain;charset=\"utf-16\"" to "utf-16",
            "text/plain; Charset=UTF-8; format=flowed" to "UTF-8",
            "text/plain; format=flowed" to null,
            "text/plain; charset=" to null,
            "text/plain" to null,
        ) { (contentType, charset) ->
            contentType.charset() shouldBe charset
        }

        test("has no charset without a content type") {
            null.charset() shouldBe null
        }
    }
})
