package peekniko

public fun Peekniko.Configuration.fileSystemStorage(directoryName: String = DEFAULT_DIRECTORY) {
    storage = fileSystemRepository(directoryName)
}

internal actual fun defaultStorage(): NetworkRepository = fileSystemRepository(DEFAULT_DIRECTORY)

internal expect fun fileSystemRepository(directoryName: String): NetworkRepository

private const val DEFAULT_DIRECTORY = "peekniko"
