package peekniko.internal.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher

internal actual object PeeknikoDispatchers {
    actual val Main: MainCoroutineDispatcher get() = Dispatchers.Main
    actual val Default: CoroutineDispatcher get() = Dispatchers.Default

    // The browser has a single thread, and no I/O pool.
    actual val IO: CoroutineDispatcher get() = Dispatchers.Default
}
