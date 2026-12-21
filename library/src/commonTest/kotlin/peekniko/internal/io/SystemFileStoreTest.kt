package peekniko.internal.io

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random

// False in a browser, where kotlinx-io has no file system to reach.
internal val hasFileSystem: Boolean = runCatching { SystemFileSystem.metadataOrNull(SystemTemporaryDirectory) }.isSuccess

internal class SystemFileStoreTest : FunSpec(spec@{
    if (!hasFileSystem) return@spec
    lateinit var root: Path

    beforeTest {
        root = Path(SystemTemporaryDirectory, "system-file-store-${Random.nextLong().toULong()}")
    }

    afterTest {
        root.deleteRecursively()
    }

    fileStoreTests(createStore = { SystemFileStore(root) })

    context("folders") {
        test("creates the root and the missing folders above it on the first write") {
            val nested = Path(root, "one", "two")

            SystemFileStore(nested).write("a/b", byteArrayOf(1))

            SystemFileSystem.metadataOrNull(Path(nested, "a"))?.isDirectory shouldBe true
        }
    }

    context("temporary files") {
        test("are not left behind after writes") {
            val store = SystemFileStore(root)
            store.write("folder/file", byteArrayOf(1, 2, 3))
            store.write("folder/file", byteArrayOf(4))
            store.write("folder/other", byteArrayOf(5))
            store.write("top", byteArrayOf(6))

            root.rawEntries() shouldContainExactly listOf("folder", "top")
            Path(root, "folder").rawEntries() shouldContainExactly listOf("file", "other")
        }

        test("are removed when a write fails") {
            val store = SystemFileStore(root)
            store.write("a/b", byteArrayOf(1))

            shouldThrow<IOException> { store.write("a", byteArrayOf(2)) }

            root.rawEntries() shouldContainExactly listOf("a")
        }
    }

    context("hidden entries") {
        test("are left out of a nested list") {
            val store = SystemFileStore(root)
            store.write("calls/visible", byteArrayOf(1))
            Path(root, "calls", ".left.tmp").writeRaw()

            store.list("calls") shouldContainExactly listOf("visible")
        }

        test("are deleted with their folder") {
            val store = SystemFileStore(root)
            store.write("calls/visible", byteArrayOf(1))
            Path(root, "calls", ".left.tmp").writeRaw()

            store.delete("calls")

            SystemFileSystem.exists(Path(root, "calls")) shouldBe false
        }
    }

    context("absolutePath") {
        test("returns a real filesystem path that points at the stored file") {
            val store = SystemFileStore(root)
            store.write("folder/file", "hello".encodeToByteArray())

            val path = store.absolutePath("folder/file")

            SystemFileSystem.source(Path(path)).buffered().use { it.readByteArray() }.decodeToString() shouldBe "hello"
        }

        test("joins the path under the root and does not require the file to exist") {
            SystemFileStore(root).absolutePath("calls/x/request.body") shouldBe
                Path(root, "calls/x/request.body").toString()
        }

        test("rejects an invalid path") {
            shouldThrow<IllegalArgumentException> { SystemFileStore(root).absolutePath("../escape") }
        }
    }
})

/** The names in this folder as the platform sees them, hidden entries included. */
private fun Path.rawEntries(): List<String> = SystemFileSystem.list(this).map { it.name }.sorted()

/** Writes a file here behind the store's back, as a crash or another tool could leave it. */
private fun Path.writeRaw() {
    SystemFileSystem.sink(this).buffered().use { it.write(byteArrayOf(1)) }
}
