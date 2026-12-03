package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

internal class PagedBodyFileTest : FunSpec({
    fun write(text: StyledText): PagedBodyFile = PagedBodyFileWriter(MemoryBodyFileStore()).write("body", text)

    fun styled(block: StyledTextBuilder.() -> Unit): StyledText = StyledTextBuilder().apply(block).build()

    /** The styles of [text] as (start, end, color, flags). */
    fun stylesOf(text: StyledText): List<List<Int>> = (0 until text.runs.size).map { run ->
        listOf(text.runs.start(run), text.runs.end(run), text.runs.color(run), text.runs.flags(run))
    }

    test("a blank text has no pages") {
        write(styled { append(" \n ") }).pageCount shouldBe 0
    }

    test("reads back the text and its styles") {
        val page = write(
            styled {
                append("plain ")
                append("red", Color(255, 0, 0))
                append(" bold", isBold = true)
                append(" é😀")
            },
        ).readPage(0)

        page.text shouldBe "plain red bold é😀"
        stylesOf(page) shouldBe listOf(
            listOf(6, 9, Color(255, 0, 0).argb, StyleRuns.HAS_COLOR),
            listOf(9, 14, 0, StyleRuns.BOLD),
        )
    }

    test("splits a long text into pages ending after a line break") {
        val line = "x".repeat(99) + "\n"
        val file = write(styled { repeat(1000) { append(line) } })

        val pages = (0 until file.pageCount).map { file.readPage(it).text }

        file.pageCount shouldBe 7
        pages.joinToString("") shouldBe line.repeat(1000)
        pages.all { it.endsWith("\n") } shouldBe true
    }

    test("cuts a line longer than a page") {
        val file = write(styled { append("x".repeat(40_000)) })

        file.pageCount shouldBe 3
        (0 until file.pageCount).sumOf { file.readPage(it).text.length } shouldBe 40_000
    }

    test("never cuts between the two chars of a surrogate pair") {
        val file = write(styled { append("x".repeat(16_383) + "😀" + "x".repeat(10)) })

        file.readPage(0).text shouldBe "x".repeat(16_383)
        file.readPage(1).text shouldBe "😀" + "x".repeat(10)
    }

    test("a style crossing a page end is split between the pages") {
        val blue = Color(0, 0, 255).argb
        val file = write(
            styled {
                append("x".repeat(16_000))
                append("y".repeat(1_000), Color(0, 0, 255))
            },
        )

        stylesOf(file.readPage(0)) shouldBe listOf(listOf(16_000, 16_384, blue, StyleRuns.HAS_COLOR))
        stylesOf(file.readPage(1)) shouldBe listOf(listOf(0, 616, blue, StyleRuns.HAS_COLOR))
    }

    test("files with the same name in the same store are equal") {
        val store = MemoryBodyFileStore()
        val writer = PagedBodyFileWriter(store)

        writer.write("body", styled { append("a") }) shouldBe PagedBodyFile(store, "body")
    }

    test("deletes the files starting with a prefix") {
        val store = MemoryBodyFileStore()
        val writer = PagedBodyFileWriter(store)
        writer.write("call-request-plain", styled { append("a") })
        writer.write("call-response-plain", styled { append("b") })

        writer.delete("call-request-")

        PagedBodyFile(store, "call-response-plain").readPage(0).text shouldBe "b"
        runCatching { PagedBodyFile(store, "call-request-plain").pageCount }.isFailure shouldBe true
    }
})
