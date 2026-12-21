package peekniko.internal.bodyrenderer

import kotlinx.io.RawSource
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.Charset

internal actual fun openCharInput(source: RawSource, charset: String?): CharInput =
    InputStreamReader(source.buffered().asInputStream(), charset.toCharset()).asCharInput()

internal fun Reader.asCharInput(): CharInput = object : CharInput {
    override fun read(buffer: CharArray): Int = this@asCharInput.read(buffer)

    override fun close() {
        this@asCharInput.close()
    }
}

private fun String?.toCharset(): Charset =
    this?.let { name -> runCatching { Charset.forName(name) }.getOrNull() } ?: Charsets.UTF_8
