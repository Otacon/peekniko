#if DEBUG
import PeeknikoCore
import SwiftUI

/// The ViewModels behind one call's detail screen.
///
/// Each section's ViewModel is created the first time that section is shown (bodies are only loaded and
/// highlighted when opened), then kept until the call changes, so switching back keeps its state.
@MainActor
private final class CallDetailModels {
    private let callId: String
    private let ui = PeeknikoUi.shared

    /// Drives the title and the not-found state, so it is needed as soon as the screen appears.
    let detail: Live<CallDetailBridge>

    lazy var summary = Live(ui.summary(callId: callId))
    lazy var request = Live(ui.body(callId: callId, isRequest: true))
    lazy var response = Live(ui.body(callId: callId, isRequest: false))

    init(callId: String) {
        self.callId = callId
        detail = Live(ui.callDetail(callId: callId))
    }
}

private enum DetailSection: String, CaseIterable, Identifiable {
    case headers = "Headers"
    case request = "Request"
    case response = "Response"

    var id: Self { self }
}

struct CallDetailView: View {
    let callId: String

    var body: some View {
        Keyed(id: callId, make: { CallDetailModels(callId: callId) }) { models in
            CallDetailContent(models: models)
        }
    }
}

private struct CallDetailContent: View {
    let models: CallDetailModels

    @State private var section = DetailSection.headers

    var body: some View {
        let detail = models.detail.snapshot
        Group {
            if detail.isLoading {
                ProgressView()
            } else if !detail.callFound {
                ContentUnavailableView(
                    "Call Not Found",
                    systemImage: "questionmark.circle",
                    description: Text(detail.emptyMessage)
                )
            } else {
                sectionContent
                    .safeAreaInset(edge: .top, spacing: 0) { sectionPicker }
                    .toolbar { sectionToolbar }
            }
        }
        .navigationTitle(detail.title)
        .navigationBarTitleDisplayMode(.inline)
    }

    private var sectionPicker: some View {
        Picker("Section", selection: $section) {
            ForEach(DetailSection.allCases) { Text($0.rawValue).tag($0) }
        }
        .pickerStyle(.segmented)
        .padding(.horizontal)
        .padding(.vertical, 8)
        .background(.bar)
    }

    @ViewBuilder
    private var sectionContent: some View {
        switch section {
        case .headers: SummaryView(summary: models.summary)
        case .request: BodyView(model: models.request)
        case .response: BodyView(model: models.response)
        }
    }

    @ToolbarContentBuilder
    private var sectionToolbar: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            switch section {
            case .headers: CopyMenu(summary: models.summary)
            case .request: PrettyPrintToggle(model: models.request)
            case .response: PrettyPrintToggle(model: models.response)
            }
        }
    }
}

// MARK: - Headers

private struct SummaryView: View {
    let summary: Live<SummaryBridge>

    var body: some View {
        let snapshot = summary.snapshot
        if snapshot.isLoading {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            List {
                Section("General") { CodeText(text: snapshot.general) }
                headerSection("Request Headers", snapshot.requestHeaders)
                headerSection("Response Headers", snapshot.responseHeaders)
            }
            .listStyle(.insetGrouped)
        }
    }

    private func headerSection(_ title: String, _ headers: NSAttributedString) -> some View {
        Section(title) {
            if headers.length == 0 {
                Text("None").foregroundStyle(.secondary)
            } else {
                CodeText(text: headers)
            }
        }
    }
}

private struct CopyMenu: View {
    let summary: Live<SummaryBridge>

    @State private var copies = 0

    var body: some View {
        Menu {
            Button("Copy as cURL", systemImage: "terminal") {
                summary.bridge.exportCurl()
                copies += 1
            }
            Button("Copy as Text", systemImage: "doc.plaintext") {
                summary.bridge.exportText()
                copies += 1
            }
        } label: {
            Label("Copy", systemImage: "doc.on.doc")
        }
        .disabled(!summary.snapshot.canCopy)
        .sensoryFeedback(.success, trigger: copies)
    }
}

// MARK: - Bodies

private struct BodyView: View {
    let model: Live<BodyBridge>

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        content
            .onAppear { model.bridge.refreshTheme() }
            .onChange(of: colorScheme) { model.bridge.refreshTheme() }
    }

    @ViewBuilder
    private var content: some View {
        let snapshot = model.snapshot
        if snapshot.isLoading {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            switch snapshot.kind {
            case .text:
                ScrollView {
                    CodeText(text: snapshot.text ?? NSAttributedString())
                        .padding()
                }
            case .image:
                if let data = snapshot.image, let image = UIImage(data: data) {
                    ScrollView {
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFit()
                            .frame(maxWidth: image.size.width)
                            .padding()
                            .accessibilityLabel("Body image")
                    }
                } else {
                    ContentUnavailableView("Unable to Render Image", systemImage: "photo.badge.exclamationmark")
                }
            default:
                ContentUnavailableView("Empty Body", systemImage: "doc")
            }
        }
    }
}

private struct PrettyPrintToggle: View {
    let model: Live<BodyBridge>

    var body: some View {
        let option = model.snapshot.prettyPrint
        if option != .unavailable {
            Toggle(isOn: Binding(
                get: { option == .enabled },
                set: { model.bridge.setPrettyPrint(enabled: $0) }
            )) {
                Label("Pretty Print", systemImage: "curlybraces")
            }
            .toggleStyle(.button)
        }
    }
}
#endif
