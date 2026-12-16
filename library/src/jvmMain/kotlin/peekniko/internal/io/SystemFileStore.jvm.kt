package peekniko.internal.io

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal actual fun Path.replace(target: Path) {
    SystemFileSystem.atomicMove(this, target)
}
