package peekniko

import peekniko.internal.io.FileStore
import peekniko.internal.io.MemoryFileStore

private val memoryFileStore: FileStore by lazy { MemoryFileStore() }

internal actual val Peekniko.fileSystemStore: FileStore
    get() = memoryFileStore
