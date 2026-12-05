package peekniko.storage.filesystem

import peekniko.NetworkHeader
import peekniko.NetworkMethod
import peekniko.NetworkRequest
import peekniko.NetworkResponse
import kotlin.time.Instant

internal fun sampleRequest(
    timestamp: Long = 0,
    host: String = "example.com",
    port: Int? = null,
    endpoint: String = "/$timestamp",
    queryParams: String = "",
    method: NetworkMethod = NetworkMethod.POST,
    body: ByteArray? = null,
    headers: List<NetworkHeader> = listOf(NetworkHeader("Request", "header")),
) = NetworkRequest(
    scheme = "https",
    host = host,
    port = port,
    endpoint = endpoint,
    queryParams = queryParams,
    method = method,
    body = body,
    headers = headers,
    timestamp = Instant.fromEpochMilliseconds(timestamp),
)

internal fun sampleResponse(
    body: ByteArray? = null,
    headers: List<NetworkHeader> = listOf(NetworkHeader("Response", "header")),
    code: Int = 201,
    timestamp: Long = 11,
    protocol: String? = "h2",
    tlsVersion: String? = "TLSv1.3",
    cipherSuite: String? = "TLS_AES_128_GCM_SHA256",
) = NetworkResponse.Response(
    body = body,
    headers = headers,
    code = code,
    protocol = protocol,
    tlsVersion = tlsVersion,
    cipherSuite = cipherSuite,
    timestamp = Instant.fromEpochMilliseconds(timestamp),
)
