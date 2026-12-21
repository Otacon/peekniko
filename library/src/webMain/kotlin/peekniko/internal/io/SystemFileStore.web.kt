package peekniko.internal.io

import kotlinx.io.RawSource
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem


internal actual fun <T> Path.withFileLock(block: () -> T): T = block()

internal actual fun Path.replace(target: Path) {
    SystemFileSystem.atomicMove(this, target)
}

internal actual fun Path.createFolders() {
    SystemFileSystem.createDirectories(this)
}

internal actual fun Path.openSource(): RawSource = SystemFileSystem.source(this)
