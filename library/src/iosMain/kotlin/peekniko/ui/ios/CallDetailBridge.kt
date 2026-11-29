package peekniko.ui.ios

import peekniko.ui.details.NetworkCallDetailViewModel

public class CallDetailSnapshot internal constructor(
    public val isLoading: Boolean,
    public val callFound: Boolean,
    public val title: String,
    public val emptyMessage: String,
)

public class CallDetailBridge internal constructor(
    viewModel: NetworkCallDetailViewModel,
) {
    private val watcher = StateWatcher(viewModel, viewModel.state) { state: NetworkCallDetailViewModel.State -> state.toSnapshot() }
    public val snapshot: CallDetailSnapshot get() = watcher.snapshot

    public fun watch(onChange: (CallDetailSnapshot) -> Unit): Unit = watcher.watch(onChange)

    public fun close() {
        watcher.close()
    }

    private fun NetworkCallDetailViewModel.State.toSnapshot(): CallDetailSnapshot =
        CallDetailSnapshot(isLoading = isLoading, callFound = callFound, title = title, emptyMessage = emptyMessage)
}
