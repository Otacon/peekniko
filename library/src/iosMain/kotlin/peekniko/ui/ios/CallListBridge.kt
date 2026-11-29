package peekniko.ui.ios

import peekniko.NetworkMethod
import peekniko.ui.networkcalls.CallStatusFilter
import peekniko.ui.networkcalls.NetworkCallListItem
import peekniko.ui.networkcalls.PeeknikoViewModel

public enum class CallStatusKind { PENDING, SUCCESS, FAILURE, ERROR }

public enum class CallStatusOption { SUCCESS, NON_SUCCESS, EXCEPTION }

public class CallRowSnapshot internal constructor(
    public val callId: String,
    public val method: String,
    public val path: String,
    public val subtitle: String,
    public val statusText: String,
    public val statusKind: CallStatusKind,
)

public class CallListSnapshot internal constructor(
    public val isLoading: Boolean,
    public val calls: List<CallRowSnapshot>,
    public val query: String,
    public val methodFilter: String?,
    public val statusFilter: CallStatusOption?,
    public val hasActiveFilters: Boolean,
    public val showFilteredEmptyState: Boolean,
    public val canClearCalls: Boolean,
)

public class CallListBridge internal constructor(
    private val viewModel: PeeknikoViewModel,
) {
    private val watcher = StateWatcher(viewModel, viewModel.state) { state: peekniko.ui.networkcalls.State -> state.toSnapshot() }
    // The ViewModel keeps the selected filters private, so the bridge remembers them for the menus' checkmarks.
    private var methodFilter: String? = null
    private var statusFilter: CallStatusOption? = null

    public val methods: List<String> = NetworkMethod.entries.filter { it != NetworkMethod.UNKNOWN }.map { it.name }

    public val snapshot: CallListSnapshot get() = watcher.snapshot

    public fun watch(onChange: (CallListSnapshot) -> Unit): Unit = watcher.watch(onChange)

    public fun close() {
        watcher.close()
    }

    public fun search(query: String) {
        viewModel.onSearchQueryChanged(query)
    }

    public fun filterByMethod(method: String?) {
        methodFilter = method
        viewModel.onMethodFilterSelected(method?.let(NetworkMethod::valueOf))
        watcher.republish()
    }

    public fun filterByStatus(status: CallStatusOption?) {
        statusFilter = status
        viewModel.onStatusFilterSelected(status?.toFilter())
        watcher.republish()
    }

    public fun clearFilters() {
        methodFilter = null
        statusFilter = null
        viewModel.onClearFiltersClick()
        watcher.republish()
    }

    public fun clearCalls() {
        viewModel.onClearClick()
    }

    private fun peekniko.ui.networkcalls.State.toSnapshot(): CallListSnapshot = CallListSnapshot(
        isLoading = isLoading,
        calls = calls.map { it.toSnapshot() },
        query = query,
        methodFilter = methodFilter,
        statusFilter = statusFilter,
        hasActiveFilters = hasActiveFilters,
        showFilteredEmptyState = showFilteredEmptyState,
        canClearCalls = showClearCalls,
    )

    private fun NetworkCallListItem.toSnapshot() = CallRowSnapshot(
        callId = id,
        method = method,
        path = urlPath,
        subtitle = subtitle,
        statusText = statusBadge,
        statusKind = when {
            exceptionMessage != null -> CallStatusKind.ERROR
            responseCode == null -> CallStatusKind.PENDING
            responseCode in 200..299 -> CallStatusKind.SUCCESS
            else -> CallStatusKind.FAILURE
        },
    )

    private fun CallStatusOption.toFilter(): CallStatusFilter = when (this) {
        CallStatusOption.SUCCESS -> CallStatusFilter.SUCCESS_2XX
        CallStatusOption.NON_SUCCESS -> CallStatusFilter.NON_SUCCESS
        CallStatusOption.EXCEPTION -> CallStatusFilter.EXCEPTION
    }
}
