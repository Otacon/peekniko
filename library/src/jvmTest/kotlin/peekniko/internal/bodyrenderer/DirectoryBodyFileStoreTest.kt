package peekniko.internal.bodyrenderer

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files

internal class DirectoryBodyFileStoreTest : FunSpec({
    lateinit var directory: File

    beforeTest {
        directory = Files.createTempDirectory("body-file-store").toFile()
    }

    afterTest {
        directory.deleteRecursively()
    }

    test("reads back part of what it wrote") {
        val store = DirectoryBodyFileStore(directory)
        store.write("body", byteArrayOf(1, 2, 3, 4, 5))

        store.size("body") shouldBe 5
        store.read("body", 1, 3).toList() shouldBe listOf<Byte>(2, 3, 4)
    }

    test("replaces a file, leaving no temporary files behind") {
        val store = DirectoryBodyFileStore(directory)
        store.write("body", byteArrayOf(1, 2, 3))
        store.write("body", byteArrayOf(9))

        store.read("body", 0, 1).toList() shouldBe listOf<Byte>(9)
        directory.list()!!.toList() shouldBe listOf("body")
    }

    test("deletes the files starting with a prefix") {
        val store = DirectoryBodyFileStore(directory)
        store.write("call-request-plain", byteArrayOf(1))
        store.write("call-response-plain", byteArrayOf(2))

        store.delete("call-request-")

        directory.list()!!.toList() shouldBe listOf("call-response-plain")
    }
})
