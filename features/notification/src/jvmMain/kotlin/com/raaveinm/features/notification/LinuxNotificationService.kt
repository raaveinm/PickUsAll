package com.raaveinm.features.notification

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow

private const val DBUS_SERVICE: String = "org.freedesktop.Notifications"
private const val DBUS_PATH: String = "/org/freedesktop/Notifications"

/** Uses GLib's D-Bus client directly, including the ActionInvoked signal; never uses a shell or tray balloons. */
internal class LinuxNotificationService(private val inbox: NotificationInbox) : NotificationService {
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notifications: ConcurrentHashMap<String, Pair<String, NotificationTarget>> = ConcurrentHashMap()
    private var monitor: Process? = null
    private var supportsBodyMarkup: Boolean = false
    override val activations: Flow<NotificationActivation> = inbox.activations

    private fun call(method: String, vararg arguments: String): String {
        val process: Process = ProcessBuilder(
            listOf("gdbus", "call", "--session", "--dest", DBUS_SERVICE, "--object-path", DBUS_PATH,
                "--method", "$DBUS_SERVICE.$method", "--") + arguments
        ).redirectErrorStream(true).start()
        if (!process.waitFor(5L, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("Notification D-Bus call timed out")
        }
        val output: String = process.inputStream.bufferedReader().readText()
        check(process.exitValue() == 0) { output }
        return output
    }

    override suspend fun permission(): NotificationPermission = withContext(Dispatchers.IO) {
        runCatching { call("GetCapabilities"); NotificationPermission.GRANTED }
            .getOrDefault(NotificationPermission.UNAVAILABLE)
    }

    override suspend fun requestPermission(): NotificationPermission = permission() // No standard per-app permission prompt on D-Bus.

    @Synchronized
    private fun ensureMonitor() {
        if (monitor?.isAlive == true) return
        supportsBodyMarkup = call("GetCapabilities").contains("'body-markup'")
        val process: Process = ProcessBuilder(
            "gdbus", "monitor", "--session", "--dest", DBUS_SERVICE, "--object-path", DBUS_PATH,
        ).redirectErrorStream(true).start()
        monitor = process
        scope.launch {
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val match: MatchResult = Regex("ActionInvoked \\(uint32 ([0-9]+), ['\"]default['\"]\\)").find(line)
                        ?: return@forEach
                    val entry: Map.Entry<String, Pair<String, NotificationTarget>> = notifications.entries
                        .firstOrNull { it.value.first == match.groupValues[1] } ?: return@forEach
                    inbox.activate(NotificationActivation(entry.key, entry.value.second))
                }
            }
        }
    }

    // gdbus parses string arguments as GVariant, and the notification daemon may parse body markup.
    private fun variantString(value: String): String = "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\u0000", "\uFFFD") + "\""

    override suspend fun show(notification: UserNotification): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ensureMonitor()
            val previousId: String = notifications[notification.id]?.first ?: "0"
            val body: String = if (supportsBodyMarkup) {
                notification.body.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            } else {
                notification.body
            }
            val response: String = call(
                "Notify", "Pick Us All", previousId, "", variantString(notification.title), variantString(body),
                "['default', '']", "{'desktop-entry': <'com.raaveinm.picasso'>, 'category': <'im.received'>}", "-1",
            )
            val nativeId: String = checkNotNull(Regex("uint32 ([0-9]+)").find(response)).groupValues[1]
            notifications[notification.id] = nativeId to notification.target
            true
        }.getOrElse { System.err.println("Notification D-Bus: ${it.message}"); false }
    }

    override suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        notifications.remove(id)?.let { runCatching { call("CloseNotification", it.first) } }
        Unit
    }

    override suspend fun removeAll() { notifications.keys.toList().forEach { remove(it) } }
    override fun close() { monitor?.destroy(); scope.cancel() }
}
