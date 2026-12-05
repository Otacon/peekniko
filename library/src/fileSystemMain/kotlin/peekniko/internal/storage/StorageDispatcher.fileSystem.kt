package peekniko.internal.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal actual fun storageDispatcher(): CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
