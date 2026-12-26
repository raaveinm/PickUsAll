package com.raaveinm.core.database.entities.chat

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.core.model.chat.MessageStatus

/** Unconfirmed messages kept outside the disposable chat cache during a server switch. */
@Entity(
    foreignKeys = [
        ForeignKey(
            entity = Servers::class,
            parentColumns = ["id"],
            childColumns = ["serverId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["serverId", "senderSteamId", "conversationRemoteId"])]
)
data class DeferredOutgoing(
    @PrimaryKey val clientMessageId: String,
    val serverId: Long,
    val senderSteamId: Long,
    val conversationRemoteId: Long,
    val textMessage: String,
    val timestamp: Long,
    val status: MessageStatus
)
