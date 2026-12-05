package peekniko

import kotlinx.io.files.Path
import peekniko.internal.io.SystemFileStore
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun fileSystemRepository(directoryName: String): NetworkRepository {
    val root = Path(System.getProperty("user.home"), ".cache", directoryName)
    return FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(root)))
}
