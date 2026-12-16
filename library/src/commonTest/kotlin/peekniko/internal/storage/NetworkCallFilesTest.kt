package peekniko.internal.storage

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.spec.style.scopes.FunSpecContainerScope
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import peekniko.NetworkCall
import peekniko.NetworkHeader
import peekniko.NetworkMethod
import peekniko.NetworkResponse
import peekniko.internal.io.FileStore
import peekniko.internal.io.MemoryFileStore
import peekniko.internal.io.SystemFileStore
import peekniko.internal.io.hasFileSystem
import kotlin.random.Random
import kotlin.time.Instant

internal class NetworkCallFilesTest : FunSpec(spec@{
    context("in memory") {
        networkCallFilesTests(createStore = ::MemoryFileStore)
    }

    if (!hasFileSystem) return@spec
    context("on disk") {
        val temporary = SystemFileStore(SystemTemporaryDirectory)
        lateinit var rootName: String

        beforeTest {
            rootName = "network-call-files-${Random.nextLong().toULong()}"
        }

        afterTest {
            temporary.delete(rootName)
        }

        networkCallFilesTests(createStore = { SystemFileStore(Path(SystemTemporaryDirectory, rootName)) })
    }
})

private suspend fun FunSpecContainerScope.networkCallFilesTests(createStore: () -> FileStore) {
    lateinit var store: FileStore
    lateinit var files: NetworkCallFiles

    beforeTest {
        store = createStore()
        files = NetworkCallFiles(store)
    }

    context("layout") {
        test("keeps each call in a folder named after the hex of its id") {
            files.write(NetworkCall("../a/b\\c 🎉", sampleRequest()))

            store.list("calls") shouldContainExactly listOf("2e2e2f612f625c6320f09f8e89")
        }

        test("keeps the metadata and each body in a file of its own") {
            files.write(NetworkCall("call", sampleRequest(), sampleResponse()), byteArrayOf(1), byteArrayOf(2, 3))

            store.list(folderOf("call")) shouldContainExactly listOf("metadata", "request.body", "response.body")
            store.read("${folderOf("call")}/response.body").toList() shouldContainExactly listOf<Byte>(2, 3)
        }
    }

    context("metadata") {
        test("is a human-readable properties file") {
            val call = NetworkCall(
                id = "call",
                request = sampleRequest(
                    timestamp = 1_700_000_000_123,
                    port = 8443,
                    endpoint = "/users",
                    queryParams = "page=2",
                    method = NetworkMethod.GET,
                    headers = listOf(NetworkHeader("Accept", "application/json")),
                ),
                response = sampleResponse(
                    code = 200,
                    protocol = "h2",
                    tlsVersion = null,
                    cipherSuite = "TLS_AES_128_GCM_SHA256",
                    timestamp = 1_700_000_000_456,
                    headers = listOf(NetworkHeader("Set-Cookie", "a=1"), NetworkHeader("Set-Cookie", "b=2")),
                ),
            )
            files.write(call, responseBody = byteArrayOf(1, 2))

            store.read("${folderOf("call")}/metadata").decodeToString() shouldBe """
                version=1
                request.scheme=https
                request.host=example.com
                request.port=8443
                request.endpoint=/users
                request.queryParams=page=2
                request.method=GET
                request.timestamp=2023-11-14T22:13:20.123Z
                request.header.Accept=application/json
                response.code=200
                response.protocol=h2
                response.cipherSuite=TLS_AES_128_GCM_SHA256
                response.timestamp=2023-11-14T22:13:20.456Z
                response.bodySize=2
                response.header.Set-Cookie=a=1
                response.header.Set-Cookie=b=2

            """.trimIndent()
        }

        test("round-trips timestamps to the nanosecond") {
            val call = NetworkCall(
                id = "call",
                request = sampleRequest().copy(timestamp = Instant.fromEpochSeconds(1_700_000_000, 123_456_789)),
                response = sampleResponse().copy(timestamp = Instant.fromEpochSeconds(-1, 1)),
            )
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("round-trips headers in order, repeated, and with any name") {
            val headers = listOf(
                NetworkHeader(":authority", "example.com"),
                NetworkHeader("Set-Cookie", "a=1"),
                NetworkHeader("X-Other", ""),
                NetworkHeader("Set-Cookie", "b=2"),
                NetworkHeader("odd name = :#!\\", " value\nwith lines "),
                NetworkHeader("", ""),
            )
            val call = NetworkCall("call", sampleRequest(headers = headers), sampleResponse(headers = headers.reversed()))
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("round-trips every other field") {
            val call = NetworkCall(
                id = "call",
                request = sampleRequest(timestamp = -5, port = 8443, queryParams = "a=1&b=2", method = NetworkMethod.DELETE),
                response = sampleResponse(code = 418, protocol = null, tlsVersion = null, cipherSuite = null),
            )
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("round-trips a call without a response") {
            val call = NetworkCall("call", sampleRequest(port = null))
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("round-trips an error response") {
            val error = NetworkResponse.Error("boom", "at x\nat y", Instant.fromEpochMilliseconds(9))
            val call = NetworkCall("call", sampleRequest(), error)
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("round-trips text outside ASCII") {
            val text = "é ü – 日本語 🎉 \u0000 ߿ ࠀ ￿"
            val call = NetworkCall("call", sampleRequest(endpoint = text, headers = listOf(NetworkHeader(text, text))))
            files.write(call)

            files.readAll().single().call shouldBe call
        }

        test("ignores unknown keys") {
            val call = NetworkCall("call", sampleRequest(), sampleResponse())
            files.write(call)
            store.editMetadata("call") { "future.key=value\n# a comment\n${it}request.future=x\n" }

            files.readAll().single().call shouldBe call
        }

        test("reads a method it doesn't know as UNKNOWN") {
            files.write(NetworkCall("call", sampleRequest()))
            store.editMetadata("call") { it.replace("request.method=POST\n", "request.method=BREW\n") }

            files.readAll().single().call.request.method shouldBe NetworkMethod.UNKNOWN
        }
    }

    context("bodies") {
        test("reads back both bodies, with their sizes") {
            files.write(NetworkCall("call", sampleRequest(), sampleResponse()), byteArrayOf(1, 2), byteArrayOf(3, 4, 5))

            val stored = files.readAll().single()
            val full = files.readBodies(stored)

            listOf(stored.requestBodySize, stored.responseBodySize) shouldBe listOf(2L, 3L)
            full.request.body!!.toList() shouldContainExactly listOf<Byte>(1, 2)
            (full.response as NetworkResponse.Response).body!!.toList() shouldContainExactly listOf<Byte>(3, 4, 5)
        }

        test("keeps an empty body apart from no body") {
            files.write(NetworkCall("call", sampleRequest()), requestBody = ByteArray(0))

            val stored = files.readAll().single()

            stored.requestBodySize shouldBe 0L
            files.readBodies(stored).request.body!!.toList().shouldBeEmpty()
        }

        test("a request body set to null removes its file") {
            val call = NetworkCall("call", sampleRequest())
            files.write(call, requestBody = byteArrayOf(1))
            files.writeRequest(StoredCall(call, requestBodySize = null, responseBodySize = null), body = null)

            store.size("${folderOf("call")}/request.body") shouldBe null
            files.readAll().single().requestBodySize shouldBe null
        }

        test("a response body set to null removes its file") {
            val call = NetworkCall("call", sampleRequest(), sampleResponse())
            files.write(call, responseBody = byteArrayOf(1))
            files.writeResponse(StoredCall(call, requestBodySize = null, responseBodySize = null), body = null)

            store.size("${folderOf("call")}/response.body") shouldBe null
            files.readAll().single().responseBodySize shouldBe null
        }

        test("writing the request again keeps the response and its body") {
            val call = NetworkCall("call", sampleRequest(), sampleResponse())
            files.write(call, responseBody = byteArrayOf(7))
            val updated = StoredCall(call, requestBodySize = 1, responseBodySize = 1)

            files.writeRequest(updated, body = byteArrayOf(9))

            files.readAll().single() shouldBe updated
            (files.readBodies(updated).response as NetworkResponse.Response).body!!.toList() shouldContainExactly
                listOf<Byte>(7)
        }

        test("rejects a body size that doesn't match the body") {
            val call = NetworkCall("call", sampleRequest(), sampleResponse())

            shouldThrow<IllegalArgumentException> { files.writeRequest(StoredCall(call, 2, null), byteArrayOf(1)) }
            shouldThrow<IllegalArgumentException> { files.writeResponse(StoredCall(call, null, null), byteArrayOf(1)) }
        }

        test("ignores a response body file next to an error response") {
            val error = NetworkResponse.Error("failed", "", Instant.fromEpochMilliseconds(1))
            files.write(NetworkCall("call", sampleRequest(), error))
            store.write("${folderOf("call")}/response.body", byteArrayOf(1))

            val stored = files.readAll().single()

            stored.responseBodySize shouldBe null
            files.readBodies(stored).response shouldBe error
        }

        test("reads no body for a call without a body size, even when its file is there") {
            val call = NetworkCall("call", sampleRequest(), sampleResponse())
            files.write(call, byteArrayOf(1), byteArrayOf(2))

            val full = files.readBodies(StoredCall(call, requestBodySize = null, responseBodySize = null))

            full.request.body shouldBe null
            (full.response as NetworkResponse.Response).body shouldBe null
        }

        test("a body file deleted since it was listed reads as no body") {
            files.write(NetworkCall("call", sampleRequest(), sampleResponse()), byteArrayOf(1), byteArrayOf(2))
            val stored = files.readAll().single()
            store.delete("${folderOf("call")}/request.body")
            store.delete("${folderOf("call")}/response.body")

            val full = files.readBodies(stored)

            full.request.body shouldBe null
            (full.response as NetworkResponse.Response).body shouldBe null
        }
    }

    context("ids that are unsafe as file names") {
        listOf("../escape", "a/b", "/absolute", ".hidden", "back\\slash", "日本語 🎉", "a".repeat(100)).forEach { id ->
            test("stores and reads back \"$id\"") {
                files.write(NetworkCall(id, sampleRequest()), requestBody = byteArrayOf(1))

                files.readAll().single().call.id shouldBe id
                store.list("") shouldContainExactly listOf("calls")
            }
        }
    }

    test("rejects an empty id, which has no folder name") {
        shouldThrow<IllegalArgumentException> { files.write(NetworkCall("", sampleRequest())) }
        shouldThrow<IllegalArgumentException> { files.delete("") }
    }

    context("reading every call") {
        test("reads nothing before the first call") {
            files.readAll().shouldBeEmpty()
        }

        test("skips a call it can't read for now, and keeps it") {
            files.write(NetworkCall("call", sampleRequest()))

            NetworkCallFiles(FailingReads(store)).readAll().shouldBeEmpty()

            files.readAll().map { it.call.id } shouldContainExactly listOf("call")
        }
    }

    context("reading every call deletes what it can never read") {
        test("a folder without metadata") {
            store.write("${folderOf("broken")}/request.body", byteArrayOf(1))

            files.readAll().shouldBeEmpty()
            store.list("calls").shouldBeEmpty()
        }

        test("a file where the folder of a call should be") {
            store.write(folderOf("broken"), byteArrayOf(1))

            files.readAll().shouldBeEmpty()
            store.list("calls").shouldBeEmpty()
        }

        test("metadata that isn't UTF-8 text") {
            store.write("${folderOf("broken")}/metadata", byteArrayOf(0, 0, 0, 1, -1))

            files.readAll().shouldBeEmpty()
            store.list("calls").shouldBeEmpty()
        }

        listOf(
            "another format version" to { it: String -> it.replace("version=1\n", "version=2\n") },
            "no version" to { it: String -> it.replace("version=1\n", "") },
            "a version that isn't a number" to { it: String -> it.replace("version=1\n", "version=one\n") },
            "a required key missing" to { it: String -> it.replace("request.host=example.com\n", "") },
            "a response without its timestamp" to { it: String ->
                it.replace("response.timestamp=1970-01-01T00:00:00.011Z\n", "")
            },
            "a timestamp that isn't one" to { it: String ->
                it.replace("request.timestamp=1970-01-01T00:00:00Z\n", "request.timestamp=0\n")
            },
            "a number that isn't one" to { it: String -> it.replace("response.code=201\n", "response.code=x\n") },
            "a line continuation" to { it: String -> "${it}request.host=a\\\n" },
            "both a response and an error" to { it: String ->
                "${it}error.message=m\nerror.stackTrace=s\nerror.timestamp=1970-01-01T00:00:00Z\n"
            },
        ).forEach { (name, edit) ->
            test("metadata with $name") {
                files.write(NetworkCall("call", sampleRequest(), sampleResponse()))
                val before = store.read("${folderOf("call")}/metadata").decodeToString()
                store.editMetadata("call", edit)

                store.read("${folderOf("call")}/metadata").decodeToString() shouldNotBe before
                files.readAll().shouldBeEmpty()
                store.list("calls").shouldBeEmpty()
            }
        }

        listOf("not-a-call", "a", "zz", "6A", "ff").forEach { name ->
            test("a folder named \"$name\", which isn't the name of any id") {
                files.write(NetworkCall("call", sampleRequest()))
                store.write("calls/$name/metadata", store.read("${folderOf("call")}/metadata"))

                files.readAll().map { it.call.id } shouldContainExactly listOf("call")
                store.list("calls") shouldContainExactly listOf("63616c6c")
            }
        }
    }

    context("deleting") {
        test("delete removes the folder of one call") {
            files.write(NetworkCall("gone", sampleRequest()), requestBody = byteArrayOf(1))
            files.write(NetworkCall("kept", sampleRequest()))

            files.delete("gone")

            files.readAll().map { it.call.id } shouldContainExactly listOf("kept")
            store.list("calls") shouldContainExactly listOf(folderOf("kept").substringAfter('/'))
        }

        test("a delete stopped halfway leaves no call behind") {
            files.write(NetworkCall("call", sampleRequest()), requestBody = byteArrayOf(1))

            shouldThrow<IOException> { NetworkCallFiles(FailingFolderDeletes(store)).delete("call") }

            files.readAll().shouldBeEmpty()
        }

        test("deleteAll removes every call") {
            files.write(NetworkCall("one", sampleRequest()), requestBody = byteArrayOf(1))
            files.write(NetworkCall("two", sampleRequest()))

            files.deleteAll()

            files.readAll().shouldBeEmpty()
            store.list("calls").shouldBeEmpty()
        }

        test("deleting what isn't there does nothing") {
            files.delete("missing")
            files.deleteAll()

            files.readAll().shouldBeEmpty()
        }
    }
}

private fun NetworkCallFiles.write(call: NetworkCall, requestBody: ByteArray? = null, responseBody: ByteArray? = null) {
    val stored = StoredCall(call, requestBody?.size?.toLong(), responseBody?.size?.toLong())
    writeRequest(stored, requestBody)
    if (call.response != null) writeResponse(stored, responseBody)
}

private fun folderOf(id: String): String = "calls/${id.encodeToByteArray().toHexString()}"

private fun FileStore.editMetadata(id: String, edit: (String) -> String) {
    val path = "${folderOf(id)}/metadata"
    write(path, edit(read(path).decodeToString()).encodeToByteArray())
}

private class FailingReads(store: FileStore) : FileStore by store {
    override fun read(path: String): ByteArray = throw IOException("Too many open files")
}

private class FailingFolderDeletes(private val store: FileStore) : FileStore by store {
    override fun delete(path: String) {
        if (path.count { it == '/' } < 2) throw IOException("Killed")
        store.delete(path)
    }
}
