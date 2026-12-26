# Notifications

`NotificationService` provides permission checks/requests, show, remove, removeAll and a buffered click stream.
Register `androidNotificationModule(context)`, `iosNotificationModule()` or `desktopNotificationModule()` in the
platform Koin entry point. The module does not depend on Room, chat, server sessions or UI navigation.

`shared` owns `ChatNotifications` and `MessagingRuntime`: new live messages are stored first, own/replayed messages
are filtered. By default the local notification shows the sender name and the count of new messages in the
current runtime batch. Settings → Application can show the latest message text instead of the count.
History and catch-up sync never generate notifications. Clicks verify the active server and account, then
wait for the live connection if the conversation is missing from the local cache.

## Android

`NotificationConnectionService` is a regular started service and returns `START_STICKY`. The visible Activity starts
it with `startService`; it never calls `startForeground`. UI and service acquire the same connection runtime.
The service is private, stays independent of the task, and can initialize the runtime after a sticky null-Intent restart.
Permissions are POST_NOTIFICATIONS (requested through Activity Results), INTERNET and ACCESS_NETWORK_STATE.
No foreground-service, boot, exact-alarm, or battery-exemption permissions are requested.

This does not bypass Android's background-service limits, Doze, force-stop or vendor battery policies. The OS may
stop the service and delay receipt until the app/service runs again. There is deliberately no restart alarm loop.

## Native delivery

- Android: NotificationManager and immutable PendingIntent; strings are in Android resources.
- iOS: UNUserNotificationCenter and a retained delegate, registered before Compose UI construction.
- macOS: a small bundled Swift .app talks directly to UserNotifications. Gradle compiles/signs/packages it on macOS;
  Swift/Xcode is needed on the build machine only. The installed JVM extracts the helper, which uses JSON lines over
  private stdin/stdout pipes. The helper has the display name Pick Us All and its own notification permission.
  Release builds can set `-PnotificationSigningIdentity=...`; sign/notarize the main app with the matching release identity.
- Windows: the bundled PowerShell 5.1 bridge uses C# WinRT ToastNotificationManager, registers the application display
  identity in HKCU and a Start-menu shortcut with its AppUserModelID, and forwards Activated events through a queue. No PowerShell modules, network downloads, or shell
  interpolation of notification content are used. System policy can disable PowerShell/toasts.
- Linux: GLib `gdbus` calls `org.freedesktop.Notifications` on the session bus and monitors ActionInvoked. Requires
  gdbus and a notification daemon; persistence and click actions depend on the desktop's advertised capabilities.

Desktop clicks are supported while the app and bridge are running, including when the window is in the tray.
Desktop cold-launch activation from old notifications is not registered. Android cold clicks are buffered for the UI.
Linux/Windows have no standard notification permission dialog equivalent to Apple's; requestPermission checks availability/settings.

This is local notification infrastructure. APNs/FCM registration, entitlements and server push delivery are not configured here;
iOS cannot receive new chat messages over a suspended WebSocket. The existing server/chat protocol and chat_ack are unchanged.

## Verification

`./gradlew :features:notification:jvmTest :features:notification:compileAndroidMain
:features:notification:compileKotlinIosSimulatorArm64 :shared:jvmTest :desktopApp:compileKotlin
:androidApp:compileDebugKotlin :androidApp:processDebugMainManifest`

The policy tests cover filtering, grouping and replay; SQLite tests cover persisted-frame deduplication and cold/stale clicks.
Native UI delivery, revocation, notification click, process death and Doze must also be exercised on their respective OS/device.
