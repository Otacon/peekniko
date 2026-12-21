package peekniko.internal.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainCoroutineDispatcher

internal actual object PeeknikoDispatchers {
    actual val Main: MainCoroutineDispatcher get() = Dispatchers.Main
    actual val Default: CoroutineDispatcher get() = Dispatchers.Default
    actual val IO: CoroutineDispatcher get() = Dispatchers.IO
}
