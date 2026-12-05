package peekniko.storage.filesystem

import kotlinx.io.files.Path
import peekniko.Peekniko
import peekniko.context
import peekniko.io.SystemFileStore

// Unlike cacheDir, the system doesn't purge noBackupFilesDir to free space, and it is never backed up.
public actual fun Peekniko.Configuration.fileSystemStorage(directoryName: String) {
    val root = Path(context.noBackupFilesDir.path, directoryName)
    storage = FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(root)))
}
