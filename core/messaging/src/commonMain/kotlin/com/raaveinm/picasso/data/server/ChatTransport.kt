package com.raaveinm.picasso.data.server

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the sync layer needs from the socket. An interface so the reconnect procedure and
 * the outbox can be driven by a scripted transport in tests.
 */
interface ChatTransport {
    val isConnected: StateFlow<Boolean>

    /** Every well-formed envelope received; RTC frames decode too and are dropped by `type`. */
    val frames: Flow<ChatEnvelope>

    /** Suspends until something is collecting [frames], so a caller can subscribe BEFORE connecting. */
    suspend fun awaitSubscriber()

    /** Throws if the handshake fails; a no-op when already connected. */
    suspend fun connect(context: ServerContext)

    /**
     * Sends one frame. False means "not delivered" - no live socket, or the write failed - and
     * is not an error: the outbox keeps the message PENDING and the sync layer resends after
     * the next reconnect.
     */
    suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean

    fun close()
}
