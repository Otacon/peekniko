package peekniko

import peekniko.internal.io.MemoryFileStore
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun defaultStorage(): NetworkRepository = FileSystemNetworkRepository(NetworkCallFiles(MemoryFileStore()))
