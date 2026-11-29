@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package peekniko.ui.ios

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import peekniko.internal.bodyrenderer.attributedString
import peekniko.ui.details.BodyViewModel
import peekniko.ui.details.PrettyPrintState
import platform.Foundation.NSAttributedString
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Foundation.length

public enum class BodyContentKind { EMPTY, TEXT, IMAGE }

public enum class PrettyPrintOption { ENABLED, DISABLED, UNAVAILABLE }

public class BodySnapshot internal constructor(
    public val isLoading: Boolean,
    public val kind: BodyContentKind,
    public val text: NSAttributedString?,
    public val image: NSData?,
    public val prettyPrint: PrettyPrintOption,
)

public class BodyBridge internal constructor(
    private val viewModel: BodyViewModel,
) {
    private val watcher = StateWatcher(viewModel, viewModel.state) { state: BodyViewModel.State -> state.toSnapshot() }
    public val snapshot: BodySnapshot get() = watcher.snapshot

    public fun watch(onChange: (BodySnapshot) -> Unit): Unit = watcher.watch(onChange)

    public fun close() {
        watcher.close()
    }

    public fun setPrettyPrint(enabled: Boolean) {
        viewModel.onPrettyPrintClick(enabled)
    }

    /** Re-renders syntax highlighting with the current light or dark palette. */
    public fun refreshTheme() {
        viewModel.onViewCreated()
    }

    private fun BodyViewModel.State.toSnapshot(): BodySnapshot {
        val text = (body as? BodyViewModel.Body.Text)?.text?.attributedString
        val image = (body as? BodyViewModel.Body.Image)?.bytes
        return BodySnapshot(
            isLoading = isLoading,
            kind = when {
                image != null -> BodyContentKind.IMAGE
                text != null && text.length > 0uL -> BodyContentKind.TEXT
                else -> BodyContentKind.EMPTY
            },
            text = text,
            image = image?.toNSData(),
            prettyPrint = when (prettyPrintState) {
                PrettyPrintState.Enabled -> PrettyPrintOption.ENABLED
                PrettyPrintState.Disabled -> PrettyPrintOption.DISABLED
                PrettyPrintState.Unavailable -> PrettyPrintOption.UNAVAILABLE
            },
        )
    }
}

private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
