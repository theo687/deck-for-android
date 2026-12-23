import BackgroundTasks
import QuickLook
import SafariServices
import Shared
import UIKit
import UserNotifications
import WidgetKit

/// Apple-Frameworks für die gemeinsame App. Aufrufe kommen aus Kotlin auf dem Hauptthread.
final class DeckHost: NSObject, IosHost, QLPreviewControllerDataSource {
    static let refreshTask = "de.theo687.deck.refresh"

    weak var root: RootViewController?
    private var previewURL: URL?
    private var refreshMinutes: Int?

    private var topController: UIViewController? {
        var top: UIViewController? = root
        while let next = top?.presentedViewController, !next.isBeingDismissed { top = next }
        return top
    }

    func credentials(slot: Int32) -> CredentialStorage { KeychainCredentials(slot: Int(slot)) }

    func openUrl(url: String) {
        guard let target = URL(string: url) else { return }
        if target.scheme == "https" || target.scheme == "http" {
            topController?.present(SFSafariViewController(url: target), animated: true)
        } else {
            UIApplication.shared.open(target)
        }
    }

    func closeBrowser() {
        if let browser = topController as? SFSafariViewController {
            browser.dismiss(animated: true)
        }
    }

    func attachmentDirectory() -> String {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("attachments", isDirectory: true)
        try? FileManager.default.removeItem(at: dir)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.path
    }

    func previewFile(path: String) {
        previewURL = URL(fileURLWithPath: path)
        let preview = QLPreviewController()
        preview.dataSource = self
        topController?.present(preview, animated: true)
    }

    func setDarkStatusBarIcons(dark: Bool) {
        root?.setDarkStatusBarIcons(dark)
    }

    func notificationPermission(result: @escaping (KotlinBoolean) -> Void) {
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            let allowed = settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional
            DispatchQueue.main.async { result(KotlinBoolean(bool: allowed)) }
        }
    }

    func requestNotificationPermission(result: @escaping (KotlinBoolean) -> Void) {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            DispatchQueue.main.async { result(KotlinBoolean(bool: granted)) }
        }
    }

    func openNotificationSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }

    func showNotification(title: String, body: String) {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        // Feste Kennung: eine neue Sammelmeldung ersetzt die alte.
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "changes", content: content, trigger: nil))
    }

    func scheduleRefresh(enabled: Bool, intervalMinutes: Int32) {
        refreshMinutes = enabled ? Int(intervalMinutes) : nil
        if enabled {
            submitRefresh()
        } else {
            BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: Self.refreshTask)
        }
    }

    func submitRefresh() {
        guard let minutes = refreshMinutes else { return }
        let request = BGAppRefreshTaskRequest(identifier: Self.refreshTask)
        request.earliestBeginDate = Date(timeIntervalSinceNow: Double(minutes) * 60)
        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            NSLog("Hintergrundabgleich nicht planbar: %@", error.localizedDescription)
        }
    }

    func updateWidget(json: String) {
        guard let file = AppGroup.snapshotFile else { return }
        do {
            try json.write(to: file, atomically: true, encoding: .utf8)
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            NSLog("Widget-Stand nicht geschrieben: %@", error.localizedDescription)
        }
    }

    func numberOfPreviewItems(in controller: QLPreviewController) -> Int { previewURL == nil ? 0 : 1 }

    func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
        previewURL! as NSURL
    }
}
