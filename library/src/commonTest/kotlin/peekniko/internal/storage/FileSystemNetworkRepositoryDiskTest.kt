package peekniko.internal.storage

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import peekniko.NetworkResponse
import peekniko.internal.io.SystemFileStore
import peekniko.internal.io.hasFileSystem
import kotlin.random.Random

internal class FileSystemNetworkRepositoryDiskTest : FunSpec(spec@{
    if (!hasFileSystem) return@spec
    lateinit var root: Path

    beforeTest {
        root = Path(SystemTemporaryDirectory, "file-system-repository-${Random.nextLong().toULong()}")
    }

    afterTest {
        root.deleteTree()
    }

    test("reloads what it stored") {
        SystemFileStore(root).repository().apply {
            insert("call", sampleRequest(body = "request".encodeToByteArray())).await()
            insert("call", sampleResponse(body = "response".encodeToByteArray())).await()
        }

        val call = SystemFileStore(root).repository().getById("call")!!

        call.request.body!!.decodeToString() shouldBe "request"
        (call.response as NetworkResponse.Response).body!!.decodeToString() shouldBe "response"
    }

    test("body file paths locate the stored request and response body files") {
        val repository = SystemFileStore(root).repository()
        repository.insert("call", sampleRequest(body = "request".encodeToByteArray())).await()
        repository.insert("call", sampleResponse(body = "response".encodeToByteArray())).await()

        val requestPath = repository.requestBodyFilePath("call")!!
        val responsePath = repository.responseBodyFilePath("call")!!

        requestPath shouldNotBe responsePath
        SystemFileSystem.metadataOrNull(Path(requestPath))?.size shouldBe "request".length.toLong()
        SystemFileSystem.metadataOrNull(Path(responsePath))?.size shouldBe "response".length.toLong()
    }

    test("has no body file path for an unknown call") {
        SystemFileStore(root).repository().requestBodyFilePath("ghost") shouldBe null
    }

    test("has no body file path for a missing or empty body") {
        val repository = SystemFileStore(root).repository()
        repository.insert("call", sampleRequest(body = ByteArray(0))).await()
        repository.insert("call", sampleResponse(body = null)).await()

        repository.requestBodyFilePath("call") shouldBe null
        repository.responseBodyFilePath("call") shouldBe null
    }
})

private fun Path.deleteTree() {
    if (SystemFileSystem.metadataOrNull(this)?.isDirectory == true) SystemFileSystem.list(this).forEach { it.deleteTree() }
    SystemFileSystem.delete(this, mustExist = false)
}
