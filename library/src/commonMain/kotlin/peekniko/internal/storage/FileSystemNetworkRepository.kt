package peekniko.internal.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import peekniko.NetworkCall
import peekniko.NetworkCallSummary
import peekniko.NetworkRepository
import peekniko.NetworkRequest
import peekniko.NetworkResponse
import peekniko.internal.coroutines.PeeknikoDispatchers

internal const val MAX_IN_MEMORY_CALLS: Int = 100

internal class FileSystemNetworkRepository(
    private val files: NetworkCallFiles,
    private val dispatcher: CoroutineDispatcher = PeeknikoDispatchers.IO.limitedParallelism(1),
    private val maxCalls: Int? = null,
) : NetworkRepository {
    init {
        require(maxCalls == null || maxCalls > 0) { "maxCalls must be positive" }
    }

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val calls = MutableStateFlow<List<StoredCall>?>(null)

    override val networkCalls: Flow<List<NetworkCall>> = observeCalls { it }

    override fun observeCallSummaries(): Flow<List<NetworkCallSummary>> = calls
        .map { loadedCalls().map(StoredCall::toSummary) }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .conflate()

    override fun observeCallUpdates(limit: Int): Flow<List<NetworkCall>> {
        require(limit > 0) { "Limit must be positive" }
        return observeCalls { it.take(limit) }
    }

    override fun observeById(id: String): Flow<NetworkCall?> = calls
        .map { loadedCalls().find(id) }
        .distinctUntilChanged()
        .map { it?.let(files::readBodies) }
        .flowOn(dispatcher)
        .conflate()

    override fun observeMetadata(id: String): Flow<NetworkCall?> = calls
        .map { loadedCalls().find(id)?.call }
        .distinctUntilChanged()
        .flowOn(dispatcher)
        .conflate()

    override fun requestBodyFilePath(id: String): String? = loadedCalls().find(id)
        ?.takeIf { (it.requestBodySize ?: 0) > 0 }
        ?.let { files.requestBodyFilePath(id) }

    override fun responseBodyFilePath(id: String): String? = loadedCalls().find(id)
        ?.takeIf { (it.responseBodySize ?: 0) > 0 }
        ?.let { files.responseBodyFilePath(id) }

    override fun insert(id: String, request: NetworkRequest): Deferred<Boolean> {
        val body = request.body?.copyOf()
        val metadata = request.copy(body = null, headers = request.headers.toList())
        return scope.async {
            locked { calls ->
                val current = calls.find(id)
                val stored = StoredCall(
                    call = NetworkCall(id, metadata, current?.call?.response),
                    requestBodySize = body?.size?.toLong(),
                    responseBodySize = current?.responseBodySize,
                )
                files.writeRequest(stored, body)
                publish(dropOldest(calls.upsert(stored)))
                true
            }
        }
    }

    override fun insert(id: String, response: NetworkResponse): Deferred<Boolean> {
        val body = (response as? NetworkResponse.Response)?.body?.copyOf()
        val metadata = when (response) {
            is NetworkResponse.Response -> response.copy(
                body = null,
                headers = response.headers.toList()
            )

            is NetworkResponse.Error -> response
        }
        return scope.async {
            locked { calls ->
                val current = calls.find(id) ?: return@locked false
                val stored = current.copy(
                    call = current.call.copy(response = metadata),
                    responseBodySize = body?.size?.toLong(),
                )
                files.writeResponse(stored, body)
                publish(calls.upsert(stored))
                true
            }
        }
    }

    override suspend fun remove(id: String): Boolean = withContext(dispatcher) {
        locked { calls ->
            val current = calls.find(id) ?: return@locked false
            files.delete(id)
            publish(calls.filterNot { it === current })
            true
        }
    }

    override suspend fun getById(id: String): NetworkCall? = withContext(dispatcher) {
        loadedCalls().find(id)?.let(files::readBodies)
    }

    override suspend fun getAll(): List<NetworkCall> = withContext(dispatcher) {
        loadedCalls().map(files::readBodies)
    }

    override suspend fun clear() = withContext(dispatcher) {
        try {
            files.withLock {
                files.deleteAll()
                calls.value = emptyList()
            }
        } catch (e: Exception) {
            calls.value = null
            throw e
        }
    }

    private fun observeCalls(select: (List<StoredCall>) -> List<StoredCall>): Flow<List<NetworkCall>> =
        calls
            .map { select(loadedCalls()) }
            .distinctUntilChanged()
            .map { selected -> selected.map(files::readBodies) }
            .flowOn(dispatcher)
            .conflate()

    private fun loadedCalls(): List<StoredCall> = calls.value ?: locked { it }

    private fun <T> locked(block: (calls: List<StoredCall>) -> T): T = files.withLock {
        block(calls.value ?: load())
    }

    private fun load(): List<StoredCall> =
        dropOldest(files.readAll().sortedByDescending { it.call.request.timestamp }).also(::publish)

    private fun dropOldest(calls: List<StoredCall>): List<StoredCall> {
        if (maxCalls == null || calls.size <= maxCalls) {
            return calls
        }

        calls
            .subList(maxCalls, calls.size)
            .forEach { files.delete(it.call.id) }

        return calls.take(maxCalls)
    }

    private fun publish(calls: List<StoredCall>) {
        this.calls.value = calls
    }
}

private fun List<StoredCall>.find(id: String): StoredCall? = firstOrNull { it.call.id == id }

private fun List<StoredCall>.upsert(call: StoredCall): List<StoredCall> {
    val result = ArrayList<StoredCall>(size + 1)
    var inserted = false
    forEach { existing ->
        if (existing.call.id == call.call.id) {
            return@forEach
        }
        if (!inserted && call.call.request.timestamp >= existing.call.request.timestamp) {
            result.add(call)
            inserted = true
        }
        result.add(existing)
    }
    if (!inserted) {
        result.add(call)
    }
    return result
}

private fun StoredCall.toSummary(): NetworkCallSummary = NetworkCallSummary(
    id = call.id,
    method = call.request.method,
    endpoint = call.request.endpoint,
    queryParams = call.request.queryParams,
    requestTimestamp = call.request.timestamp,
    requestBodySize = requestBodySize,
    responseCode = (call.response as? NetworkResponse.Response)?.code,
    responseBodySize = responseBodySize,
    responseTimestamp = call.response?.timestamp,
    exceptionMessage = (call.response as? NetworkResponse.Error)?.exceptionMessage,
)
