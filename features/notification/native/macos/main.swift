import Cocoa
import UserNotifications

// A bundled, persistent native bridge. Only JSON travels over stdin/stdout; no message is shell code.
final class NotificationBridge: NSObject, UNUserNotificationCenterDelegate {
    private let center: UNUserNotificationCenter = UNUserNotificationCenter.current()
    private let outputLock: NSLock = NSLock()

    override init() {
        super.init()
        center.delegate = self
    }

    func emit(_ value: [String: Any]) {
        guard let data: Data = try? JSONSerialization.data(withJSONObject: value),
              let text: String = String(data: data, encoding: .utf8) else { return }
        outputLock.lock()
        defer { outputLock.unlock() }
        FileHandle.standardOutput.write(Data((text + "\n").utf8))
    }

    private func permissionName(_ status: UNAuthorizationStatus) -> String {
        switch status {
        case .authorized, .provisional: return "GRANTED"
        case .notDetermined: return "NOT_DETERMINED"
        default: return "DENIED"
        }
    }

    func handle(_ command: [String: Any]) {
        guard let requestId: Int = command["requestId"] as? Int,
              let operation: String = command["operation"] as? String else { return }
        func reply(_ success: Bool, permission: String = "GRANTED") {
            emit(["requestId": requestId, "success": success, "permission": permission])
        }
        switch operation {
        case "permission":
            center.getNotificationSettings { settings in reply(true, permission: self.permissionName(settings.authorizationStatus)) }
        case "requestPermission":
            center.requestAuthorization(options: [.alert, .sound]) { granted, error in
                reply(error == nil, permission: granted ? "GRANTED" : "DENIED")
            }
        case "show":
            guard let notification: [String: Any] = command["notification"] as? [String: Any],
                  let id: String = notification["id"] as? String,
                  let title: String = notification["title"] as? String,
                  let body: String = notification["body"] as? String,
                  let target: [String: Any] = notification["target"] as? [String: Any] else { reply(false); return }
            let content: UNMutableNotificationContent = UNMutableNotificationContent()
            content.title = title
            content.body = body
            content.threadIdentifier = id
            content.sound = .default
            content.userInfo = ["id": id, "target": target]
            center.add(UNNotificationRequest(identifier: id, content: content, trigger: nil)) { error in reply(error == nil) }
        case "remove":
            if let id: String = command["id"] as? String {
                center.removePendingNotificationRequests(withIdentifiers: [id])
                center.removeDeliveredNotifications(withIdentifiers: [id])
            }
            reply(true)
        case "removeAll":
            center.removeAllPendingNotificationRequests()
            center.removeAllDeliveredNotifications()
            reply(true)
        default: reply(false)
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        if response.actionIdentifier != UNNotificationDismissActionIdentifier,
           let id: String = response.notification.request.content.userInfo["id"] as? String,
           let target: [String: Any] = response.notification.request.content.userInfo["target"] as? [String: Any] {
            emit(["activation": ["id": id, "target": target]])
        }
        completionHandler()
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) { completionHandler([.banner, .list, .sound]) }
}

let bridge: NotificationBridge = NotificationBridge()
let application: NSApplication = NSApplication.shared
application.setActivationPolicy(.accessory)
DispatchQueue.global(qos: .utility).async {
    while let line: String = readLine() {
        guard let data: Data = line.data(using: .utf8),
              let command: [String: Any] = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { continue }
        DispatchQueue.main.async { bridge.handle(command) }
    }
    DispatchQueue.main.async { application.terminate(nil) }
}
application.run()
