package peekniko.ui.ios

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import peekniko.internal.support.ViewModel

/** Collects a ViewModel's state on the main thread and forwards it as Swift-friendly snapshots. */
internal class StateWatcher<State, Snapshot>(
    private val viewModel: ViewModel,
    private val state: StateFlow<State>,
    private val toSnapshot: (State) -> Snapshot,
) {
    private val scope = MainScope()
    private var listener: ((Snapshot) -> Unit)? = null

    val snapshot: Snapshot get() = toSnapshot(state.value)

    fun watch(onChange: (Snapshot) -> Unit) {
        listener = onChange
        scope.launch { state.collect { onChange(toSnapshot(it)) } }
    }

    /** Re-sends the current snapshot, for changes the ViewModel state does not reflect. */
    fun republish() {
        listener?.invoke(snapshot)
    }

    fun close() {
        listener = null
        scope.cancel()
        viewModel.clear()
    }
}
