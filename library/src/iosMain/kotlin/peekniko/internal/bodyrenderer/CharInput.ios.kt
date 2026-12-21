package peekniko.internal.bodyrenderer

import kotlinx.io.RawSource
import kotlinx.io.buffered

internal actual fun openCharInput(source: RawSource, charset: String?): CharInput =
    DecodingCharInput(source.buffered(), charset)
