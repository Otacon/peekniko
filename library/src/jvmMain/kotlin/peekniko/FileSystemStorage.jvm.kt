package peekniko

import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun fileSystemRepository(): NetworkRepository =
    FileSystemNetworkRepository(NetworkCallFiles(Peekniko.fileSystemStore))
