package peekniko.storage.filesystem

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.files.Path
import peekniko.Peekniko
import peekniko.io.SystemFileStore
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

// Unlike Caches, the system doesn't purge Application Support to free space; the folder is kept out of backups.
@OptIn(ExperimentalForeignApi::class)
public actual fun Peekniko.Configuration.fileSystemStorage(directoryName: String) {
    val support = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()
    val root = "$support/$directoryName"
    NSFileManager.defaultManager.createDirectoryAtPath(root, withIntermediateDirectories = true, attributes = null, error = null)
    NSURL.fileURLWithPath(root).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    storage = FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(Path(root))))
}
