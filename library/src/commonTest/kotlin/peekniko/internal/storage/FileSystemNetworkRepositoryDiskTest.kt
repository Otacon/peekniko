package peekniko.internal.storage

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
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
})

private fun Path.deleteTree() {
    if (SystemFileSystem.metadataOrNull(this)?.isDirectory == true) SystemFileSystem.list(this).forEach { it.deleteTree() }
    SystemFileSystem.delete(this, mustExist = false)
}
