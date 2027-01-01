package com.raaveinm.picasso.data.server

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** One authenticated socket per desktop session. SyncCoordinator owns reconnects. */
class DesktopChatTransport(private val http: HttpClient, private val scope: CoroutineScope) : ChatTransport {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val socket = MutableStateFlow<DefaultClientWebSocketSession?>(null)
    override val frames = MutableSharedFlow<ChatEnvelope>()
    override val isConnected = MutableStateFlow(false)

    override suspend fun awaitSubscriber() {
        frames.subscriptionCount.first { it > 0 }
    }

    override suspend fun connect(context: ServerContext) {
        close()
        val session = http.webSocketSession(urlString = context.wsUrl) {
            header("Authorization", "Bearer ${context.token}")
        }
        socket.value = session
        isConnected.value = true
        scope.launch {
            try {
                for (frame in session.incoming) {
                    if (frame !is Frame.Text) continue
                    val envelope = runCatching { json.decodeFromString<ChatEnvelope>(frame.readText()) }.getOrNull()
                    if (envelope != null && socket.value === session) frames.emit(envelope)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The coordinator observes the disconnect and replays the outbox.
            } finally {
                if (socket.compareAndSet(session, null)) isConnected.value = false
            }
        }
    }

    override suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean {
        val session = socket.value ?: return false
        return try {
            session.send(Frame.Text(json.encodeToString(envelope)))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            session.cancel()
            false
        }
    }

    override fun close() {
        val previous = socket.value
        socket.value = null
        isConnected.value = false
        previous?.cancel()
    }
}
