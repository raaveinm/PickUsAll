package com.raaveinm.picasso.data.server

import com.raaveinm.features.impl_webrtc.signaling.SignalingClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.Json

//
// Created by Kirill "Raaveinm" on 10/9/26.
// Copyright (c) 2026 RetrogradeMercury. All rights reserved.
//

/**
 * Chat's view of the one WebSocket a client keeps per server. The socket itself is
 * [SignalingClient]'s - calls and chat share it - this just speaks the chat half of
 * the envelope over it.
 */
class ChatSocket(private val signaling: SignalingClient) : ChatTransport {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    override val isConnected: StateFlow<Boolean> = signaling.isConnected

    override val frames: Flow<ChatEnvelope> = signaling.rawFrames.mapNotNull { text ->
        runCatching { json.decodeFromString<ChatEnvelope>(text) }.getOrNull()
    }

    override suspend fun awaitSubscriber() {
        signaling.rawSubscriberCount.first { it > 0 }
    }

    override suspend fun connect(context: ServerContext) = signaling.connect(context.token, context.wsUrl)

    override suspend fun send(context: ServerContext, envelope: ChatEnvelope): Boolean = signaling.sendText(context.token, context.wsUrl, json.encodeToString(envelope))

    override fun close() = signaling.close()
}
