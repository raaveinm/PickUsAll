package com.raaveinm.picasso

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.raaveinm.core.database.PicassoDatabase
import com.raaveinm.core.database.entities.chat.ServerConversation
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.core.datastore.auth.createSettingsDataStore
import com.raaveinm.core.datastore.settings.ApplicationSettingsStore
import com.raaveinm.features.notification.*
import com.raaveinm.picasso.data.repository.ChatRepository
import com.raaveinm.picasso.data.server.*
import com.raaveinm.picasso.data.sync.ChatNotifications
import com.raaveinm.picasso.data.sync.ConnectionState
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import kotlin.test.*

class ChatNotificationDeliveryTest {
    private val dbFile: File = File.createTempFile("picasso-notification-test", ".db")
    private val db: PicassoDatabase = Room.databaseBuilder<PicassoDatabase>(name = dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val context: ServerContext = ServerContext(1L, "http://test.invalid", "ws://test.invalid/ws", "test", 42L)
    private val active: MutableStateFlow<ServerContext?> = MutableStateFlow(context)
    private val source: ServerContextSource = object : ServerContextSource {
        override val context: Flow<ServerContext?> = active
    }
    private val http: HttpClient = HttpClient(OkHttp)
    private val socket: ChatTransport = object : ChatTransport {
        override val isConnected: StateFlow<Boolean> = MutableStateFlow(false)
        override val frames: Flow<ChatEnvelope> = emptyFlow()
        override suspend fun awaitSubscriber() = Unit
        override suspend fun connect(context: ServerContext) = Unit
        override suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean = false
        override fun close() = Unit
    }
    private val repository: ChatRepository = ChatRepository(db.getChatDao(), db.getServerDao(), source, ConversationsApi(http), socket)
    private val service: RecordingNotifications = RecordingNotifications()
    private val state: MutableStateFlow<ConnectionState> = MutableStateFlow(ConnectionState.SYNCING)
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settingsFile: File = File.createTempFile("picasso-notification", ".preferences_pb").also { it.delete() }
    private val settings: ApplicationSettingsStore = ApplicationSettingsStore(
        createSettingsDataStore { settingsFile.absolutePath }
    )
    private val notifications: ChatNotifications =
        ChatNotifications(service, source, db.getChatDao(), db.getUserDao(), state, settings, object : com.raaveinm.picasso.data.sync.NotificationStrings {
            override suspend fun unknownSender() = "Unknown"
            override suspend fun newMessages(count: Int) = "New messages: $count"
        }, scope)
    private val message: WireMessage = WireMessage("100", "80", "99", "client-100", "private body", 1_000L)

    @BeforeTest
    fun seed() = runBlocking {
        db.getServerDao().addServer(Servers(1L, "test.invalid", "test", 0L))
    }

    private suspend fun addConversation(): Long = db.getChatDao().upsertServerConversation(
        1L, ServerConversation(80L, true, null, listOf(42L, 99L), true), 42L,
    )

    @AfterTest
    fun close() = runBlocking { scope.coroutineContext[Job]?.cancelAndJoin(); http.close(); db.close(); dbFile.delete(); settingsFile.delete(); Unit }

    @Test
    fun onlyTheFirstLiveDeliveryIsEligibleForANotification() = runBlocking {
        val localId: Long = addConversation()
        assertEquals(localId, repository.onIncoming(context, IncomingChat(message)))
        assertNull(repository.onIncoming(context, IncomingChat(message)))
        assertEquals(100L, db.getChatDao().findByRemoteId(localId, 100L)?.remoteId)
    }

    @Test
    fun messagesAlreadyStoredBySyncDoNotNotifyWhenTheirQueuedLiveFrameArrives() = runBlocking {
        addConversation()
        repository.onAck(context, ChatAck(clientMessageId = message.clientMessageId, message = message))
        assertNull(repository.onIncoming(context, IncomingChat(message)))
    }

    @Test
    fun livePresentationContainsMetadataAndCountWithoutTheMessageBody() = runBlocking {
        addConversation()
        notifications.start()
        notifications.setForeground(false)
        val incoming: IncomingChat = IncomingChat(message)
        assertNotNull(repository.onIncoming(context, incoming))
        notifications.onIncoming(context, incoming)
        val shown: UserNotification = withTimeout(5_000L) { service.shown.first { it.isNotEmpty() }.single() }
        assertEquals(NotificationTarget(1L, 42L, 80L), shown.target)
        assertFalse(shown.body.contains(message.body))
        assertTrue(shown.body.contains("1"))
    }

    @Test
    fun changesToPreviewSettingsApplyToTheNextLiveMessage() = runBlocking {
        addConversation()
        notifications.start()
        settings.setShowMessageTextInNotifications(true)
        val incoming: IncomingChat = IncomingChat(message)
        assertNotNull(repository.onIncoming(context, incoming))
        notifications.onIncoming(context, incoming)
        val preview = withTimeout(5_000L) { service.shown.first { it.size == 1 }.single() }
        assertEquals(message.body, preview.body)

        settings.setShowMessageTextInNotifications(false)
        val next = IncomingChat(message.copy(id = "101", clientMessageId = "client-101"))
        assertNotNull(repository.onIncoming(context, next))
        notifications.onIncoming(context, next)
        val privateNotification = withTimeout(5_000L) { service.shown.first { it.size == 2 }.last() }
        assertEquals(preview.id, privateNotification.id)
        assertFalse(privateNotification.body.contains(message.body))
        assertTrue(privateNotification.body.contains("2"))
    }

    @Test
    fun coldClickWaitsForContextAndSyncThenResolvesTheRemoteConversationId() = runBlocking {
        active.value = null
        val activation: NotificationActivation = NotificationActivation("chat:1:42:80", NotificationTarget(1L, 42L, 80L))
        val clicked: Deferred<Long?> = async { notifications.activate(activation) }
        yield()
        assertFalse(clicked.isCompleted)
        active.value = context
        val localId: Long = addConversation()
        state.value = ConnectionState.LIVE
        assertEquals(localId, withTimeout(5_000L) { clicked.await() })
        assertEquals(listOf(activation.id), service.removed)
    }

    @Test
    fun previousAccountsNotificationCannotOpenTheCurrentAccountsConversation() = runBlocking {
        addConversation()
        assertNull(notifications.activate(NotificationActivation("old", NotificationTarget(1L, 7L, 80L))))
    }

    private class RecordingNotifications : NotificationService {
        val removed: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList()
        val shown: MutableStateFlow<List<UserNotification>> = MutableStateFlow(emptyList())
        override val activations: Flow<NotificationActivation> = emptyFlow()
        override suspend fun permission(): NotificationPermission = NotificationPermission.GRANTED
        override suspend fun requestPermission(): NotificationPermission = NotificationPermission.GRANTED
        override suspend fun show(notification: UserNotification): Boolean {
            shown.value = shown.value + notification
            return true
        }
        override suspend fun remove(id: String) { removed.add(id) }
        override suspend fun removeAll() = Unit
        override fun close() = Unit
    }
}
