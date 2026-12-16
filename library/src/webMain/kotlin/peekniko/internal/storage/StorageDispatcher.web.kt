package peekniko.internal.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal actual fun storageDispatcher(): CoroutineDispatcher = Dispatchers.Default
