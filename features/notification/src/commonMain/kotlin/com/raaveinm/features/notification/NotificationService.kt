package com.raaveinm.features.notification

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.Serializable

//
// Created by Kirill "Raaveinm" on 12/6/26.
// Copyright (c) 2026 Retrograde Mercury. All rights reserved.
//

enum class NotificationPermission {
    GRANTED, DENIED, NOT_DETERMINED, UNAVAILABLE,
}

/** A route on this installation. Remote conversation ids are resolved through Room after a click. */
@Serializable
data class NotificationTarget(
    val serverId: Long, // Local configured server; never a URL supplied by a notification.
    val accountId: Long, // Prevents a notification for a previous account opening the next account's chat.
    val conversationId: Long, // Server conversation id, not the Room primary key.
)

/** Presentation content is localized by the caller. Message bodies need not leave the chat repository. */
@Serializable
data class UserNotification(
    val id: String, // Stable per conversation/account/server: replaces the previous notification in that group.
    val title: String,
    val body: String,
    val target: NotificationTarget,
)

@Serializable
data class NotificationActivation(
    val id: String,
    val target: NotificationTarget,
)

interface NotificationService {
    /** Buffered until the UI subscribes, including clicks that cold-start Android/iOS. One UI consumer. */
    val activations: Flow<NotificationActivation>

    suspend fun permission(): NotificationPermission
    suspend fun requestPermission(): NotificationPermission
    suspend fun show(notification: UserNotification): Boolean
    suspend fun remove(id: String)
    suspend fun removeAll()
    fun close()
}

/** Shared click inbox keeps cold-start delivery independent of a screen's composition lifetime. */
class NotificationInbox {
    private val channel: Channel<NotificationActivation> = Channel(Channel.CONFLATED)
    val activations: Flow<NotificationActivation> = channel.receiveAsFlow()

    fun activate(activation: NotificationActivation) {
        channel.trySend(activation)
    }
}

/** Implemented by the app's shared connection runtime; this module has no dependency on chat or Room. */
interface BackgroundConnection {
    fun acquire(owner: String)
    fun release(owner: String)
}
