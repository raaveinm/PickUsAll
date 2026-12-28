package com.raaveinm.picasso.di

import com.raaveinm.picasso.data.sync.NotificationStrings
import org.jetbrains.compose.resources.getString
import pickusall.shared.generated.resources.Res
import pickusall.shared.generated.resources.notification_new_messages
import pickusall.shared.generated.resources.notification_unknown_sender

internal object ComposeNotificationStrings : NotificationStrings {
    override suspend fun unknownSender() = getString(Res.string.notification_unknown_sender)
    override suspend fun newMessages(count: Int) = getString(Res.string.notification_new_messages, count)
}
