package peekniko.ui.details

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.io.IOException
import peekniko.bbText
import peekniko.internal.bodyrenderer.ChunkReader
import peekniko.internal.bodyrenderer.SpannedText
import peekniko.internal.bodyrenderer.spannedText
import peekniko.internal.http.BodySyntax
import peekniko.ui.details.SourceBodyViewModel.Content

internal class SourceBodyControllerTest : FunSpec({

    class FakeReader(
        chunks: List<String>,
        private val failOnRead: Int?,
        private val onRead: () -> Unit,
    ) : ChunkReader {
        private val remaining = ArrayDeque(chunks)
        var reads = 0
        var closed = false

        override fun next(): SpannedText? {
            check(!closed) { "read after close" }
            reads++
            onRead()
            if (reads == failOnRead) throw IOException("disk gone")
            return remaining.removeFirstOrNull()?.let { chunk -> spannedText { append(chunk) } }
        }

        override fun close() {
            closed = true
        }
    }

    class RecordingDisplay : SourceBodyController.Display {
        val text = StringBuilder()
        var readErrors = 0
        var endsReached = 0

        override fun clear() {
            text.clear()
        }

        override fun append(text: SpannedText) {
            this.text.append(text.bbText)
        }

        override fun showReadError() {
            readErrors++
        }

        override fun onEndReached() {
            endsReached++
        }
    }

    class Fixture(
        val scheduler: TestCoroutineScheduler,
        val chunksByPath: Map<String, List<String>>,
        val failOnRead: Int?,
    ) {
        val dispatcher = StandardTestDispatcher(scheduler)
        val display = RecordingDisplay()
        val opened = mutableListOf<FakeReader>()
        var onRead: () -> Unit = {}
        val controller = SourceBodyController(
            display = display,
            openReader = { content ->
                FakeReader(chunksByPath.getValue(content.path), failOnRead) { onRead() }.also { opened += it }
            },
            ioDispatcher = dispatcher,
        )

        fun newScope() = CoroutineScope(SupervisorJob() + dispatcher)

        fun settle() = scheduler.advanceUntilIdle()
    }

    suspend fun withFixture(
        chunksByPath: Map<String, List<String>> = mapOf("body" to listOf("one", "two")),
        failOnRead: Int? = null,
        block: Fixture.() -> Unit,
    ) {
        val scheduler = checkNotNull(currentCoroutineContext()[TestCoroutineScheduler])
        val fixture = Fixture(scheduler, chunksByPath, failOnRead)
        val scope = fixture.newScope()
        fixture.controller.attach(scope)
        try {
            fixture.block()
        } finally {
            scope.cancel()
        }
    }

    fun source(path: String = "body") = Content.Source(path, BodySyntax.None, prettyPrint = false, charset = null)

    test("shows the first chunk as soon as it starts streaming") {
        withFixture {
            controller.stream(source())
            settle()
            display.text.toString() shouldBe "one"
        }
    }

    test("reads one more chunk per request, then reports the end and closes the reader") {
        withFixture {
            controller.stream(source())
            settle()
            controller.loadMore()
            settle()
            display.text.toString() shouldBe "onetwo"
            opened.single().closed shouldBe false

            controller.loadMore()
            settle()
            display.endsReached shouldBe 1
            opened.single().closed shouldBe true

            controller.loadMore()
            settle()
            opened.single().reads shouldBe 3
        }
    }

    test("collapses requests made while one is still pending") {
        withFixture(chunksByPath = mapOf("body" to listOf("a", "b", "c", "d"))) {
            controller.stream(source())
            repeat(5) { controller.loadMore() }
            settle()
            display.text.toString() shouldBe "a"
        }
    }

    test("replaces the shown body and closes the previous reader when streaming another one") {
        withFixture(chunksByPath = mapOf("first" to listOf("old"), "second" to listOf("new"))) {
            controller.stream(source("first"))
            settle()
            controller.stream(source("second"))
            settle()
            display.text.toString() shouldBe "new"
            opened.first().closed shouldBe true
        }
    }

    test("drops a chunk whose read finishes after the body was replaced") {
        withFixture(chunksByPath = mapOf("first" to listOf("stale"), "second" to listOf("fresh"))) {
            onRead = {
                onRead = {}
                controller.stream(source("second"))
            }
            controller.stream(source("first"))
            settle()
            display.text.toString() shouldBe "fresh"
            opened.first().closed shouldBe true
        }
    }

    test("stops reading and closes the reader when stopped") {
        withFixture {
            controller.stream(source())
            settle()
            controller.stop()
            controller.loadMore()
            settle()
            display.text.toString() shouldBe "one"
            opened.single().closed shouldBe true
            controller.isBound shouldBe false
        }
    }

    test("shows a read error and closes the reader when a read fails") {
        withFixture(failOnRead = 2) {
            controller.stream(source())
            settle()
            controller.loadMore()
            settle()
            display.readErrors shouldBe 1
            opened.single().closed shouldBe true
        }
    }

    test("shows no read error when a read fails because the body was stopped meanwhile") {
        withFixture(failOnRead = 1) {
            onRead = { controller.stop() }
            controller.stream(source())
            settle()
            display.readErrors shouldBe 0
            opened.single().closed shouldBe true
        }
    }

    test("waits to be attached before reading") {
        withFixture {
            controller.detach()
            controller.stream(source())
            settle()
            opened shouldBe emptyList()

            controller.attach(newScope())
            settle()
            display.text.toString() shouldBe "one"
        }
    }

    test("closes the reader when detached and restarts from the beginning when attached again") {
        withFixture {
            controller.stream(source())
            settle()
            controller.detach()
            settle()
            opened.single().closed shouldBe true

            controller.attach(newScope())
            settle()
            display.text.toString() shouldBe "one"
            opened.size shouldBe 2
        }
    }

    test("keeps a fully read body when attached again") {
        withFixture(chunksByPath = mapOf("body" to listOf("all"))) {
            controller.stream(source())
            controller.loadMore()
            settle()
            controller.loadMore()
            settle()
            controller.detach()
            controller.attach(newScope())
            settle()
            display.text.toString() shouldBe "all"
            opened.size shouldBe 1
        }
    }
})
