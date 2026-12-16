package peekniko

public fun Peekniko.Configuration.fileSystemStorage() {
    storage = fileSystemRepository()
}

internal fun defaultStorage(): NetworkRepository = fileSystemRepository()

// On the web there's no file system, so the calls are kept in memory instead.
internal expect fun fileSystemRepository(): NetworkRepository

internal const val DEFAULT_DIRECTORY = "peekniko"
