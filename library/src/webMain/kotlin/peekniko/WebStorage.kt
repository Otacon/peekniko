package peekniko

import peekniko.internal.io.MemoryFileStore
import peekniko.internal.storage.MAX_IN_MEMORY_CALLS
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun fileSystemRepository(): NetworkRepository =
    FileSystemNetworkRepository(NetworkCallFiles(MemoryFileStore()), maxCalls = MAX_IN_MEMORY_CALLS)
