package com.raaveinm.features.impl_webrtc.signaling

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private const val PING_INTERVAL_MS: Long = 20_000L

/*
 * One long-lived WS connection to PicassoBackend's /ws. It decodes the RTC signaling
 * frames itself ([incoming]) and hands EVERY text frame, undecoded, to [rawFrames] -
 * chat and the social graph ride the same socket (one connection per client per
 * server) but their wire types live in :shared, so this module stays ignorant of them.
 * Engine is per-platform (signalingHttpClientEngine) rather than hardcoded CIO:
 * CIO cannot do TLS at all on Kotlin/Native, so a hardcoded CIO client could
 * never open wss:// on iOS - see SignalingHttpEngine.kt.
 */
class SignalingClient : CallSignaling {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val client = HttpClient(signalingHttpClientEngine()) {
        install(WebSockets) {
            pingIntervalMillis = PING_INTERVAL_MS // keeps an idle socket alive through NAT / Cloudflare idle timeouts
        }
    }

    /*
     * The handler is the last line of defense: on Kotlin/Native an uncaught exception in a
     * launched coroutine aborts the whole process (SIGABRT), and a dropped socket is an
     * everyday event, not a crash. The reader below also catches it explicitly.
     */
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> println("SignalingClient: unhandled error: $e") }
    )

    private class Connection(
        val session: DefaultClientWebSocketSession,
        val token: String,
        val url: String
    )

    private val connection = MutableStateFlow<Connection?>(null)
    private val _incoming = MutableSharedFlow<SignalingEnvelope>(extraBufferCapacity = 64)
    override val incoming: SharedFlow<SignalingEnvelope> = _incoming

    /*
     * Every text frame as received. Buffered generously and SUSPENDING when full, so a
     * consumer that is busy (a sync in progress) slows the socket reader down instead of
     * losing frames - chat frames must never be dropped.
     */
    private val _rawFrames = MutableSharedFlow<String>(extraBufferCapacity = 256)
    val rawFrames: SharedFlow<String> = _rawFrames

    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> = _isConnected

    /* Lets a consumer be subscribed to [rawFrames] BEFORE it connects, so no early frame is missed. */
    val rawSubscriberCount: StateFlow<Int> get() = _rawFrames.subscriptionCount

    /*
     * Idempotent - a second call while already connected is a no-op, since
     * CallManager may be invoked once per ChatViewModel but should only ever
     * hold one signaling connection per app session.
     *
     * [authToken] is the opaque session token from /auth/steam/poll, NOT the
     * steamId: the backend hashes it and looks up a real session, then derives the
     * sender from that. Sending a steamId here (as this used to, matching an older
     * dev-mode stand-in) is rejected with a 401 on the upgrade.
     */
    suspend fun connect(authToken: String, wsUrl: String) {
        if (connection.value != null) return

        println("SignalingClient.connect: dialing $wsUrl")
        val newSession = client.webSocketSession(urlString = wsUrl) {
            header("Authorization", "Bearer $authToken")
        }
        println("SignalingClient.connect: handshake complete")
        val opened = Connection(newSession, authToken, wsUrl)
        connection.value = opened
        _isConnected.value = true

        scope.launch {
            try {
                for (frame in newSession.incoming) {
                    if (frame is Frame.Text) {
                        val text = frame.readText()
                        _rawFrames.emit(text)
                        runCatching { json.decodeFromString<SignalingEnvelope>(text) }
                            .onSuccess { _incoming.emit(it) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The Darwin engine closes `incoming` with the transport error (e.g. POSIX 53,
                // "Software caused connection abort") instead of a clean close; that just means
                // the socket is gone. The finally below flips isConnected so the sync layer reconnects.
                println("SignalingClient: socket read failed: $e")
            } finally {
                // Only clear the state that is still ours: a close() followed by a quick
                // reconnect must not have the old reader reset the new session's flag.
                if (connection.compareAndSet(opened, null)) {
                    _isConnected.value = false
                }
            }
        }
    }

    override suspend fun send(envelope: SignalingEnvelope) {
        val current = connection.value ?: return
        current.session.send(Frame.Text(json.encodeToString(envelope)))
    }

    /**
     * Sends one already-encoded text frame. Returns false - without throwing - when
     * there is no live socket or send failed, so a caller that keeps its own outbox
     * (chat) can simply leave the message pending and try again after a reconnect.
     */
    suspend fun sendText(authToken: String, wsUrl: String, text: String): Boolean {
        val current = connection.value ?: return false
        if (current.token != authToken || current.url != wsUrl) return false
        return try {
            current.session.send(Frame.Text(text))
            true
        } catch (e: CancellationException) { throw e
        } catch (_: Exception) { false }
    }

    override fun close() {
        val current = connection.getAndUpdate { null }
        _isConnected.value = false
        scope.launch { current?.session?.close() }
    }
}
