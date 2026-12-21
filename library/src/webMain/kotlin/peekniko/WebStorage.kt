package peekniko

import peekniko.internal.storage.MAX_IN_MEMORY_CALLS
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun fileSystemRepository(): NetworkRepository =
    FileSystemNetworkRepository(NetworkCallFiles(Peekniko.fileSystemStore), maxCalls = MAX_IN_MEMORY_CALLS)
