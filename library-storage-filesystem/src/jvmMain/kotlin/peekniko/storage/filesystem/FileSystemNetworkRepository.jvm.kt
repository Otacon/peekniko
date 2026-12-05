package peekniko.storage.filesystem

import kotlinx.io.files.Path
import peekniko.Peekniko
import peekniko.io.SystemFileStore

public actual fun Peekniko.Configuration.fileSystemStorage(directoryName: String) {
    val root = Path(System.getProperty("user.home"), ".cache", directoryName)
    storage = FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(root)))
}
