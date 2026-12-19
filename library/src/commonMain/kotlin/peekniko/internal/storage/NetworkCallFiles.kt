package peekniko.internal.storage

import kotlinx.io.IOException
import kotlinx.io.files.FileNotFoundException
import peekniko.NetworkCall
import peekniko.NetworkHeader
import peekniko.NetworkMethod
import peekniko.NetworkRequest
import peekniko.NetworkResponse
import peekniko.internal.io.FileStore
import peekniko.internal.io.PropertiesReader
import peekniko.internal.io.PropertiesWriter
import kotlin.time.Instant

internal class NetworkCallFiles(
    private val fileStore: FileStore
) {

    fun <T> withLock(block: () -> T): T = fileStore.withLock(block)

    fun readAll(): List<StoredCall> = fileStore.list(CALLS_FOLDER).mapNotNull(::read)

    fun writeRequest(stored: StoredCall, body: ByteArray?) {
        require(stored.requestBodySize == body?.size?.toLong()) { "The request body size doesn't match its body" }
        val folder = folderOf(stored.call.id)
        writeBody("$folder/$REQUEST_BODY_FILE", body)
        fileStore.write("$folder/$METADATA_FILE", stored.encode())
    }

    fun writeResponse(stored: StoredCall, body: ByteArray?) {
        require(stored.responseBodySize == body?.size?.toLong()) { "The response body size doesn't match its body" }
        val folder = folderOf(stored.call.id)
        writeBody("$folder/$RESPONSE_BODY_FILE", body)
        fileStore.write("$folder/$METADATA_FILE", stored.encode())
    }

    fun requestBodyFilePath(id: String): String? = fileStore.absolutePath("${folderOf(id)}/$REQUEST_BODY_FILE")

    fun responseBodyFilePath(id: String): String? = fileStore.absolutePath("${folderOf(id)}/$RESPONSE_BODY_FILE")

    fun readBodies(stored: StoredCall): NetworkCall {
        val folder = folderOf(stored.call.id)
        val requestBody = stored.requestBodySize?.let { readBody("$folder/$REQUEST_BODY_FILE") }
        val response = when (val response = stored.call.response) {
            is NetworkResponse.Response -> response.copy(
                body = stored.responseBodySize?.let { readBody("$folder/$RESPONSE_BODY_FILE") },
            )

            is NetworkResponse.Error, null -> response
        }
        return stored.call.copy(
            request = stored.call.request.copy(body = requestBody),
            response = response
        )
    }

    fun delete(id: String) {
        val folder = folderOf(id)
        fileStore.delete("$folder/$METADATA_FILE")
        fileStore.delete(folder)
    }

    fun deleteAll() {
        for (name in fileStore.list(CALLS_FOLDER)) fileStore.delete("$CALLS_FOLDER/$name/$METADATA_FILE")
        fileStore.delete(CALLS_FOLDER)
    }

    private fun read(name: String): StoredCall? {
        val folder = "$CALLS_FOLDER/$name"
        val stored = try {
            name.toIdOrNull()
                ?.let { id -> PropertiesReader(fileStore.read("$folder/$METADATA_FILE")).decode(id) }
        } catch (_: FileNotFoundException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: IOException) {
            if (fileStore.size(folder) == null) return null
            null
        }
        if (stored == null) fileStore.delete(folder)
        return stored
    }

    private fun writeBody(path: String, body: ByteArray?) {
        if (body == null) {
            fileStore.delete(path)
        } else {
            fileStore.write(path, body)
        }
    }

    private fun readBody(path: String): ByteArray? = try {
        fileStore.read(path)
    } catch (_: Exception) {
        null
    }

    private fun folderOf(id: String): String {
        require(id.isNotEmpty()) { "The id of a call can't be empty" }
        return "$CALLS_FOLDER/${id.toFolderName()}"
    }

    private fun String.toFolderName(): String = encodeToByteArray().toHexString()

    private fun String.toIdOrNull(): String? {
        val id = try {
            hexToByteArray().decodeToString(throwOnInvalidSequence = true)
        } catch (_: IllegalArgumentException) {
            return null
        } catch (_: CharacterCodingException) {
            return null
        }
        return id.takeIf { it.isNotEmpty() && it.toFolderName() == this }
    }

    private fun StoredCall.encode(): ByteArray = PropertiesWriter().apply {
        val request = call.request
        appendInt(VERSION, METADATA_VERSION)
        appendString(REQUEST_SCHEME, request.scheme)
        appendString(REQUEST_HOST, request.host)
        appendInt(REQUEST_PORT, request.port)
        appendString(REQUEST_ENDPOINT, request.endpoint)
        appendString(REQUEST_QUERY_PARAMS, request.queryParams)
        appendString(REQUEST_METHOD, request.method.name)
        appendString(REQUEST_TIMESTAMP, request.timestamp.toString())
        appendLong(REQUEST_BODY_SIZE, requestBodySize)
        appendHeaders(REQUEST_HEADER, request.headers)
        when (val response = call.response) {
            null -> Unit
            is NetworkResponse.Response -> {
                appendInt(RESPONSE_CODE, response.code)
                appendString(RESPONSE_PROTOCOL, response.protocol)
                appendString(RESPONSE_TLS_VERSION, response.tlsVersion)
                appendString(RESPONSE_CIPHER_SUITE, response.cipherSuite)
                appendString(RESPONSE_TIMESTAMP, response.timestamp.toString())
                appendLong(RESPONSE_BODY_SIZE, responseBodySize)
                appendHeaders(RESPONSE_HEADER, response.headers)
            }

            is NetworkResponse.Error -> {
                appendString(ERROR_MESSAGE, response.exceptionMessage)
                appendString(ERROR_STACK_TRACE, response.stackTrace)
                appendString(ERROR_TIMESTAMP, response.timestamp.toString())
            }
        }
    }.toString().encodeToByteArray()

    private fun PropertiesReader.decode(id: String): StoredCall? {
        if (getInt(VERSION) != METADATA_VERSION) return null
        val request = NetworkRequest(
            scheme = required(REQUEST_SCHEME),
            host = required(REQUEST_HOST),
            port = getInt(REQUEST_PORT),
            endpoint = required(REQUEST_ENDPOINT),
            queryParams = required(REQUEST_QUERY_PARAMS),
            method = required(REQUEST_METHOD)
                .let { name -> NetworkMethod.entries.firstOrNull { it.name == name } }
                ?: NetworkMethod.UNKNOWN,
            body = null,
            headers = headers(REQUEST_HEADER),
            timestamp = requiredInstant(REQUEST_TIMESTAMP),
        )
        val code = getInt(RESPONSE_CODE)
        val errorMessage = getString(ERROR_MESSAGE)
        check(code == null || errorMessage == null) { "Both a response and an error" }
        val response = when {
            code != null -> NetworkResponse.Response(
                code = code,
                protocol = getString(RESPONSE_PROTOCOL),
                tlsVersion = getString(RESPONSE_TLS_VERSION),
                cipherSuite = getString(RESPONSE_CIPHER_SUITE),
                body = null,
                headers = headers(RESPONSE_HEADER),
                timestamp = requiredInstant(RESPONSE_TIMESTAMP),
            )

            errorMessage != null -> NetworkResponse.Error(
                exceptionMessage = errorMessage,
                stackTrace = required(ERROR_STACK_TRACE),
                timestamp = requiredInstant(ERROR_TIMESTAMP),
            )

            else -> null
        }
        return StoredCall(
            call = NetworkCall(id, request, response),
            requestBodySize = getLong(REQUEST_BODY_SIZE),
            responseBodySize = if (response is NetworkResponse.Response) getLong(RESPONSE_BODY_SIZE) else null,
        )
    }

    private fun PropertiesWriter.appendHeaders(prefix: String, headers: List<NetworkHeader>) {
        for ((name, value) in headers) appendString(prefix + name, value)
    }

    private fun PropertiesReader.headers(prefix: String): List<NetworkHeader> {
        val headers = ArrayList<NetworkHeader>()
        for (index in 0 until size) {
            val key = key(index)
            if (key.startsWith(prefix)) {
                val header = NetworkHeader(
                    name = key.substring(prefix.length),
                    value = value(index),
                )
                headers.add(header)
            }
        }
        return headers
    }

    private fun PropertiesReader.required(key: String): String =
        checkNotNull(getString(key)) { "Missing $key" }

    private fun PropertiesReader.requiredInstant(key: String): Instant =
        Instant.parse(required(key))

    private companion object {
        const val METADATA_VERSION = 1

        const val CALLS_FOLDER = "calls"
        const val METADATA_FILE = "metadata"
        const val REQUEST_BODY_FILE = "request.body"
        const val RESPONSE_BODY_FILE = "response.body"

        const val VERSION = "version"
        const val REQUEST_SCHEME = "request.scheme"
        const val REQUEST_HOST = "request.host"
        const val REQUEST_PORT = "request.port"
        const val REQUEST_ENDPOINT = "request.endpoint"
        const val REQUEST_QUERY_PARAMS = "request.queryParams"
        const val REQUEST_METHOD = "request.method"
        const val REQUEST_TIMESTAMP = "request.timestamp"
        const val REQUEST_BODY_SIZE = "request.bodySize"
        const val REQUEST_HEADER = "request.header."
        const val RESPONSE_CODE = "response.code"
        const val RESPONSE_PROTOCOL = "response.protocol"
        const val RESPONSE_TLS_VERSION = "response.tlsVersion"
        const val RESPONSE_CIPHER_SUITE = "response.cipherSuite"
        const val RESPONSE_TIMESTAMP = "response.timestamp"
        const val RESPONSE_BODY_SIZE = "response.bodySize"
        const val RESPONSE_HEADER = "response.header."
        const val ERROR_MESSAGE = "error.message"
        const val ERROR_STACK_TRACE = "error.stackTrace"
        const val ERROR_TIMESTAMP = "error.timestamp"
    }
}

internal data class StoredCall(
    val call: NetworkCall,
    val requestBodySize: Long?,
    val responseBodySize: Long?,
)
