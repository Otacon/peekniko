package peekniko.internal.bodyrenderer

/** Keeps bodies in memory: browsers have no file system to spare, and the web keeps every call in memory anyway. */
internal actual fun createBodyFileStore(): BodyFileStore = MemoryBodyFileStore()
