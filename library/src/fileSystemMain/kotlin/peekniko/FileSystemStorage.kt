package peekniko

public fun Peekniko.Configuration.fileSystemStorage() {
    storage = fileSystemRepository()
}

internal actual fun defaultStorage(): NetworkRepository = fileSystemRepository()

internal expect fun fileSystemRepository(): NetworkRepository

internal const val DEFAULT_DIRECTORY = "peekniko"
