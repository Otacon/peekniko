package peekniko.internal.io

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.FileNotFoundException
import kotlinx.io.readByteArray

internal fun FunSpec.fileStoreTests(createStore: () -> FileStore) {
    lateinit var store: FileStore

    beforeTest {
        store = createStore()
    }

    context("write and read") {
        test("reads back the whole file") {
            store.write("file", byteArrayOf(1, 2, 3))

            store.read("file").toList() shouldContainExactly listOf<Byte>(1, 2, 3)
        }

        test("writes and reads an empty file") {
            store.write("empty", ByteArray(0))

            store.read("empty").toList().shouldBeEmpty()
        }

        test("accepts names with dots and dashes inside") {
            store.write("x/request.body", byteArrayOf(1))
            store.write("x/a.b-c", byteArrayOf(2))

            store.list("x") shouldContainExactly listOf("a.b-c", "request.body")
            store.read("x/request.body").toList() shouldContainExactly listOf(1)
        }

        test("fails to read a missing file") {
            shouldThrow<FileNotFoundException> { store.read("missing") }
        }

        test("fails to read a folder") {
            store.write("folder/file", byteArrayOf(1))

            shouldThrow<IOException> { store.read("folder") }
        }

        test("creates parent folders") {
            store.write("a/b/c/file", byteArrayOf(7))

            store.read("a/b/c/file").toList() shouldContainExactly listOf(7)
        }

        test("replaces a previous file") {
            store.write("file", byteArrayOf(1, 2, 3))
            store.write("file", byteArrayOf(9))

            store.read("file").toList() shouldContainExactly listOf(9)
        }

        test("keeps its own copy of the written bytes") {
            val bytes = byteArrayOf(1, 2, 3)
            store.write("file", bytes)
            bytes[0] = 9
            store.read("file")[1] = 9

            store.read("file").toList() shouldContainExactly listOf(1, 2, 3)
        }

        test("fails to write under a file, and keeps the file") {
            store.write("a", byteArrayOf(1))

            shouldThrow<IOException> { store.write("a/b", byteArrayOf(2)) }

            store.read("a").toList() shouldContainExactly listOf(1)
        }

        test("fails to write over a folder, and keeps the folder") {
            store.write("a/b", byteArrayOf(1))

            shouldThrow<IOException> { store.write("a", byteArrayOf(2)) }

            store.list("a") shouldContainExactly listOf("b")
            store.size("a") shouldBe null
        }
    }

    context("source") {
        test("streams the whole file") {
            store.write("folder/file", byteArrayOf(1, 2, 3))

            store.source("folder/file").buffered().use { it.readByteArray() }.toList() shouldContainExactly
                listOf(1, 2, 3)
        }

        test("keeps streaming what it opened when the file is then replaced") {
            store.write("file", byteArrayOf(1, 2, 3))
            val source = store.source("file").buffered()
            store.write("file", byteArrayOf(9))

            source.use { it.readByteArray() }.toList() shouldContainExactly listOf(1, 2, 3)
        }

        test("fails for a missing file") {
            shouldThrow<FileNotFoundException> { store.source("missing").buffered().use { it.readByteArray() } }
        }

        test("rejects an invalid path") {
            shouldThrow<IllegalArgumentException> { store.source("../escape") }
        }
    }

    context("size") {
        test("is the number of bytes in the file") {
            store.write("file", ByteArray(42))

            store.size("file") shouldBe 42L
        }

        test("is null for a missing file") {
            store.size("missing") shouldBe null
        }

        test("is null for a folder") {
            store.write("folder/file", byteArrayOf(1))

            store.size("folder") shouldBe null
        }
    }

    context("list") {
        test("lists the root") {
            store.write("b", byteArrayOf(1))
            store.write("a/file", byteArrayOf(1))

            store.list("") shouldContainExactly listOf("a", "b")
        }

        test("lists a nested folder, without the entries of its subfolders") {
            store.write("a/b/one", byteArrayOf(1))
            store.write("a/b/two", byteArrayOf(1))
            store.write("a/b/c/three", byteArrayOf(1))

            store.list("a/b") shouldContainExactly listOf("c", "one", "two")
        }

        test("is empty for a missing folder") {
            store.list("missing").shouldBeEmpty()
        }

        test("is empty for an empty root") {
            store.list("").shouldBeEmpty()
        }

        test("is empty for a file") {
            store.write("file", byteArrayOf(1))

            store.list("file").shouldBeEmpty()
        }
    }

    context("delete") {
        test("deletes a file") {
            store.write("file", byteArrayOf(1))
            store.delete("file")

            store.size("file") shouldBe null
        }

        test("deletes a folder recursively") {
            store.write("a/b/one", byteArrayOf(1))
            store.write("a/two", byteArrayOf(1))
            store.write("kept", byteArrayOf(1))

            store.delete("a")

            store.list("") shouldContainExactly listOf("kept")
        }

        test("leaves a sibling that shares the name as a prefix") {
            store.write("call/file", byteArrayOf(1))
            store.write("call-2/file", byteArrayOf(1))

            store.delete("call")

            store.list("") shouldContainExactly listOf("call-2")
        }

        test("does nothing for a missing path") {
            store.write("kept", byteArrayOf(1))

            store.delete("missing")

            store.list("") shouldContainExactly listOf("kept")
        }
    }

    context("rejected paths") {
        listOf("", "/absolute", "a//b", "a/", "..", "../escape", "a/../b", ".", "a/.hidden", "a\\b").forEach { path ->
            test("rejects \"$path\"") {
                shouldThrow<IllegalArgumentException> { store.write(path, byteArrayOf(1)) }
                shouldThrow<IllegalArgumentException> { store.read(path) }
                shouldThrow<IllegalArgumentException> { store.size(path) }
                shouldThrow<IllegalArgumentException> { store.delete(path) }
                if (path.isNotEmpty()) shouldThrow<IllegalArgumentException> { store.list(path) }
            }
        }
    }

    context("lock") {
        test("runs the block, returns its result, and is released after it") {
            store.withLock { "result" } shouldBe "result"
            store.withLock { "again" } shouldBe "again"
        }

        test("is released after the block, even when it fails") {
            shouldThrow<IllegalStateException> { store.withLock { error("failed") } }

            store.withLock { "again" } shouldBe "again"
        }

        test("hides its lock file from list") {
            store.withLock { store.write("file", byteArrayOf(1)) }

            store.list("") shouldContainExactly listOf("file")
        }
    }
}

