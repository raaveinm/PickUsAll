package com.raaveinm.features.notification

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.dsl.module

fun desktopNotificationModule() = module {
    single { NotificationInbox() }
    single<NotificationService> {
        val osName: String = System.getProperty("os.name")
        when {
            osName.startsWith("Mac", ignoreCase = true) -> NativeBridgeNotificationService(get(), ::macHelperCommand)
            osName.startsWith("Windows", ignoreCase = true) -> NativeBridgeNotificationService(get(), ::windowsHelperCommand)
            else -> LinuxNotificationService(get())
        }
    }
}

/** JSON line protocol shared by the bundled macOS UserNotifications and Windows WinRT bridges. */
@Serializable
internal data class BridgeCommand(
    val requestId: Int,
    val operation: String,
    val id: String? = null,
    val notification: UserNotification? = null,
)

@Serializable
internal data class BridgeReply(
    val requestId: Int = 0,
    val success: Boolean = false,
    val permission: NotificationPermission = NotificationPermission.UNAVAILABLE,
    val activation: NotificationActivation? = null,
)

internal class NativeBridgeNotificationService(
    private val inbox: NotificationInbox,
    private val command: () -> List<String>,
) : NotificationService {
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex: Mutex = Mutex()
    private val sequence: AtomicInteger = AtomicInteger(0)
    private val pending: ConcurrentHashMap<Int, CompletableDeferred<BridgeReply>> = ConcurrentHashMap()
    @Volatile private var process: Process? = null
    override val activations: Flow<NotificationActivation> = inbox.activations

    private suspend fun request(
        operation: String,
        id: String? = null,
        notification: UserNotification? = null,
    ): BridgeReply = withContext(Dispatchers.IO) {
        val requestId: Int = sequence.incrementAndGet()
        val result: CompletableDeferred<BridgeReply> = CompletableDeferred()
        try {
            mutex.withLock {
                val bridge: Process = process?.takeIf { it.isAlive } ?: startBridge().also { process = it }
                pending[requestId] = result
                val writer: java.io.OutputStreamWriter = bridge.outputStream.writer(Charsets.UTF_8)
                writer.write(json.encodeToString(BridgeCommand(requestId, operation, id, notification)))
                writer.write("\n")
                writer.flush()
            }
            // Permission prompts may remain open while the person decides.
            withTimeout(if (operation == "requestPermission") 120_000L else 10_000L) { result.await() }
        } catch (_: TimeoutCancellationException) {
            BridgeReply()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            System.err.println("Notification bridge: ${error.message}")
            BridgeReply()
        } finally { pending.remove(requestId) }
    }

    private fun startBridge(): Process {
        val builder: ProcessBuilder = ProcessBuilder(command())
        builder.environment()["PICASSO_NOTIFICATION_LAUNCHER"] = ProcessHandle.current().info().command().orElse("")
        val bridge: Process = builder.start()
        scope.launch {
            try {
                bridge.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        val reply: BridgeReply = runCatching { json.decodeFromString<BridgeReply>(line) }.getOrNull()
                            ?: return@forEach
                        reply.activation?.let(inbox::activate)
                        pending[reply.requestId]?.complete(reply)
                    }
                }
            } finally {
                if (process === bridge) pending.values.forEach { it.complete(BridgeReply()) }
            }
        }
        scope.launch {
            bridge.errorStream.bufferedReader().useLines { lines -> lines.forEach { System.err.println("Notification bridge: $it") } }
        }
        return bridge
    }

    override suspend fun permission(): NotificationPermission = request("permission").permission
    override suspend fun requestPermission(): NotificationPermission = request("requestPermission").permission
    override suspend fun show(notification: UserNotification): Boolean = request("show", notification = notification).success
    override suspend fun remove(id: String) { request("remove", id = id) }
    override suspend fun removeAll() { request("removeAll") }
    override fun close() {
        process?.destroy()
        pending.values.forEach { it.complete(BridgeReply()) }
        scope.cancel()
    }
}

private fun macHelperCommand(): List<String> {
    val archive: ByteArray = checkNotNull(NotificationService::class.java.getResourceAsStream("/notification/macos-notifications.zip")) {
        "The packaged macOS notification bridge is missing"
    }.use { it.readBytes() }
    val digest: String = java.security.MessageDigest.getInstance("SHA-256").digest(archive)
        .joinToString("") { "%02x".format(it) }
    val root: File = File(System.getProperty("user.home"), "Library/Application Support/Picasso/notifications/$digest")
    val executable: File = root.resolve("PicassoNotifications.app/Contents/MacOS/PicassoNotifications")
    root.mkdirs()
    // A content-addressed bundle and cross-process lock avoid overwriting an executable used by another instance.
    java.io.RandomAccessFile(root.resolve("install.lock"), "rw").use { lockFile ->
        lockFile.channel.lock().use {
            if (!root.resolve("installed").isFile) {
                ZipInputStream(archive.inputStream()).use { zip ->
                    var entry: java.util.zip.ZipEntry? = zip.nextEntry
                    while (entry != null) {
                        val output: File = root.resolve(entry.name).canonicalFile
                        require(output.toPath().startsWith(root.canonicalFile.toPath()))
                        if (entry.isDirectory) output.mkdirs() else {
                            output.parentFile.mkdirs()
                            output.outputStream().use { zip.copyTo(it) }
                        }
                        entry = zip.nextEntry
                    }
                }
                check(executable.setExecutable(true, true))
                root.resolve("installed").writeText(digest)
            }
        }
    }
    return listOf(executable.absolutePath)
}

private fun windowsHelperCommand(): List<String> {
    val script: File = File.createTempFile("picasso-notifications-", ".ps1").apply { deleteOnExit() }
    val source: java.io.InputStream = checkNotNull(NotificationService::class.java.getResourceAsStream("/notification/windows.ps1"))
    // Windows PowerShell 5.1 needs a BOM for UTF-8 source files.
    source.use { script.writeText("\uFEFF" + it.reader(Charsets.UTF_8).readText(), Charsets.UTF_8) }
    val powershell: File = File(System.getenv("SystemRoot") ?: "C:\\Windows", "System32/WindowsPowerShell/v1.0/powershell.exe")
    return listOf(powershell.absolutePath, "-NoLogo", "-NoProfile", "-NonInteractive", "-File", script.absolutePath)
}
