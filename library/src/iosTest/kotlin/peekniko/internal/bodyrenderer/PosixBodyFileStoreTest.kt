package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import kotlinx.cinterop.ExperimentalForeignApi
import io.kotest.matchers.shouldBe
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import kotlin.random.Random

@OptIn(ExperimentalForeignApi::class)
internal class PosixBodyFileStoreTest : FunSpec({
    lateinit var directory: String

    beforeTest {
        directory = NSTemporaryDirectory() + "body-file-store-" + Random.nextLong().toULong()
    }

    afterTest {
        NSFileManager.defaultManager.removeItemAtPath(directory, null)
    }

    fun files(): List<String> =
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(directory, null).orEmpty().map { it as String }

    test("reads back part of what it wrote") {
        val store = PosixBodyFileStore(directory)
        store.write("body", byteArrayOf(1, 2, 3, 4, 5))

        store.size("body") shouldBe 5
        store.read("body", 1, 3).toList() shouldBe listOf<Byte>(2, 3, 4)
    }

    test("replaces a file, leaving no temporary files behind") {
        val store = PosixBodyFileStore(directory)
        store.write("body", byteArrayOf(1, 2, 3))
        store.write("body", byteArrayOf(9))

        store.read("body", 0, 1).toList() shouldBe listOf<Byte>(9)
        files() shouldBe listOf("body")
    }

    test("deletes the files starting with a prefix") {
        val store = PosixBodyFileStore(directory)
        store.write("call-request-plain", byteArrayOf(1))
        store.write("call-response-plain", byteArrayOf(2))

        store.delete("call-request-")

        files() shouldBe listOf("call-response-plain")
    }
})
