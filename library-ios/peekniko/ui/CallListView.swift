#if DEBUG
import PeeknikoCore
import SwiftUI

struct CallListView: View {
    let list: Live<CallListBridge>
    @Binding var selection: String?
    let onClose: () -> Void

    @State private var query = ""
    @State private var isConfirmingClear = false

    private var snapshot: CallListSnapshot { list.snapshot }

    var body: some View {
        content
            .navigationTitle("Peekniko")
            .searchable(text: $query, prompt: "Search endpoints")
            .onChange(of: query) { _, query in list.bridge.search(query: query) }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Done", action: onClose)
                }
                ToolbarItemGroup(placement: .primaryAction) {
                    filterMenu
                    Button("Clear", systemImage: "trash", role: .destructive) {
                        isConfirmingClear = true
                    }
                    .disabled(!snapshot.canClearCalls)
                }
            }
            .confirmationDialog(
                "Clear all network calls?",
                isPresented: $isConfirmingClear,
                titleVisibility: .visible
            ) {
                Button("Clear All Calls", role: .destructive) {
                    selection = nil
                    list.bridge.clearCalls()
                }
            } message: {
                Text("All captured network calls will be deleted. This cannot be undone.")
            }
    }

    @ViewBuilder
    private var content: some View {
        if snapshot.isLoading {
            ProgressView()
        } else if snapshot.calls.isEmpty {
            if snapshot.showFilteredEmptyState {
                ContentUnavailableView {
                    Label("No Matching Calls", systemImage: "line.3.horizontal.decrease.circle")
                } description: {
                    Text("Change or clear the filters to see captured calls.")
                } actions: {
                    if snapshot.methodFilter != nil || snapshot.statusFilter != nil {
                        Button("Clear Filters") { list.bridge.clearFilters() }
                    }
                }
            } else {
                ContentUnavailableView(
                    "No Network Calls",
                    systemImage: "network",
                    description: Text("Make a request to see it here.")
                )
            }
        } else {
            List(snapshot.calls, id: \.callId, selection: $selection) { call in
                CallRow(call: call)
            }
            .listStyle(.plain)
        }
    }

    private var filterMenu: some View {
        Menu {
            Picker("Method", selection: methodFilter) {
                Text("All Methods").tag(String?.none)
                ForEach(list.bridge.methods, id: \.self) { method in
                    Text(method).tag(String?.some(method))
                }
            }
            .pickerStyle(.menu)

            Picker("Status", selection: statusFilter) {
                Text("All Statuses").tag(CallStatusOption?.none)
                Text("Success (2xx)").tag(CallStatusOption?.some(.success))
                Text("Non-success (non-2xx)").tag(CallStatusOption?.some(.nonSuccess))
                Text("Request Exceptions").tag(CallStatusOption?.some(.exception))
            }
            .pickerStyle(.menu)

            if snapshot.methodFilter != nil || snapshot.statusFilter != nil {
                Divider()
                Button("Clear Filters", systemImage: "xmark.circle") {
                    list.bridge.clearFilters()
                    query = ""
                }
            }
        } label: {
            Label(
                "Filters",
                systemImage: snapshot.hasActiveFilters
                    ? "line.3.horizontal.decrease.circle.fill"
                    : "line.3.horizontal.decrease.circle"
            )
        }
    }

    private var methodFilter: Binding<String?> {
        Binding(get: { snapshot.methodFilter }, set: { list.bridge.filterByMethod(method: $0) })
    }

    private var statusFilter: Binding<CallStatusOption?> {
        Binding(get: { snapshot.statusFilter }, set: { list.bridge.filterByStatus(status: $0) })
    }
}

private struct CallRow: View {
    let call: CallRowSnapshot

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(call.method)
                        .font(.caption.weight(.semibold).monospaced())
                        .foregroundStyle(.secondary)
                    Text(call.path)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
                Text(call.subtitle)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
            StatusView(call: call)
        }
        .accessibilityElement(children: .combine)
    }
}

private struct StatusView: View {
    let call: CallRowSnapshot

    var body: some View {
        switch call.statusKind {
        case .pending:
            ProgressView()
                .controlSize(.small)
                .accessibilityLabel("Pending")
        case .error:
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(.red)
                .accessibilityLabel("Request failed")
        case .success:
            code.foregroundStyle(.green)
        default:
            code.foregroundStyle(call.statusText.hasPrefix("5") ? .red : .orange)
        }
    }

    private var code: some View {
        Text(call.statusText)
            .font(.subheadline.weight(.semibold).monospacedDigit())
    }
}
#endif
