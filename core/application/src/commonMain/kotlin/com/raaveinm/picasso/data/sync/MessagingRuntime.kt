package com.raaveinm.picasso.data.sync

import com.raaveinm.features.notification.BackgroundConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

/** Serializes UI/service ownership so recreation cannot open two sockets or cancel the next owner's connection. */
class MessagingRuntime(
    private val signedOutCacheGuard: SignedOutCacheGuard,
    private val serverCacheGuard: ServerCacheGuard,
    private val syncCoordinator: SyncCoordinator,
    private val notifications: ChatNotifications,
) : BackgroundConnection {
    private val commands: Channel<Pair<String, Boolean>> = Channel(Channel.UNLIMITED)
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        scope.launch {
            val owners: MutableSet<String> = mutableSetOf()
            for ((owner, acquired) in commands) {
                if (acquired) {
                    if (owners.add(owner) && owners.size == 1) {
                        signedOutCacheGuard.start()
                        serverCacheGuard.start()
                        notifications.start()
                        syncCoordinator.start()
                    }
                } else if (owners.remove(owner) && owners.isEmpty()) {
                    syncCoordinator.stop()
                }
            }
        }
    }

    override fun acquire(owner: String) { commands.trySend(owner to true) }
    override fun release(owner: String) { commands.trySend(owner to false) }
}
