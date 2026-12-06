package com.raaveinm.features.notification

private const val MAX_RECENT_MESSAGES: Int = 2048

data class NotificationBatch(
    val id: String,
    val count: Int,
)

/** Counts newly received live messages in this session, not server unread/read receipts. Call under one coordinator lock. */
class MessageNotificationPolicy {
    private val recent: LinkedHashSet<Pair<NotificationTarget, String>> = linkedSetOf()
    private val counts: MutableMap<NotificationTarget, Int> = mutableMapOf()

    fun incoming(
        target: NotificationTarget,
        messageId: String,
        senderId: Long,
        isForeground: Boolean,
    ): NotificationBatch? {
        if (senderId == target.accountId || isForeground) return null
        if (!recent.add(target to messageId)) return null
        if (recent.size > MAX_RECENT_MESSAGES) recent.remove(recent.first())
        val count: Int = (counts[target] ?: 0) + 1
        counts[target] = count
        return NotificationBatch(id(target), count)
    }

    fun clear(target: NotificationTarget) { counts.remove(target) }
    fun clear() { counts.clear(); recent.clear() }

    fun id(target: NotificationTarget): String = "chat:${target.serverId}:${target.accountId}:${target.conversationId}"
}
