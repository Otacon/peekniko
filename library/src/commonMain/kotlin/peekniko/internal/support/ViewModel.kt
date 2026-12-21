package peekniko.internal.support

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import peekniko.internal.coroutines.PeeknikoDispatchers

internal abstract class ViewModel {
    protected val viewModelScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + PeeknikoDispatchers.Main.immediate)

    internal fun clear() {
        viewModelScope.cancel()
    }
}
