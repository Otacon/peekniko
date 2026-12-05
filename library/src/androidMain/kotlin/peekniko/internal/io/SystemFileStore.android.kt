package peekniko.internal.io

import kotlinx.io.IOException
import kotlinx.io.files.Path
import java.io.File

// kotlinx-io's atomicMove needs java.nio.file, which Android only has from API 26.
// On Android's Linux file systems, renaming over an existing file is atomic.
internal actual fun Path.replace(target: Path) {
    if (!File(toString()).renameTo(File(target.toString()))) throw IOException("Cannot move $this to $target")
}
