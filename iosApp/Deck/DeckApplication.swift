import Shared
import SwiftUI

@main
struct DeckApplication: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            // Compose kümmert sich selbst um sichere Bereiche und Tastatur.
            RootView().ignoresSafeArea()
        }
        .onChange(of: scenePhase) { phase in
            if phase == .background {
                AppServices.host.submitRefresh()
                AppServices.shared.publishWidget()
            }
        }
        .backgroundTask(.appRefresh(DeckHost.refreshTask)) {
            await backgroundRefresh()
        }
    }
}

@MainActor
private final class Cancellation {
    var action: (() -> Void)?
}

@MainActor
private func backgroundRefresh() async {
    let cancellation = Cancellation()
    await withTaskCancellationHandler {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            cancellation.action = AppServices.shared.backgroundRefresh { _ in continuation.resume() }
        }
    } onCancel: {
        Task { @MainActor in cancellation.action?() }
    }
}

private struct RootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> RootViewController { RootViewController() }
    func updateUIViewController(_ controller: RootViewController, context: Context) {}
}

/// Eine App-weite Instanz der gemeinsamen Logik samt Swift-Diensten.
enum AppServices {
    static let host = DeckHost()
    static let shared: DeckIos = {
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: support, withIntermediateDirectories: true)
        return DeckIos(
            host: host,
            settingsStore: DefaultsStore(prefix: "settings."),
            metaStore: DefaultsStore(prefix: "meta."),
            databasePath: support.appendingPathComponent("deck.db").path
        )
    }()
}
