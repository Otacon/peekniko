package peekniko.internal.io

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

internal class MemoryFileStoreTest : FunSpec({
    fileStoreTests(createStore = ::MemoryFileStore)

    context("lock") {
        test("can be taken again by the thread that holds it") {
            val store = MemoryFileStore()

            store.withLock { store.withLock { store.withLock { 42 } } } shouldBe 42
        }
    }

    test("has no absolute path because it is not backed by a file system") {
        MemoryFileStore().absolutePath("calls/x/request.body") shouldBe null
    }
})
