package peekniko.ui.ios

import peekniko.Peekniko
import peekniko.ui.networkcalls.PeeknikoViewModel

/**
 * Swift-facing entry point to the shared ViewModels, used by the SwiftUI UI in the Peekniko Swift package.
 *
 * Every bridge exposes the current `snapshot`, delivers updates on the main thread through `watch`, and must be
 * closed when its screen goes away.
 */
public object PeeknikoUi {
    public fun callList(): CallListBridge = CallListBridge(PeeknikoViewModel(Peekniko.networkRepository))

    public fun callDetail(callId: String): CallDetailBridge =
        CallDetailBridge(Peekniko.createNetworkCallDetailViewModel(callId))

    public fun summary(callId: String): SummaryBridge = SummaryBridge(Peekniko.createSummaryViewModel(callId))

    public fun body(callId: String, isRequest: Boolean): BodyBridge =
        BodyBridge(Peekniko.createBodyViewModel(callId, isRequest = isRequest))
}
