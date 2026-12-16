package peekniko

import kotlinx.io.files.Path
import peekniko.internal.io.SystemFileStore
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles

internal actual fun fileSystemRepository(): NetworkRepository {
    val root = Path(System.getProperty("user.home"), ".cache", DEFAULT_DIRECTORY)
    return FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(root)))
}
