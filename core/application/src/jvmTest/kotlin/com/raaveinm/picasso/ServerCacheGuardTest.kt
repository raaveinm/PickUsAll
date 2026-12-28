package com.raaveinm.picasso

//
// Created by Kirill "Raaveinm" on 10/26/26.
//

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.raaveinm.core.database.PicassoDatabase
import com.raaveinm.core.database.entities.chat.MessageData
import com.raaveinm.core.database.entities.chat.ServerConversation
import com.raaveinm.core.database.entities.chat.ServerMessage
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.core.datastore.auth.createSettingsDataStore
import com.raaveinm.core.datastore.settings.ServerSettingsStore
import com.raaveinm.core.model.chat.MessageStatus
import com.raaveinm.picasso.data.repository.ChatRepository
import com.raaveinm.picasso.data.server.ChatEnvelope
import com.raaveinm.picasso.data.server.ChatTransport
import com.raaveinm.picasso.data.server.ConversationsApi
import com.raaveinm.picasso.data.server.ServerContext
import com.raaveinm.picasso.data.server.ServerContextSource
import com.raaveinm.picasso.data.sync.ServerCacheGuard
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * Switching the selected server must close the old connection, wipe the old server's chat
 * data, and only then declare the cache ready for the new one. Real Room (the wipe has to
 * get past the foreign keys) and a real settings DataStore (the cache owner is persisted).
 */
class ServerCacheGuardTest {
    private val self = 100L
    private val friend = 200L

    private val dbFile: File = File.createTempFile("picasso-guard-test", ".db")
    private var db = openDatabase()

    private fun openDatabase(): PicassoDatabase = Room.databaseBuilder<PicassoDatabase>(name = dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val settingsFile: File = File.createTempFile("picasso-guard-settings", ".preferences_pb").also { it.delete() }
    private val settings = ServerSettingsStore(createSettingsDataStore { settingsFile.absolutePath })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val selected = MutableStateFlow<Long?>(1L)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        db.close()
        dbFile.delete()
        settingsFile.delete()
    }

    private fun guard(awaitIdle: suspend () -> Unit = {}) = ServerCacheGuard(
        selectedServerId = selected,
        settings = settings,
        accountDao = db.getAccountDao(),
        awaitIdle = awaitIdle,
        scope = scope
    )

    private suspend fun seedServersAndChat() {
        db.getServerDao().addServer(Servers(id = 1, url = "one.invalid", name = "one", added = 0))
        db.getServerDao().addServer(Servers(id = 2, url = "two.invalid", name = "two", added = 0))
        db.getChatDao().upsertServerConversation(
            1L,
            ServerConversation(remoteId = 10, isDm = true, name = null, members = listOf(self, friend), writable = true),
            self
        )
    }

    private suspend fun conversationsOfServerOne(): Int = db.getChatDao().observeChats().first().size

    @Test
    fun `the cache that already belongs to the selected server is left alone`() = runBlocking {
        seedServersAndChat()
        settings.markCacheOwner(1L)
        val guard = guard()

        guard.start()
        withTimeout(5_000) { guard.readyFor.first { it == 1L } }

        assertEquals(1, conversationsOfServerOne())
    }

    @Test
    fun `switching waits for the old connection, wipes its data and then reports the new server`() = runBlocking {
        seedServersAndChat()
        settings.markCacheOwner(1L)
        val connectionClosed = CompletableDeferred<Unit>()
        val guard = guard(awaitIdle = { connectionClosed.await() })
        guard.start()
        withTimeout(5_000) { guard.readyFor.first { it == 1L } }

        selected.value = 2L
        withTimeout(5_000) { guard.readyFor.first { it == null } }       // not ready for 1 any more, not yet for 2
        delay(200)
        assertNull(guard.readyFor.value)                                  // still waiting on the old connection
        assertEquals(1, conversationsOfServerOne())                       // nothing wiped under a live connection

        connectionClosed.complete(Unit)
        withTimeout(5_000) { guard.readyFor.first { it == 2L } }

        assertEquals(0, conversationsOfServerOne())
        assertEquals(2L, settings.settings.first().cachedServerId)
    }

