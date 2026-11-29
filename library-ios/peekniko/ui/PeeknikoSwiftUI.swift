import SwiftUI
#if DEBUG
import PeeknikoCore
#endif

/// Installs the SwiftUI inspector that `Peekniko.shared.open(from:)` presents.
///
/// Call it once at launch, next to `Peekniko.shared.configure`. In release builds Peekniko is a no-op and so is this.
public enum PeeknikoSwiftUI {
    @MainActor
    public static func install() {
        #if DEBUG
        Peekniko.shared.setViewControllerFactory { onClose in
            UIHostingController(rootView: PeeknikoRootView(onClose: { _ = onClose() }))
        }
        #endif
    }
}

#if DEBUG

// MARK: - Bridging Kotlin ViewModels into SwiftUI

/// A Kotlin bridge (see `PeeknikoUi.kt`) that publishes immutable snapshots on the main thread.
protocol SnapshotBridge: AnyObject {
    associatedtype Snapshot: AnyObject
    var snapshot: Snapshot { get }
    func watch(onChange: @escaping (Snapshot) -> Void)
    func close()
}

extension CallListBridge: SnapshotBridge {}
extension CallDetailBridge: SnapshotBridge {}
extension SummaryBridge: SnapshotBridge {}
extension BodyBridge: SnapshotBridge {}

/// Observes a bridge's snapshots and closes the bridge (and its ViewModel) when SwiftUI releases it.
@MainActor
@Observable
final class Live<Bridge: SnapshotBridge> {
    @ObservationIgnored let bridge: Bridge
    private(set) var snapshot: Bridge.Snapshot

    init(_ bridge: Bridge) {
        self.bridge = bridge
        snapshot = bridge.snapshot
        bridge.watch { [weak self] snapshot in
            MainActor.assumeIsolated { self?.snapshot = snapshot }
        }
    }

    deinit {
        bridge.close()
    }
}

/// Creates an object when the view appears or `id` changes, and releases it with the view.
///
/// Used instead of `@State var model = Model()`, which would rebuild a Kotlin ViewModel on every parent update.
struct Keyed<ID: Equatable, Model: AnyObject, Content: View>: View {
    let id: ID
    let make: () -> Model
    @ViewBuilder let content: (Model) -> Content

    @State private var model: Model?
    @State private var modelID: ID?

    var body: some View {
        Group {
            if let model, modelID == id {
                content(model)
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .task(id: id) {
            model = make()
            modelID = id
        }
    }
}

// MARK: - Styled text

extension AttributedString {
    /// Converts Peekniko's styled text (foreground colors plus a bold marker font) for SwiftUI's `Text`.
    init(peekniko text: NSAttributedString) {
        var result = AttributedString()
        text.enumerateAttributes(in: NSRange(location: 0, length: text.length)) { attributes, range, _ in
            var run = AttributedString(text.attributedSubstring(from: range).string)
            if let color = attributes[.foregroundColor] as? UIColor {
                run.foregroundColor = Color(uiColor: color)
            }
            if let font = attributes[.font] as? UIFont, font.fontDescriptor.symbolicTraits.contains(.traitBold) {
                run.font = .system(.footnote, design: .monospaced, weight: .semibold)
            }
            result += run
        }
        self = result
    }
}

/// Monospaced, selectable rendering of Peekniko's styled text.
struct CodeText: View {
    let text: NSAttributedString

    var body: some View {
        Text(AttributedString(peekniko: text))
            .font(.system(.footnote, design: .monospaced))
            .textSelection(.enabled)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Root

struct PeeknikoRootView: View {
    let onClose: () -> Void

    @State private var list = Live(PeeknikoUi.shared.callList())
    @State private var selection: String?

    var body: some View {
        NavigationSplitView {
            CallListView(list: list, selection: $selection, onClose: onClose)
        } detail: {
            NavigationStack {
                if let selection {
                    CallDetailView(callId: selection)
                } else {
                    ContentUnavailableView(
                        "No Call Selected",
                        systemImage: "network",
                        description: Text("Select a call to see its headers and bodies.")
                    )
                }
            }
        }
    }
}

#endif
