import Foundation

/// Gemeinsamer Ordner von App und Widget.
enum AppGroup {
    private static let base = "group.de.theo687.deck"

    /// Beim Signieren mit SideStore bekommt die Gruppe die Team-ID angehängt; der echte Name steht in `ALTAppGroups`.
    private static var identifier: String {
        let renamed = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String]
        return renamed?.first { $0.hasPrefix(base) } ?? base
    }

    static var snapshotFile: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: identifier)?
            .appendingPathComponent("widget.json")
    }
}