    @Test
    fun `unsent messages survive switching to a signed out server and reopening the database`() = runBlocking {
        seedServersAndChat()
        settings.markCacheOwner(1L)
        val original = checkNotNull(db.getChatDao().localIdOf(1L, 10L))
        db.getChatDao().insertMessage(MessageData(
            conversationId = original, senderSteamId = self, textMessage = "queued",
            timestamp = 1L, status = MessageStatus.PENDING, clientMessageId = "queued-id"
        ))
        db.getChatDao().insertMessage(MessageData(
            conversationId = original, senderSteamId = self, textMessage = "failed",
            timestamp = 2L, status = MessageStatus.FAILED, clientMessageId = "failed-id"
        ))
        db.getChatDao().applyServerMessages(original, listOf(ServerMessage(11L, self, "sent-id", "sent", 3L)))

        val guard = guard()
        guard.start()
        withTimeout(5_000) { guard.readyFor.first { it == 1L } }
        selected.value = 2L
        withTimeout(5_000) { guard.readyFor.first { it == 2L } }
        db.getAccountDao().wipeAccountData(signedOutServerId = 2L)

        db.close()
        db = openDatabase()
        val chat = db.getChatDao()
        assertTrue(chat.observeChats().first().isEmpty())
        val conversation = ServerConversation(10L, true, null, listOf(self, friend), true)
        chat.upsertServerConversation(2L, conversation, self)
        assertTrue(chat.getPendingOutgoing(2L, self).isEmpty())

        chat.upsertServerConversation(1L, conversation, friend)
        assertTrue(chat.getPendingOutgoing(1L, friend).isEmpty())
        val restored = chat.upsertServerConversation(1L, conversation, self)
        assertEquals("queued-id", chat.getPendingOutgoing(1L, self).single().clientMessageId)
        assertEquals(MessageStatus.FAILED, chat.findByClientMessageId("failed-id")?.status)
        assertNull(chat.findByClientMessageId("sent-id"))

        val source = object : ServerContextSource {
            override val context = MutableStateFlow<ServerContext?>(null)
        }
        val context = ServerContext(1L, "http://one.invalid", "ws://one.invalid/ws", "one", self)
        val sent = mutableListOf<Pair<ServerContext, ChatEnvelope>>()
        val transport = object : ChatTransport {
            override val isConnected = MutableStateFlow(true)
            override val frames = emptyFlow<ChatEnvelope>()
            override suspend fun awaitSubscriber() = Unit
            override suspend fun connect(context: ServerContext) = Unit
            override suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean {
                sent += context to envelope
                return true
            }
            override fun close() = Unit
        }
        HttpClient(OkHttp).use { http ->
            val repository = ChatRepository(chat, db.getServerDao(), source, ConversationsApi(http), transport)
            repository.resendPending(context.copy(serverId = 2L))
            repository.resendPending(context.copy(selfSteamId = friend))
            assertTrue(sent.isEmpty())

            repository.resendPending(context)
            val (target, envelope) = sent.single()
            assertEquals(context, target)
            assertEquals("queued-id", envelope.chatMessage?.clientMessageId)
            assertEquals("10", envelope.chatMessage?.conversationId)

            // Sync can reconcile a message whose acknowledgement was missed before switching.
            chat.applyServerMessages(restored, listOf(ServerMessage(12L, self, "queued-id", "queued", 4L)))
            repository.resendPending(context)
            assertEquals(1, sent.size)
        }
        assertEquals(2, chat.countMessages(restored))
    }

    @Test
    fun `a cache with no known owner is wiped before the first connection`() = runBlocking {
        seedServersAndChat()                                              // cachedServerId was never recorded
        val guard = guard()

        guard.start()
        withTimeout(5_000) { guard.readyFor.first { it == 1L } }

        assertEquals(0, conversationsOfServerOne())
        assertEquals(1L, settings.settings.first().cachedServerId)
    }

    @Test
    fun `nothing selected means nothing is ready`() = runBlocking {
        selected.value = null
        val guard = guard()

        guard.start()
        delay(200)

        assertNull(guard.readyFor.value)
        assertTrue(conversationsOfServerOne() == 0)
    }
}
