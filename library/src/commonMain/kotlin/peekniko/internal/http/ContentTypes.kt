package peekniko.internal.http

import peekniko.NetworkHeader

private val rasterImageMediaTypes = setOf(
    "image/png",
    "image/x-png",
    "image/apng",
    "image/jpeg",
    "image/jpg",
    "image/pjpeg",
    "image/gif",
    "image/webp",
    "image/bmp",
    "image/x-bmp",
    "image/x-ms-bmp",
    "image/x-icon",
    "image/vnd.microsoft.icon",
    "image/vnd.wap.wbmp",
)

internal fun String.isRasterImageContentType(): Boolean =
    substringBefore(';').trim().lowercase() in rasterImageMediaTypes

internal fun List<NetworkHeader>.contentType(): String? =
    firstOrNull { it.name.equals("content-type", ignoreCase = true) }?.value

internal enum class BodySyntax { Json, Xml, Html, FormUrlEncoded, None }

internal fun String?.toBodySyntax(): BodySyntax {
    val mediaType = (this ?: return BodySyntax.None).substringBefore(';').trim().lowercase()
    return when {
        mediaType == "text/html" || mediaType == "application/html" || mediaType == "application/xhtml+xml" ->
            BodySyntax.Html

        mediaType == "application/json" || mediaType == "text/json" || mediaType.endsWith("+json") -> BodySyntax.Json
        mediaType == "application/xml" || mediaType == "text/xml" || mediaType.endsWith("+xml") -> BodySyntax.Xml
        mediaType == "application/x-www-form-urlencoded" -> BodySyntax.FormUrlEncoded
        else -> BodySyntax.None
    }
}

internal fun String?.charset(): String? = this
    ?.split(';')
    ?.drop(1)
    ?.map { it.trim() }
    ?.firstOrNull { it.startsWith("charset=", ignoreCase = true) }
    ?.substringAfter('=')
    ?.trim()
    ?.trim('"')
    ?.takeIf { it.isNotEmpty() }
