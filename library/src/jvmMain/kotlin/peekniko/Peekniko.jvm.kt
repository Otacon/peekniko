package peekniko

import kotlinx.io.files.Path
import peekniko.internal.io.FileStore
import peekniko.internal.io.SystemFileStore
import peekniko.internal.support.PeeknikoWindow

public fun Peekniko.open() {
    PeeknikoWindow.open()
}

private val systemFileStore: FileStore by lazy {
    SystemFileStore(Path(System.getProperty("user.home"), ".cache", DEFAULT_DIRECTORY))
}

internal actual val Peekniko.fileSystemStore: FileStore
    get() = systemFileStore
