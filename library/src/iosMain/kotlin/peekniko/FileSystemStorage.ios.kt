package peekniko

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.files.Path
import peekniko.internal.io.SystemFileStore
import peekniko.internal.storage.FileSystemNetworkRepository
import peekniko.internal.storage.NetworkCallFiles
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask


@OptIn(ExperimentalForeignApi::class)
internal actual fun fileSystemRepository(directoryName: String): NetworkRepository {
    val support = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first()
    val root = "$support/$directoryName"
    NSFileManager.defaultManager.createDirectoryAtPath(root, withIntermediateDirectories = true, attributes = null, error = null)
    NSURL.fileURLWithPath(root).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return FileSystemNetworkRepository(NetworkCallFiles(SystemFileStore(Path(root))))
}
