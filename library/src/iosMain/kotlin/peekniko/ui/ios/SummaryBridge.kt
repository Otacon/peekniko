package peekniko.ui.ios

import peekniko.internal.bodyrenderer.attributedString
import peekniko.ui.details.SummaryViewModel
import platform.Foundation.NSAttributedString

public class SummarySnapshot internal constructor(
    public val isLoading: Boolean,
    public val canCopy: Boolean,
    public val general: NSAttributedString,
    public val requestHeaders: NSAttributedString,
    public val responseHeaders: NSAttributedString,
)

public class SummaryBridge internal constructor(
    private val viewModel: SummaryViewModel,
) {
    private val watcher = StateWatcher(viewModel, viewModel.state) { state: SummaryViewModel.State -> state.toSnapshot() }
    public val snapshot: SummarySnapshot get() = watcher.snapshot

    public fun watch(onChange: (SummarySnapshot) -> Unit): Unit = watcher.watch(onChange)

    public fun close() {
        watcher.close()
    }

    /** Copies the call to the clipboard as a cURL command. */
    public fun exportCurl() {
        viewModel.onCopyAsCurlClick()
    }

    /** Copies the call to the clipboard as readable text. */
    public fun exportText() {
        viewModel.onCopyAsTextClick()
    }

    private fun SummaryViewModel.State.toSnapshot(): SummarySnapshot = SummarySnapshot(
        isLoading = isLoading,
        canCopy = showShareMenu,
        general = general.attributedString,
        requestHeaders = requestHeaders.attributedString,
        responseHeaders = responseHeaders.attributedString,
    )
}
