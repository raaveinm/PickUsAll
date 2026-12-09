package com.raaveinm.picasso.data.sync

import com.raaveinm.core.database.dao.ChatDao
import com.raaveinm.core.database.dao.UserDao
import com.raaveinm.core.datastore.settings.ApplicationSettingsStore
import com.raaveinm.features.notification.*
import com.raaveinm.picasso.data.server.IncomingChat
import com.raaveinm.picasso.data.server.ServerContext
import com.raaveinm.picasso.data.server.ServerContextSource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getString
import pickusall.shared.generated.resources.Res
import pickusall.shared.generated.resources.notification_new_messages
import pickusall.shared.generated.resources.notification_unknown_sender

/** Receives only newly persisted live messages. Sync/history and acknowledgements never enter this path. */
class ChatNotifications(
    private val service: NotificationService,
    private val activeServer: ServerContextSource,
    private val chatDao: ChatDao,
    private val userDao: UserDao,
    private val connectionState: kotlinx.coroutines.flow.StateFlow<ConnectionState>,
    private val applicationSettings: ApplicationSettingsStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val mutex: Mutex = Mutex()
    private val policy: MessageNotificationPolicy = MessageNotificationPolicy()
    private var watcher: Job? = null
    private var notificationIdentity: Pair<Long, Long>? = null
    private var prepared: Boolean = false
    private val messages: Channel<Pair<ServerContext, IncomingChat>> = Channel(Channel.BUFFERED)
    private val foreground: kotlinx.coroutines.flow.MutableStateFlow<Boolean> = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun start() {
        if (watcher != null) return
        scope.launch {
            for ((context, incoming) in messages) {
                try { present(context, incoming) }
                catch (error: CancellationException) { throw error }
                catch (error: Exception) { println("ChatNotifications: ${error.message}") }
            }
        }
        watcher = scope.launch {
            activeServer.context.collect {
                mutex.withLock { prepareContext(activeServer.current()) }
            }
        }
    }

    private suspend fun prepareContext(context: ServerContext?) {
        val identity: Pair<Long, Long>? = context?.let { it.serverId to it.selfSteamId }
        if (!prepared || notificationIdentity != identity) {
            policy.clear()
            service.removeAll()
            notificationIdentity = identity
            prepared = true
        }
    }

    fun setForeground(value: Boolean) {
        val wasForeground: Boolean = foreground.value
        foreground.value = value
        if (value && !wasForeground) scope.launch {
            mutex.withLock { if (foreground.value) { policy.clear(); service.removeAll() } }
        }
    }

    suspend fun onIncoming(context: ServerContext, incoming: IncomingChat) { messages.send(context to incoming) }

    private suspend fun present(context: ServerContext, incoming: IncomingChat) = mutex.withLock {
        val senderId: Long = incoming.message.senderSteamId.toLongOrNull() ?: return@withLock
        val conversationId: Long = incoming.message.conversationId.toLongOrNull() ?: return@withLock
        if (activeServer.current() != context) return@withLock
        prepareContext(context)
        val target: NotificationTarget = NotificationTarget(context.serverId, context.selfSteamId, conversationId)
        val batch: NotificationBatch = policy.incoming(target, incoming.message.id, senderId, foreground.value)
            ?: return@withLock
        val sender: String = userDao.observeUser(senderId).first()?.personaName?.takeIf { it.isNotBlank() }
            ?: getString(Res.string.notification_unknown_sender)
        val body: String = if (applicationSettings.showMessageTextInNotifications.first()) {
            incoming.message.body
        } else {
            getString(Res.string.notification_new_messages, batch.count)
        }
        if (foreground.value || activeServer.current() != context) return@withLock
        service.show(UserNotification(batch.id, sender, body, target))
    }

    /** A stale account/server notification is dismissed without switching accounts or opening another user's data. */
    suspend fun activate(activation: NotificationActivation): Long? {
        mutex.withLock { policy.clear(activation.target); service.remove(activation.id) }
        // A cold Android click can arrive before cache preparation publishes ActiveServer.
        // Wait outside the policy lock: cache/sync and incoming notifications must remain free to progress.
        val context: ServerContext = withTimeoutOrNull(15_000L) {
            activeServer.context.first { it != null }
        } ?: return null
        if (context.serverId != activation.target.serverId || context.selfSteamId != activation.target.accountId) return null
        var localId: Long? = chatDao.localIdOf(context.serverId, activation.target.conversationId)
        if (localId == null) {
            withTimeoutOrNull(15_000L) { connectionState.first { it == ConnectionState.LIVE } }
            localId = chatDao.localIdOf(context.serverId, activation.target.conversationId)
        }
        return localId.takeIf { activeServer.current() == context }
    }
}
