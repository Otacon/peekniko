package peekniko.internal.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.MainCoroutineDispatcher

internal expect object PeeknikoDispatchers {
    val Main: MainCoroutineDispatcher
    val Default: CoroutineDispatcher
    val IO: CoroutineDispatcher
}
