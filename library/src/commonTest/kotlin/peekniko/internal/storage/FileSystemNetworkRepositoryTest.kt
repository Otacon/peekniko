package peekniko.internal.storage

import app.cash.turbine.test
import app.cash.turbine.turbineScope
import peekniko.NetworkCall
import peekniko.NetworkCallSummary
import peekniko.NetworkHeader
import peekniko.NetworkMethod
import peekniko.NetworkResponse
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.io.IOException
import peekniko.internal.io.FakeFileStore
import peekniko.internal.io.FileStore
import peekniko.internal.io.MemoryFileStore
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
internal class FileSystemNetworkRepositoryTest : FunSpec({
    lateinit var store: MemoryFileStore
    lateinit var repository: FileSystemNetworkRepository

    beforeTest {
        store = MemoryFileStore()
        repository = store.repository()
    }

    context("request insertion") {
        context("stored request fields") {
            beforeTest {
                repository.insert(
                    "request-fields",
                    sampleRequest(
                        timestamp = 123,
                        host = "api.example.com",
                        port = 8443,
                        endpoint = "/v2/items",
                        queryParams = "page=2&sort=name",
                        method = NetworkMethod.PATCH,
                        body = "request body".encodeToByteArray(),
                        headers = listOf(NetworkHeader("X-Request", "one"), NetworkHeader("X-Request", "two")),
                    ),
                ).await()
            }

            test("persists request scheme") {
                repository.getById("request-fields")!!.request.scheme shouldBe "https"
            }

            test("persists request host") {
                repository.getById("request-fields")!!.request.host shouldBe "api.example.com"
            }

            test("persists a non-default request port") {
                repository.getById("request-fields")!!.request.port shouldBe 8443
            }

            test("persists request endpoint") {
                repository.getById("request-fields")!!.request.endpoint shouldBe "/v2/items"
            }

            test("persists request query parameters") {
                repository.getById("request-fields")!!.request.queryParams shouldBe "page=2&sort=name"
            }

            test("persists request method") {
                repository.getById("request-fields")!!.request.method shouldBe NetworkMethod.PATCH
            }

            test("persists request body") {
                repository.getById("request-fields")!!.request.body?.decodeToString() shouldBe "request body"
            }

            test("persists repeated request headers in order") {
                repository.getById("request-fields")!!.request.headers shouldContainExactly
                        listOf(NetworkHeader("X-Request", "one"), NetworkHeader("X-Request", "two"))
            }

            test("persists request timestamp") {
                repository.getById("request-fields")!!.request.timestamp shouldBe Instant.fromEpochMilliseconds(123)
            }
        }

        test("copies the request body on insertion and retrieval") {
            val body = byteArrayOf(1, 2, 3)
            repository.insert("request-copy", sampleRequest(body = body)).await()
            body[0] = 9

            val firstRead = repository.getById("request-copy")!!.request.body!!
            firstRead[1] = 8
            repository.getById("request-copy")!!.request.body!!.toList() shouldContainExactly listOf(1, 2, 3)
        }

        test("replaces an existing request instead of adding a second call") {
            repository.insert("replace-request", sampleRequest(timestamp = 1)).await()
            repository.insert("replace-request", sampleRequest(timestamp = 2, endpoint = "/updated")).await()

            repository.getAll().size shouldBe 1
        }

        test("moves a call when its request is inserted again with a new timestamp") {
            repository.insert("a", sampleRequest(timestamp = 1)).await()
            repository.insert("b", sampleRequest(timestamp = 2)).await()

            repository.insert("a", sampleRequest(timestamp = 3)).await()

            repository.getAll().map(NetworkCall::id) shouldContainExactly listOf("a", "b")
        }

        test("copies the request headers on insertion") {
            val headers = mutableListOf(NetworkHeader("X-One", "1"))
            repository.insert("headers", sampleRequest(headers = headers)).await()
            headers += NetworkHeader("X-Two", "2")

            repository.getById("headers")!!.request.headers shouldContainExactly listOf(NetworkHeader("X-One", "1"))
        }

        test("replaces request endpoint for an existing ID") {
            repository.insert("replace-request", sampleRequest(timestamp = 1)).await()
            repository.insert("replace-request", sampleRequest(timestamp = 2, endpoint = "/updated")).await()

            repository.getById("replace-request")!!.request.endpoint shouldBe "/updated"
        }

        test("replaces request timestamp for an existing ID") {
            repository.insert("replace-request", sampleRequest(timestamp = 1)).await()
            repository.insert("replace-request", sampleRequest(timestamp = 2)).await()

            repository.getById("replace-request")!!.request.timestamp shouldBe Instant.fromEpochMilliseconds(2)
        }

        test("request updates preserve an existing response and its body") {
            repository.insert("preserve-response", sampleRequest()).await()
            repository.insert("preserve-response", sampleResponse(code = 204, body = byteArrayOf(7))).await()
            repository.insert("preserve-response", sampleRequest(endpoint = "/changed")).await()

            val response = repository.getById("preserve-response")!!.response as NetworkResponse.Response
            response.code shouldBe 204
            response.body!!.toList() shouldContainExactly listOf<Byte>(7)
            repository.observeCallSummaries().first().single().responseBodySize shouldBe 1L
        }
    }

    context("response insertion") {
        context("stored response fields") {
            beforeTest {
                repository.insert("response-fields", sampleRequest()).await()
                repository.insert(
                    "response-fields",
                    sampleResponse(
                        body = "response body".encodeToByteArray(),
                        headers = listOf(NetworkHeader("X-Result", "first"), NetworkHeader("X-Result", "second")),
                        code = 202,
                        timestamp = 456,
                    ),
                ).await()
            }

            test("persists response status code") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).code shouldBe 202
            }

            test("persists response body") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response)
                    .body?.decodeToString() shouldBe "response body"
            }

            test("persists repeated response headers in order") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).headers shouldContainExactly
                        listOf(NetworkHeader("X-Result", "first"), NetworkHeader("X-Result", "second"))
            }

            test("persists response timestamp") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).timestamp shouldBe
                        Instant.fromEpochMilliseconds(456)
            }

            test("persists response protocol") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).protocol shouldBe "h2"
            }

            test("persists response TLS version") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).tlsVersion shouldBe
                        "TLSv1.3"
            }

            test("persists response cipher suite") {
                (repository.getById("response-fields")!!.response as NetworkResponse.Response).cipherSuite shouldBe
                        "TLS_AES_128_GCM_SHA256"
            }
        }

        test("persists missing connection details as null") {
            repository.insert("plain-http", sampleRequest()).await()
            repository.insert(
                "plain-http",
                sampleResponse(protocol = null, tlsVersion = null, cipherSuite = null),
            ).await()

            val response = repository.getById("plain-http")!!.response as NetworkResponse.Response
            listOf(response.protocol, response.tlsVersion, response.cipherSuite) shouldBe listOf(null, null, null)
        }

        test("copies the response body on insertion and retrieval") {
            repository.insert("response-copy", sampleRequest()).await()
            val body = byteArrayOf(4, 5, 6)
            repository.insert("response-copy", sampleResponse(body = body)).await()
            body[0] = 0

            val firstRead = (repository.getById("response-copy")!!.response as NetworkResponse.Response).body!!
            firstRead[1] = 0
            (repository.getById("response-copy")!!.response as NetworkResponse.Response).body!!.toList() shouldContainExactly
                    listOf(4, 5, 6)
        }

        test("rejects a response without a matching request") {
            repository.insert("orphan-response", sampleResponse()).await() shouldBe false
        }

        test("does not create a call when response has no matching request") {
            repository.insert("orphan-response", sampleResponse()).await()
            repository.getById("orphan-response") shouldBe null
        }

        test("leaves the call list empty when response has no matching request") {
            repository.insert("orphan-response", sampleResponse()).await()
            repository.getAll() shouldBe emptyList()
        }

        test("accepts a response update for an existing request") {
            repository.insert("response-update", sampleRequest()).await()

            repository.insert("response-update", sampleResponse(code = 202)).await() shouldBe true
        }

        test("response update does not add another call") {
            repository.insert("response-update", sampleRequest()).await()
            repository.insert("response-update", sampleResponse(code = 202)).await()

            repository.getAll().size shouldBe 1
        }

        test("stores the response on the existing call") {
            repository.insert("response-update", sampleRequest()).await()
            repository.insert("response-update", sampleResponse(code = 202)).await()

            (repository.getById("response-update")!!.response as NetworkResponse.Response).code shouldBe 202
        }
    }

    context("error insertion") {
        context("stored error fields") {
            beforeTest {
                repository.insert("error-fields", sampleRequest()).await()
                repository.insert(
                    "error-fields",
                    NetworkResponse.Error(
                        "connection failed",
                        "trace line 1\ntrace line 2",
                        Instant.fromEpochMilliseconds(789),
                    ),
                ).await()
            }

            test("round-trips the exception message") {
                (repository.getById("error-fields")!!.response as NetworkResponse.Error).exceptionMessage shouldBe
                        "connection failed"
            }

            test("round-trips the stack trace") {
                (repository.getById("error-fields")!!.response as NetworkResponse.Error).stackTrace shouldBe
                        "trace line 1\ntrace line 2"
            }

            test("round-trips the error timestamp") {
                (repository.getById("error-fields")!!.response as NetworkResponse.Error).timestamp shouldBe
                        Instant.fromEpochMilliseconds(789)
            }
        }

        test("rejects an error response without a matching request") {
            val error = NetworkResponse.Error("offline", "trace", Instant.fromEpochMilliseconds(5))

            repository.insert("missing-error-call", error).await() shouldBe false
        }

        test("does not create a call for an error without a matching request") {
            val error = NetworkResponse.Error("offline", "trace", Instant.fromEpochMilliseconds(5))
            repository.insert("missing-error-call", error).await()
            repository.getById("missing-error-call") shouldBe null
        }

        test("replaces an existing response with an error") {
            repository.insert("replace-response", sampleRequest()).await()
            repository.insert("replace-response", sampleResponse()).await()
            val error = NetworkResponse.Error("failed", "stack", Instant.fromEpochMilliseconds(10))
            repository.insert("replace-response", error).await()

            repository.getById("replace-response")!!.response shouldBe error
        }
    }

    context("lookup and ordering") {
        test("returns null for an unknown ID") {
            repository.getById("absent") shouldBe null
        }

        test("returns a call for a known ID") {
            repository.insert("known", sampleRequest()).await()

            repository.getById("known")!!.id shouldBe "known"
        }

        test("returns all calls in descending request timestamp order") {
            listOf(30L, 10L, 20L).forEach { timestamp ->
                repository.insert(timestamp.toString(), sampleRequest(timestamp = timestamp)).await()
            }

            repository.getAll().map(NetworkCall::id) shouldContainExactly listOf("30", "20", "10")
        }

        test("limits observed calls to the newest request timestamps") {
            listOf(10L, 30L, 20L).forEach { timestamp ->
                repository.insert(timestamp.toString(), sampleRequest(timestamp = timestamp)).await()
            }

            repository.observeCallUpdates(2).first().map(NetworkCall::id) shouldContainExactly listOf("30", "20")
        }

        test("rejects a non-positive observation limit") {
            shouldThrow<IllegalArgumentException> { repository.observeCallUpdates(0) }
        }

        test("rejects a negative observation limit") {
            shouldThrow<IllegalArgumentException> { repository.observeCallUpdates(-1) }
        }
    }

    context("capacity") {
        suspend fun insertCalls(timestamps: Iterable<Long>) {
            for (timestamp in timestamps) repository.insert("$timestamp", sampleRequest(timestamp = timestamp)).await()
        }

        fun storeCalls(timestamps: Iterable<Long>) {
            val files = NetworkCallFiles(store)
            for (timestamp in timestamps) {
                files.writeRequest(
                    StoredCall(NetworkCall("$timestamp", sampleRequest(timestamp = timestamp)), null, null),
                    body = null,
                )
            }
        }

        test("rejects a non-positive call limit") {
            shouldThrow<IllegalArgumentException> { FileSystemNetworkRepository(NetworkCallFiles(store), maxCalls = 0) }
        }

        context("without a call limit, as on disk") {
            test("keeps every call") {
                insertCalls(1L..MAX_IN_MEMORY_CALLS + 50)

                repository.getAll().size shouldBe MAX_IN_MEMORY_CALLS + 50
                store.list("calls").size shouldBe MAX_IN_MEMORY_CALLS + 50
            }

            test("loads every stored call") {
                storeCalls(1L..MAX_IN_MEMORY_CALLS + 50)

                repository.getAll().size shouldBe MAX_IN_MEMORY_CALLS + 50
            }
        }

        context("with the in-memory call limit") {
            beforeTest {
                repository = FileSystemNetworkRepository(
                    NetworkCallFiles(store),
                    dispatcher = UnconfinedTestDispatcher(),
                    maxCalls = MAX_IN_MEMORY_CALLS,
                )
            }

            test("keeps up to $MAX_IN_MEMORY_CALLS calls") {
                insertCalls(1L..MAX_IN_MEMORY_CALLS)

                repository.getAll().size shouldBe MAX_IN_MEMORY_CALLS
            }

            test("keeps only the newest $MAX_IN_MEMORY_CALLS calls") {
                insertCalls(1L..MAX_IN_MEMORY_CALLS + 5)

                repository.getAll().map(NetworkCall::id) shouldContainExactly
                    (MAX_IN_MEMORY_CALLS + 5L downTo 6L).map(Long::toString)
            }

            test("evicts the call with the oldest request, not the first inserted") {
                insertCalls((2L..MAX_IN_MEMORY_CALLS + 1) + 1L + (MAX_IN_MEMORY_CALLS + 2L))

                repository.getById("1") shouldBe null
                repository.getById("2") shouldBe null
                repository.getById("3")!!.id shouldBe "3"
            }

            test("drops a new call older than every kept call, and rejects its response") {
                insertCalls(2L..MAX_IN_MEMORY_CALLS + 1)

                repository.insert("1", sampleRequest(timestamp = 1)).await()

                repository.getById("1") shouldBe null
                repository.insert("1", sampleResponse()).await() shouldBe false
            }

            test("updating a kept call doesn't evict anything") {
                insertCalls(1L..MAX_IN_MEMORY_CALLS)

                repository.insert("1", sampleResponse(code = 204)).await() shouldBe true

                repository.getAll().size shouldBe MAX_IN_MEMORY_CALLS
                (repository.getById("1")!!.response as NetworkResponse.Response).code shouldBe 204
            }

            test("deletes the files of evicted calls") {
                repository.insert("1", sampleRequest(timestamp = 1, body = byteArrayOf(1))).await()
                repository.insert("1", sampleResponse(body = byteArrayOf(2))).await()
                insertCalls(2L..MAX_IN_MEMORY_CALLS + 1)

                NetworkCallFiles(store).readAll().map { it.call.id } shouldContainExactlyInAnyOrder
                    (2L..MAX_IN_MEMORY_CALLS + 1).map(Long::toString)
                store.list("calls").size shouldBe MAX_IN_MEMORY_CALLS
            }

            test("observers see the evicted call go") {
                insertCalls(1L..MAX_IN_MEMORY_CALLS)

                repository.observeCallSummaries().test {
                    awaitItem().last().id shouldBe "1"
                    repository.insert("${MAX_IN_MEMORY_CALLS + 1}", sampleRequest(timestamp = MAX_IN_MEMORY_CALLS + 1L)).await()
                    val summaries = awaitItem()
                    summaries.size shouldBe MAX_IN_MEMORY_CALLS
                    summaries.first().id shouldBe "${MAX_IN_MEMORY_CALLS + 1}"
                    summaries.last().id shouldBe "2"
                    cancelAndIgnoreRemainingEvents()
                }
            }

            test("loading more than $MAX_IN_MEMORY_CALLS stored calls keeps the newest, and deletes the rest") {
                storeCalls(1L..MAX_IN_MEMORY_CALLS + 3)

                repository.getAll().map(NetworkCall::id) shouldContainExactly
                    (MAX_IN_MEMORY_CALLS + 3L downTo 4L).map(Long::toString)
                NetworkCallFiles(store).readAll().size shouldBe MAX_IN_MEMORY_CALLS
            }
        }
    }

    context("observation") {
        test("networkCalls emits an initial empty snapshot") {
            repository.networkCalls.test {
                awaitItem() shouldBe emptyList()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("networkCalls emits inserted requests") {
            repository.networkCalls.test {
                awaitItem()
                repository.insert("observed", sampleRequest()).await()
                awaitItem().map(NetworkCall::id) shouldContainExactly listOf("observed")
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("networkCalls emits inserted responses") {
            repository.insert("observed", sampleRequest()).await()
            repository.networkCalls.test {
                awaitItem()
                repository.insert("observed", sampleResponse(code = 201)).await()
                (awaitItem().single().response as NetworkResponse.Response).code shouldBe 201
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeById emits the current call") {
            repository.insert("observed-id", sampleRequest()).await()
            repository.observeById("observed-id").test {
                awaitItem()!!.request.endpoint shouldBe "/0"
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeById emits updated request contents") {
            repository.insert("observed-id", sampleRequest()).await()
            repository.observeById("observed-id").test {
                awaitItem()
                repository.insert("observed-id", sampleRequest(endpoint = "/changed")).await()
                awaitItem()!!.request.endpoint shouldBe "/changed"
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeById emits null for an unknown ID") {
            repository.observeById("not-found").test {
                awaitItem() shouldBe null
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeMetadata emits the call with its bodies left unloaded") {
            repository.insert(
                "meta-id",
                sampleRequest(endpoint = "/items", body = "request body".encodeToByteArray()),
            ).await()
            repository.insert("meta-id", sampleResponse(code = 200, body = "response body".encodeToByteArray())).await()
            repository.observeMetadata("meta-id").test {
                val call = awaitItem()!!
                call.request.endpoint shouldBe "/items"
                call.request.body shouldBe null
                val response = call.response as NetworkResponse.Response
                response.code shouldBe 200
                response.body shouldBe null
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeMetadata emits null for an unknown ID") {
            repository.observeMetadata("not-found").test {
                awaitItem() shouldBe null
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeMetadata emits updated metadata when the call changes") {
            repository.insert("meta-id", sampleRequest(endpoint = "/first")).await()
            repository.observeMetadata("meta-id").test {
                awaitItem()!!.request.endpoint shouldBe "/first"
                repository.insert("meta-id", sampleRequest(endpoint = "/second")).await()
                awaitItem()!!.request.endpoint shouldBe "/second"
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeMetadata leaves the body unloaded where observeById loads it") {
            repository.insert("both-id", sampleRequest(body = "the body".encodeToByteArray())).await()
            repository.observeById("both-id").first()!!.request.body!!.decodeToString() shouldBe "the body"
            repository.observeMetadata("both-id").first()!!.request.body shouldBe null
        }

        test("body file paths open the bodies from the store, even when it is not disk-backed") {
            repository.insert("no-disk", sampleRequest(body = byteArrayOf(1))).await()
            repository.insert("no-disk", sampleResponse(body = byteArrayOf(2, 3))).await()
            store.read(repository.requestBodyFilePath("no-disk")!!).toList() shouldBe listOf<Byte>(1)
            store.read(repository.responseBodyFilePath("no-disk")!!).toList() shouldBe listOf<Byte>(2, 3)
        }

        test("observeCallSummaries emits a pending call without a response") {
            repository.insert(
                "pending",
                sampleRequest(
                    timestamp = 100,
                    endpoint = "/items",
                    queryParams = "page=2",
                    method = NetworkMethod.PUT,
                    body = byteArrayOf(1, 2, 3),
                ),
            ).await()
            repository.observeCallSummaries().test {
                awaitItem() shouldContainExactly listOf(
                    NetworkCallSummary(
                        id = "pending",
                        method = NetworkMethod.PUT,
                        endpoint = "/items",
                        queryParams = "page=2",
                        requestTimestamp = Instant.fromEpochMilliseconds(100),
                        requestBodySize = 3,
                        responseCode = null,
                        responseBodySize = null,
                        responseTimestamp = null,
                        exceptionMessage = null,
                    ),
                )
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("observeCallSummaries emits the response code, body size and timestamp") {
            repository.insert("done", sampleRequest(timestamp = 10, endpoint = "/done", method = NetworkMethod.GET)).await()
            repository.insert("done", sampleResponse(code = 404, body = ByteArray(5), timestamp = 50)).await()
            repository.observeCallSummaries().first() shouldContainExactly listOf(
                NetworkCallSummary(
                    id = "done",
                    method = NetworkMethod.GET,
                    endpoint = "/done",
                    queryParams = "",
                    requestTimestamp = Instant.fromEpochMilliseconds(10),
                    requestBodySize = null,
                    responseCode = 404,
                    responseBodySize = 5,
                    responseTimestamp = Instant.fromEpochMilliseconds(50),
                    exceptionMessage = null,
                ),
            )
        }

        test("observeCallSummaries emits the error message") {
            repository.insert("failed", sampleRequest(timestamp = 3, endpoint = "/failed", method = NetworkMethod.GET)).await()
            repository.insert(
                "failed",
                NetworkResponse.Error(
                    exceptionMessage = "connection failed",
                    stackTrace = "trace",
                    timestamp = Instant.fromEpochMilliseconds(7),
                ),
            ).await()
            repository.observeCallSummaries().first() shouldContainExactly listOf(
                NetworkCallSummary(
                    id = "failed",
                    method = NetworkMethod.GET,
                    endpoint = "/failed",
                    queryParams = "",
                    requestTimestamp = Instant.fromEpochMilliseconds(3),
                    requestBodySize = null,
                    responseCode = null,
                    responseBodySize = null,
                    responseTimestamp = Instant.fromEpochMilliseconds(7),
                    exceptionMessage = "connection failed",
                ),
            )
        }

        test("observeCallSummaries orders calls newest first") {
            repository.insert("10", sampleRequest(timestamp = 10, method = NetworkMethod.GET)).await()
            repository.insert("30", sampleRequest(timestamp = 30, method = NetworkMethod.GET)).await()
            repository.insert("20", sampleRequest(timestamp = 20, method = NetworkMethod.GET)).await()
            repository.observeCallSummaries().first() shouldContainExactly listOf(
                pendingSummary(id = "30", timestamp = 30),
                pendingSummary(id = "20", timestamp = 20),
                pendingSummary(id = "10", timestamp = 10),
            )
        }

        test("emits snapshots that do not share mutable body arrays") {
            val body = byteArrayOf(1, 2)
            repository.networkCalls.test {
                awaitItem() shouldBe emptyList()
                repository.insert("snapshot", sampleRequest(body = body)).await()
                val observedBody = awaitItem().single().request.body!!
                observedBody[0] = 9
                body[1] = 8

                repository.getById("snapshot")!!.request.body!!.toList() shouldContainExactly listOf(1, 2)
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    context("removal") {
        test("remove returns false when the ID does not exist") {
            repository.remove("missing") shouldBe false
        }

        test("remove returns true for an existing call") {
            repository.insert("remove-me", sampleRequest()).await()

            repository.remove("remove-me") shouldBe true
        }

        test("remove deletes the call") {
            repository.insert("remove-me", sampleRequest()).await()
            repository.remove("remove-me")

            repository.getById("remove-me") shouldBe null
        }

        test("remove leaves no calls after deleting the only call") {
            repository.insert("remove-me", sampleRequest()).await()
            repository.remove("remove-me")

            repository.getAll() shouldBe emptyList()
        }

        test("remove lets the ID be inserted again, without what it had before") {
            repository.insert("again", sampleRequest(body = byteArrayOf(1))).await()
            repository.insert("again", sampleResponse()).await()
            repository.remove("again")

            repository.insert("again", sampleRequest()).await() shouldBe true

            val call = repository.getById("again")!!
            call.request.body shouldBe null
            call.response shouldBe null
        }

        test("observers see the removed call go") {
            repository.insert("kept", sampleRequest(timestamp = 1)).await()
            repository.insert("gone", sampleRequest(timestamp = 2)).await()

            turbineScope {
                val summaries = repository.observeCallSummaries().testIn(this)
                val byId = repository.observeById("gone").testIn(this)
                summaries.awaitItem().map { it.id } shouldContainExactly listOf("gone", "kept")
                byId.awaitItem()!!.id shouldBe "gone"

                repository.remove("gone")

                summaries.awaitItem().map { it.id } shouldContainExactly listOf("kept")
                byId.awaitItem() shouldBe null
                summaries.cancelAndIgnoreRemainingEvents()
                byId.cancelAndIgnoreRemainingEvents()
            }
        }
    }

    context("clearing") {
        test("clear empties getAll") {
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.insert("second", sampleRequest(timestamp = 2)).await()

            repository.clear()

            repository.getAll() shouldBe emptyList()
        }

        test("clear removes previously stored IDs") {
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.insert("second", sampleRequest(timestamp = 2)).await()
            repository.clear()

            repository.getById("first") shouldBe null
        }

        test("clear removes every previously stored ID") {
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.insert("second", sampleRequest(timestamp = 2)).await()
            repository.clear()

            repository.getById("second") shouldBe null
        }

        test("observers see every call go") {
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.networkCalls.test {
                awaitItem().size shouldBe 1

                repository.clear()

                awaitItem().shouldBeEmpty()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("a clear that fails partway keeps the calls still on disk, and a later clear removes them") {
            val failing = FakeFileStore(store)
            val repository = failing.repository()
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.insert("second", sampleRequest(timestamp = 2)).await()
            repository.insert("third", sampleRequest(timestamp = 3)).await()

            failing.failDeleteAfter = 1
            shouldThrow<IOException> { repository.clear() }

            val left = repository.getAll()
            left.size shouldBe 2
            left shouldBe store.repository().getAll()

            repository.clear()
            repository.getAll().shouldBeEmpty()
        }

        test("observers see the calls left by a clear that fails partway") {
            val failing = FakeFileStore(store)
            val repository = failing.repository()
            repository.insert("first", sampleRequest(timestamp = 1)).await()
            repository.insert("second", sampleRequest(timestamp = 2)).await()
            repository.observeCallSummaries().test {
                awaitItem().size shouldBe 2

                failing.failDeleteAfter = 1
                shouldThrow<IOException> { repository.clear() }

                awaitItem().size shouldBe 1
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    context("reload") {
        test("a new repository on the same files sees the same calls, bodies included") {
            repository.insert("call", sampleRequest(timestamp = 1, body = byteArrayOf(1, 2))).await()
            repository.insert("call", sampleResponse(body = byteArrayOf(3, 4, 5))).await()
            repository.insert("pending", sampleRequest(timestamp = 2)).await()
            val expected = repository.getAll()

            val reloaded = store.repository().getAll()

            reloaded.map(NetworkCall::id) shouldContainExactly listOf("pending", "call")
            reloaded.indices.all { reloaded[it].sameContent(expected[it]) } shouldBe true
            reloaded[1].request.body!!.toList() shouldContainExactly listOf<Byte>(1, 2)
            (reloaded[1].response as NetworkResponse.Response).body!!.toList() shouldContainExactly
                listOf<Byte>(3, 4, 5)
        }

        test("an insert into a new repository keeps the stored calls") {
            store.repository().apply {
                listOf(1L, 2L).forEach { insert("$it", sampleRequest(timestamp = it)).await() }
            }

            val reloaded = store.repository()
            reloaded.insert("3", sampleRequest(timestamp = 3)).await() shouldBe true

            reloaded.getAll().map(NetworkCall::id) shouldContainExactly listOf("3", "2", "1")
        }
    }

    context("files") {
        test("remove deletes the files of the call") {
            repository.insert("gone", sampleRequest(body = byteArrayOf(1))).await()
            repository.insert("kept", sampleRequest()).await()

            repository.remove("gone")

            NetworkCallFiles(store).readAll().map { it.call.id } shouldContainExactly listOf("kept")
        }

        test("clear deletes the files of every call") {
            repository.insert("call", sampleRequest(body = byteArrayOf(1))).await()

            repository.clear()

            store.list("").shouldBeEmpty()
        }

        test("summaries never read bodies") {
            repository.insert("call", sampleRequest(body = byteArrayOf(1))).await()
            repository.insert("call", sampleResponse(body = byteArrayOf(2))).await()
            val counting = FakeFileStore(store)

            counting.repository().observeCallSummaries().first().single().responseBodySize shouldBe 1L
            counting.bodyReads shouldBe 0
        }

        test("observing calls reads bodies only when the observed calls change") {
            val counting = FakeFileStore(store)
            val repository = counting.repository()
            repository.insert("call", sampleRequest(timestamp = 1, body = byteArrayOf(1))).await()

            repository.observeCallUpdates(limit = 1).test {
                awaitItem()
                val readsAfterFirst = counting.bodyReads
                repository.insert("older", sampleRequest(timestamp = 0, body = byteArrayOf(2))).await()
                counting.bodyReads shouldBe readsAfterFirst
                expectNoEvents()

                repository.insert("newer", sampleRequest(timestamp = 2)).await()

                awaitItem().map(NetworkCall::id) shouldContainExactly listOf("newer")
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

        test("files deleted by the system don't fail observers, and new calls are still stored") {
            repository.insert("gone", sampleRequest(timestamp = 1, body = byteArrayOf(1))).await()

            repository.networkCalls.test {
                awaitItem()
                store.list("").forEach(store::delete)
                repository.insert("new", sampleRequest(timestamp = 2, body = byteArrayOf(2))).await()

                val calls = awaitItem()
                calls.map(NetworkCall::id) shouldContainExactly listOf("new", "gone")
                calls[0].request.body!!.toList() shouldContainExactly listOf<Byte>(2)
                calls[1].request.body shouldBe null
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }
    }

    context("lock") {
        test("inserts, removal and clearing change files only under the lock") {
            val locking = FakeFileStore(store)
            val repository = locking.repository()
            repository.insert("1", sampleRequest(timestamp = 1, body = byteArrayOf(1))).await()
            repository.insert("1", sampleResponse(body = byteArrayOf(2))).await()
            repository.insert("2", sampleRequest(timestamp = 2)).await()
            repository.insert("3", sampleRequest(timestamp = 3)).await()
            repository.remove("3")
            repository.clear()

            locking.unlockedAccesses.shouldBeEmpty()
        }

        test("loading, with its clean-up, lists and changes files only under the lock") {
            store.repository().apply {
                listOf(1L, 2L, 3L).forEach { insert("$it", sampleRequest(timestamp = it)).await() }
            }
            store.write("calls/not-a-call/metadata", byteArrayOf(1))
            val locking = FakeFileStore(store)

            locking.repository().getAll().size shouldBe 3

            locking.unlockedAccesses.shouldBeEmpty()
        }
    }

    context("storage errors") {
        test("a write that fails fails its insert, changes nothing, and later inserts still work") {
            val failing = FakeFileStore(store)
            val repository = failing.repository()
            repository.insert("kept", sampleRequest(timestamp = 1)).await()

            failing.failWrites = true
            shouldThrow<IOException> { repository.insert("lost", sampleRequest(timestamp = 2)).await() }
            shouldThrow<IOException> { repository.insert("kept", sampleResponse()).await() }
            failing.failWrites = false

            repository.getAll().map { it.id to it.response } shouldContainExactly listOf("kept" to null)
            repository.insert("next", sampleRequest(timestamp = 3)).await() shouldBe true
        }
    }

    context("on its own dispatcher") {
        test("applies inserts in order, so a response not waited for finds its request") {
            val repository = FileSystemNetworkRepository(NetworkCallFiles(store))

            val inserts = (1..50).flatMap { index ->
                listOf(
                    repository.insert("$index", sampleRequest(timestamp = index.toLong())),
                    repository.insert("$index", sampleResponse(code = index)),
                )
            }

            inserts.awaitAll().all { it } shouldBe true
            repository.getAll().map { (it.response as NetworkResponse.Response).code } shouldContainExactly
                (50 downTo 1).toList()
        }
    }

})

private fun pendingSummary(id: String, timestamp: Long): NetworkCallSummary = NetworkCallSummary(
    id = id,
    method = NetworkMethod.GET,
    endpoint = "/$timestamp",
    queryParams = "",
    requestTimestamp = Instant.fromEpochMilliseconds(timestamp),
    requestBodySize = null,
    responseCode = null,
    responseBodySize = null,
    responseTimestamp = null,
    exceptionMessage = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun FileStore.repository(): FileSystemNetworkRepository =
    FileSystemNetworkRepository(NetworkCallFiles(this), dispatcher = UnconfinedTestDispatcher())
