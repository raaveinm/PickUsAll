# Notifications

`NotificationService` checks and requests permissions, shows and removes notifications, and buffers notification clicks. Register `androidNotificationModule(context)`, `iosNotificationModule()`, or `desktopNotificationModule()` in the platform's Koin entry point. The module has no dependencies on Room, chat, server sessions, or UI navigation.

## Message delivery

The [messaging runtime](../../core/application/src/commonMain/kotlin/com/raaveinm/picasso/data/sync) in `core:application` includes `ChatNotifications` and `MessagingRuntime`. The client stores incoming live messages before evaluating notification rules. It filters out the user's own messages and replays. History loads and catch-up sync never trigger notifications.

By default, notifications show the sender's name and the number of new messages in the current batch. To show the latest message text instead, enable previews under **Settings → Application**.

When you select a notification, the client checks the active server and account. If the conversation is missing from the local cache, the client waits for the live connection.

## Android background service

The visible activity starts `NotificationConnectionService` with `startService`. This private service returns `START_STICKY` and runs independently of the activity's task. The UI and service share the same connection runtime. After a sticky restart, the service can initialize the runtime even if Android passes a null intent.

The app requests `POST_NOTIFICATIONS` through the Activity Result API and declares `INTERNET` and `ACCESS_NETWORK_STATE`. It never calls `startForeground` or requests foreground service, boot, exact alarm, or battery exemption permissions.

Android background service limits, Doze, force stops, and vendor battery policies still apply. The OS may stop the service and delay delivery until the app or service runs again. The app does not schedule restart alarms.

## Platform integrations

The desktop integrations below apply to the JVM client. The native Qt client does not yet use this module.

- **Android** uses `NotificationManager` and immutable `PendingIntent` objects. Notification strings come from Android resources.
- **iOS** uses `UNUserNotificationCenter` and a retained delegate registered before Compose builds the UI.
- **macOS** uses a bundled Swift helper app that calls UserNotifications directly. Gradle compiles, signs, and packages the helper on macOS. Only the build machine needs Swift and Xcode. The JVM client extracts the helper and exchanges newline-delimited JSON over private standard input and output pipes. The helper uses the display name **Pick Us All** and requests its own notification permission. For release builds, set `-PnotificationSigningIdentity=...` and sign and notarize the main app with the matching identity.
- **Windows** uses a bundled PowerShell 5.1 bridge and the C# WinRT `ToastNotificationManager`. The bridge registers the app's display identity in `HKCU`, creates a Start menu shortcut with its AppUserModelID, and queues `Activated` events. It requires no additional PowerShell modules or network downloads. The bridge never interpolates notification content into shell commands. System policy may disable PowerShell or toast notifications.
- **Linux** uses GLib's `gdbus` to call `org.freedesktop.Notifications` on the session bus and monitor `ActionInvoked`. Install `gdbus` and a notification daemon. The desktop environment determines whether notifications persist and support click actions.

Desktop clicks work while the app and bridge are running, including when the app is in the system tray. Old notifications cannot launch a stopped desktop client. Android buffers clicks that start the app until the UI is ready. On Linux and Windows, `requestPermission` checks availability and system settings because neither platform provides a standard permission dialog equivalent to Apple's.

This module handles local notifications. APNs and FCM registration, push entitlements, and server push delivery are outside its scope. On iOS, a suspended WebSocket cannot receive new messages. The existing server protocol and `chat_ack` remain unchanged.

## Verification

Run these commands from the repository root. The iOS task requires macOS and Xcode.

```sh
./gradlew :features:notification:jvmTest :core:application:jvmTest :presentation:shared:jvmTest
./gradlew :features:notification:compileAndroidMain :androidApp:compileDebugKotlin :androidApp:processDebugMainManifest
./gradlew :features:notification:compileKotlinIosSimulatorArm64 :desktopApp:compileKotlin
```

Policy tests cover filtering, grouping, and replay. SQLite tests cover deduplication of stored messages, clicks that launch the app, and clicks for a previous session. Verify native delivery, permission revocation, notification clicks, process termination, and Doze on the relevant platforms and devices.
