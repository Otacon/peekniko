package peekniko.internal.io

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

internal class PropertiesTest : FunSpec({

    context("writer") {
        test("writes one key=value per line, in order") {
            val writer = PropertiesWriter()
            writer.appendString("b", "2")
            writer.appendString("a", "1")
            writer.appendString("b", "3")

            writer.text() shouldBe "b=2\na=1\nb=3\n"
        }

        test("writes numbers and booleans as text") {
            val writer = PropertiesWriter()
            writer.appendInt("int", -42)
            writer.appendLong("long", Long.MIN_VALUE)
            writer.appendBoolean("boolean", true)

            writer.text() shouldBe "int=-42\nlong=-9223372036854775808\nboolean=true\n"
        }

        test("writes nothing for a null value") {
            val writer = PropertiesWriter()
            writer.appendString("string", null)
            writer.appendInt("int", null)
            writer.appendLong("long", null)
            writer.appendBoolean("boolean", null)

            writer.text() shouldBe ""
        }

        test("escapes separators, comment marks and white space in keys") {
            val writer = PropertiesWriter()
            writer.appendString("#a b=c:d!\\", "")

            writer.text() shouldBe "\\#a\\ b\\=c\\:d\\!\\\\=\n"
        }

        test("escapes only the spaces at either end of values, and leaves separators as they are") {
            val writer = PropertiesWriter()
            writer.appendString("key", " a b=c:d#!  ")

            writer.text() shouldBe "key=\\ a b=c:d#!\\ \\ \n"
        }

        test("escapes a lone surrogate, and keeps a pair as it is") {
            val writer = PropertiesWriter()
            writer.appendString("${Char(0xD800)}", "a${Char(0xDC00)}b🎉${Char(0xD83C)}")

            writer.text() shouldBe "\\uD800=a\\uDC00b🎉\\uD83C\n"
        }

        test("escapes line breaks, tabs, form feeds and backslashes") {
            val writer = PropertiesWriter()
            writer.appendString("key", "\n\r\t\u000C\\")

            writer.text() shouldBe "key=\\n\\r\\t\\f\\\\\n"
        }

        test("keeps text outside ASCII as it is") {
            val writer = PropertiesWriter()
            writer.appendString("é", "日本語 🎉")

            writer.text() shouldBe "é=日本語 🎉\n"
        }
    }

    context("round trip") {
        // Lone surrogates are built from their codes: Kotlin/JS writes literals to UTF-8, which can't hold them.
        listOf(
            "plain",
            "",
            " leading and trailing ",
            "  ",
            "=:#! all separators",
            "\\ \\n not escapes",
            "line\nbreaks\r\nand\ttabs\u000C",
            "é ü – 日本語 🎉 \u0000 ߿ ࠀ ￿",
            "\ttab and form feed\u000C",
            "lone ${Char(0xD800)} and ${Char(0xDFFF)} surrogates ${Char(0xDBFF)}",
        ).forEach { text ->
            test("reads back \"$text\" as a key and as a value") {
                val writer = PropertiesWriter()
                writer.appendString(text, text)

                val reader = PropertiesReader(writer.toByteArray())

                reader.size shouldBe 1
                reader.key(0) shouldBe text
                reader.value(0) shouldBe text
            }
        }

        test("reads back numbers and booleans") {
            val writer = PropertiesWriter()
            writer.appendInt("int", Int.MIN_VALUE)
            writer.appendLong("long", Long.MAX_VALUE)
            writer.appendBoolean("boolean", false)

            val reader = PropertiesReader(writer.toByteArray())

            reader.getInt("int") shouldBe Int.MIN_VALUE
            reader.getLong("long") shouldBe Long.MAX_VALUE
            reader.getBoolean("boolean") shouldBe false
        }

        // Header names are tokens, plus HTTP/2 pseudo-headers; values are visible ASCII, spaces, tabs and obs-text.
        test("reads back HTTP headers, repeated ones in order") {
            val headers = listOf(
                ":authority" to "example.com",
                ":path" to "/a?b=c&d=e#f",
                "Content-Type" to "application/json; charset=utf-8",
                "X-Custom_Header.1!#\$%&'*+-^`|~" to "\"quoted\", a=b: c; d",
                "Set-Cookie" to "a=1; Path=/; HttpOnly",
                "Set-Cookie" to "b=2; Expires=Wed, 21 Oct 2026 07:28:00 GMT",
                "X-Spaces" to "  leading and trailing  ",
                "X-Tab" to "\tinside\ttabs\t",
                "X-Obs-Text" to "café ÿ",
                "X-Empty" to "",
            )
            val writer = PropertiesWriter()
            headers.forEach { (name, value) -> writer.appendString("request.header.$name", value) }

            val reader = PropertiesReader(writer.toByteArray())

            List(reader.size) { reader.key(it).removePrefix("request.header.") to reader.value(it) } shouldContainExactly
                headers
        }
    }

    context("reader") {
        test("a missing key is null") {
            val reader = read("a=1")

            reader.getString("b") shouldBe null
            reader.getInt("b") shouldBe null
            reader.getLong("b") shouldBe null
            reader.getBoolean("b") shouldBe null
        }

        test("reads no entries from empty text") {
            read("").size shouldBe 0
            read("\r\n\n").size shouldBe 0
        }

        test("keeps every entry of a repeated key, in order, and the last one wins") {
            val reader = read("a=1\nb=2\na=3")

            reader.getString("a") shouldBe "3"
            List(reader.size) { reader.key(it) to reader.value(it) } shouldContainExactly
                listOf("a" to "1", "b" to "2", "a" to "3")
        }

        listOf(
            "key=value",
            "key:value",
            "key value",
            "key = value",
            "key : value",
            "key\t\u000C=  value",
            "   key=value",
        ).forEach { line ->
            test("reads \"$line\" as key and value") {
                val reader = read(line)

                reader.key(0) shouldBe "key"
                reader.value(0) shouldBe "value"
            }
        }

        test("takes only the first separator") {
            read("key:=value").getString("key") shouldBe "=value"
            read("key==value").getString("key") shouldBe "=value"
            read("key = = value").getString("key") shouldBe "= value"
        }

        test("drops the white space at the end of a value") {
            read("key=a value \t\u000C").getString("key") shouldBe "a value"
            read("key=   ").getString("key") shouldBe ""
        }

        test("keeps escaped white space at the end of a value") {
            read("key=value\\ \\t ").getString("key") shouldBe "value \t"
            read("key=value\\\\ ").getString("key") shouldBe "value\\"
        }

        test("reads numbers and booleans with white space around them") {
            val reader = read("int =  42 \nlong:\t-7\t\nboolean  true  ")

            reader.getInt("int") shouldBe 42
            reader.getLong("long") shouldBe -7L
            reader.getBoolean("boolean") shouldBe true
        }

        test("reads a key without a value as an empty value") {
            read("key").getString("key") shouldBe ""
            read("key=").getString("key") shouldBe ""
        }

        test("reads an empty key") {
            read("=value").getString("") shouldBe "value"
        }

        test("skips comments and blank lines") {
            val reader = read("# comment\n  ! another=one\n\n   \t\nkey=value\n#last")

            reader.size shouldBe 1
            reader.getString("key") shouldBe "value"
        }

        test("splits lines at \\n, \\r and \\r\\n") {
            val reader = read("a=1\nb=2\rc=3\r\nd=4")

            List(reader.size) { reader.key(it) } shouldContainExactly listOf("a", "b", "c", "d")
            reader.getString("c") shouldBe "3"
        }

        test("reads \\uXXXX escapes") {
            read("\\u0041=\\u00e9\\u65E5").getString("A") shouldBe "é日"
        }

        test("reads a surrogate pair written as two escapes") {
            read("key=\\uD83C\\uDF89").getString("key") shouldBe "🎉"
        }

        test("reads escapes in one entry without looking at the next line") {
            val reader = read("a=plain\nb=\\u0041")

            reader.getString("a") shouldBe "plain"
            reader.getString("b") shouldBe "A"
        }

        test("reads a backslash before any other character as that character") {
            read("a\\bc=\\x\\y").getString("abc") shouldBe "xy"
        }
    }

    context("malformed text") {
        test("bytes that are not UTF-8") {
            shouldThrow<IllegalArgumentException> { PropertiesReader(byteArrayOf(0x61, 0x3D, -1)) }
        }

        test("a line continuation") {
            shouldThrow<IllegalArgumentException> { read("key=a\\\n  b") }
        }

        test("a line ending in an escaped backslash is not a continuation") {
            read("key=a\\\\\nnext=b").getString("key") shouldBe "a\\"
        }

        test("a comment ending in a backslash is not a continuation") {
            read("# comment\\\nkey=value").getString("key") shouldBe "value"
        }

        // The last ones are full-width and Arabic-Indic digits: digits, but not hex digits.
        listOf("\\u12", "\\u12G4", "\\u", "\\u００４１", "\\u٠٠٤١").forEach { value ->
            test("a malformed unicode escape: $value") {
                shouldThrow<IllegalArgumentException> { read("key=$value") }
                shouldThrow<IllegalArgumentException> { read("$value=value") }
            }
        }

        test("a number that isn't one") {
            val reader = read("int=1.5\nlong=x\nempty=")

            shouldThrow<IllegalArgumentException> { reader.getInt("int") }
            shouldThrow<IllegalArgumentException> { reader.getLong("long") }
            shouldThrow<IllegalArgumentException> { reader.getInt("empty") }
        }

        test("an int out of range") {
            shouldThrow<IllegalArgumentException> { read("int=2147483648").getInt("int") }
        }

        test("a boolean that is neither true nor false") {
            shouldThrow<IllegalArgumentException> { read("boolean=TRUE").getBoolean("boolean") }
        }
    }
})

private fun PropertiesWriter.text(): String = toByteArray().decodeToString()

private fun read(text: String): PropertiesReader = PropertiesReader(text.encodeToByteArray())
