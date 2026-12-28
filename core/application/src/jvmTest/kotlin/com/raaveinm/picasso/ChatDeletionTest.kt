package com.raaveinm.picasso

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.raaveinm.core.database.PicassoDatabase
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.picasso.data.repository.ChatRepository
import com.raaveinm.picasso.data.server.ChatEnvelope
import com.raaveinm.picasso.data.server.ChatTransport
import com.raaveinm.picasso.data.server.ConversationsApi
import com.raaveinm.picasso.data.server.ServerContext
import com.raaveinm.picasso.data.server.ServerContextSource
import com.raaveinm.picasso.data.server.WireConversation
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatDeletionTest {
    @Test
    fun `delete uses the server id and only purges after confirmation`() = runBlocking {
        val context = ServerContext(1L, "http://test.invalid", "ws://test.invalid/ws", "token", 100L)
        val source = object : ServerContextSource {
            override val context: Flow<ServerContext?> = MutableStateFlow(context)
        }
        val attempts = AtomicInteger()
        val http = HttpClient(OkHttp) {
            engine {
                addInterceptor { chain ->
                    val request = chain.request()
                    assertEquals("DELETE", request.method)
                    assertEquals("/conversations/42", request.url.encodedPath)
                    assertEquals("Bearer token", request.header("Authorization"))
                    val status: Int = if (attempts.getAndIncrement() == 0) 404 else 204
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(status)
                        .message("")
                        .body("".toResponseBody())
                        .build()
                }
            }
        }
        val file: File = File.createTempFile("picasso-delete-chat", ".db")
        val db: PicassoDatabase = Room.databaseBuilder<PicassoDatabase>(name = file.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        try {
            val dao = db.getChatDao()
            val serverDao = db.getServerDao()
            serverDao.addServer(Servers(id = 1L, url = "test.invalid", name = "test", added = 0L))
            val chat = ChatRepository(dao, serverDao, source, ConversationsApi(http), OfflineTransport)
            val dm = WireConversation(id = "42", kind = "dm", members = listOf("100", "200"))
            chat.onConversation(context, dm)
            val localId: Long = assertNotNull(dao.localIdOf(context.serverId, 42L))
            val messageId: Long = chat.sendMessage(localId, context.selfSteamId, "queued message")

            assertFalse(chat.deleteDm(localId))
            assertNotNull(dao.getMessage(messageId))
            assertTrue(chat.deleteDm(localId))
            assertNull(dao.getMessage(messageId))

            chat.onConversation(context, dm) // A delayed conversation frame must not recreate it.
            assertNull(dao.localIdOf(context.serverId, 42L))
            assertEquals(2, attempts.get())
        } finally {
            http.close()
            db.close()
            file.delete()
        }
        Unit
    }

    private object OfflineTransport : ChatTransport {
        override val isConnected: StateFlow<Boolean> = MutableStateFlow(false)
        override val frames: Flow<ChatEnvelope> = emptyFlow()

        override suspend fun awaitSubscriber() = Unit
        override suspend fun connect(context: ServerContext) = Unit
        override suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean = false
        override fun close() = Unit
    }
}
