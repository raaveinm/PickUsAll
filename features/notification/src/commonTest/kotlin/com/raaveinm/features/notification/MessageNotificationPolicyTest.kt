package com.raaveinm.features.notification

import kotlin.test.*

class MessageNotificationPolicyTest {
    private val target: NotificationTarget = NotificationTarget(1L, 2L, 3L)

    @Test
    fun ownMessagesAndForegroundMessagesDoNotIncrementTheBatch() {
        val policy: MessageNotificationPolicy = MessageNotificationPolicy()
        assertNull(policy.incoming(target, "1", 2L, false))
        assertNull(policy.incoming(target, "2", 4L, true))
        assertEquals(1, policy.incoming(target, "3", 4L, false)?.count)
    }

    @Test
    fun retriesDoNotNotifyTwiceAndAnotherConversationHasAnIndependentBatch() {
        val policy: MessageNotificationPolicy = MessageNotificationPolicy()
        assertEquals(1, policy.incoming(target, "1", 4L, false)?.count)
        assertNull(policy.incoming(target, "1", 4L, false))
        assertEquals(2, policy.incoming(target, "2", 4L, false)?.count)
        val other: NotificationTarget = target.copy(serverId = 9L)
        assertEquals(1, policy.incoming(other, "1", 4L, false)?.count)
        assertNotEquals(policy.id(target), policy.id(other))
    }

    @Test
    fun clickingClearsTheCountButKeepsRetryProtection() {
        val policy: MessageNotificationPolicy = MessageNotificationPolicy()
        policy.incoming(target, "1", 4L, false)
        policy.clear(target)
        assertNull(policy.incoming(target, "1", 4L, false))
        assertEquals(1, policy.incoming(target, "2", 4L, false)?.count)
    }
}
