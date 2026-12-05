package peekniko.internal.io

// Thread.threadId() replaces it only from Java 19 and Android API 36.
@Suppress("DEPRECATION")
internal actual fun currentThreadId(): Long = Thread.currentThread().id
