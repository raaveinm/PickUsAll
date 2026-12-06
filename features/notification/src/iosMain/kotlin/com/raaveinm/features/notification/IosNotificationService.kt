@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.raaveinm.features.notification

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import org.koin.dsl.module
import platform.darwin.NSObject
import platform.UserNotifications.*
import kotlin.coroutines.resume

private const val ROUTE_KEY: String = "picasso_notification_activation"

fun iosNotificationModule() = module {
    single { NotificationInbox() }
    single<NotificationService>(createdAtStart = true) { IosNotificationService(get()) }
}

class IosNotificationService(private val inbox: NotificationInbox) : NotificationService {
    private val center: UNUserNotificationCenter = UNUserNotificationCenter.currentNotificationCenter()
    // UNUserNotificationCenter retains its delegate weakly: keep this object for the app lifetime.
    private val delegate: NotificationDelegate = NotificationDelegate(inbox)
    override val activations: Flow<NotificationActivation> = inbox.activations

    init { center.delegate = delegate }

    override suspend fun permission(): NotificationPermission = suspendCancellableCoroutine { continuation ->
        center.getNotificationSettingsWithCompletionHandler { settings ->
            val result: NotificationPermission = when (settings?.authorizationStatus) {
                UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral ->
                    NotificationPermission.GRANTED
                UNAuthorizationStatusNotDetermined -> NotificationPermission.NOT_DETERMINED
                else -> NotificationPermission.DENIED
            }
            if (continuation.isActive) continuation.resume(result)
        }
    }

    override suspend fun requestPermission(): NotificationPermission = suspendCancellableCoroutine { continuation ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, error ->
            val result: NotificationPermission = when {
                error != null -> NotificationPermission.UNAVAILABLE
                granted -> NotificationPermission.GRANTED
                else -> NotificationPermission.DENIED
            }
            if (continuation.isActive) continuation.resume(result)
        }
    }

    override suspend fun show(notification: UserNotification): Boolean {
        if (permission() != NotificationPermission.GRANTED) return false
        val content: UNMutableNotificationContent = UNMutableNotificationContent().apply {
            setTitle(notification.title)
            setBody(notification.body)
            setThreadIdentifier(notification.id)
            setUserInfo(mapOf(ROUTE_KEY to Json.encodeToString(NotificationActivation(notification.id, notification.target))))
            setSound(UNNotificationSound.defaultSound())
        }
        val request: UNNotificationRequest = UNNotificationRequest.requestWithIdentifier(notification.id, content, null)
        return suspendCancellableCoroutine { continuation ->
            center.addNotificationRequest(request) { error ->
                if (continuation.isActive) continuation.resume(error == null)
            }
        }
    }

    override suspend fun remove(id: String) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(id))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(id))
    }

    override suspend fun removeAll() {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
    }

    override fun close() { if (center.delegate === delegate) center.delegate = null }
}

private class NotificationDelegate(private val inbox: NotificationInbox) : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        try {
            val encoded: String? = didReceiveNotificationResponse.notification.request.content.userInfo[ROUTE_KEY] as? String
            if (didReceiveNotificationResponse.actionIdentifier != UNNotificationDismissActionIdentifier && encoded != null) {
                runCatching { Json.decodeFromString<NotificationActivation>(encoded) }.onSuccess(inbox::activate)
            }
        } finally { withCompletionHandler() }
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList)
    }
}
