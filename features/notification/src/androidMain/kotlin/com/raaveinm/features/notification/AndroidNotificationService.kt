package com.raaveinm.features.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.koin.dsl.module

private const val MESSAGE_CHANNEL: String = "chat_messages"
private const val ACTIVATION_EXTRA: String = "picasso_notification_activation"
private const val NOTIFICATION_NUMBER: Int = 1

fun androidNotificationModule(context: Context) = module {
    single { NotificationInbox() }
    single { AndroidNotificationService(context.applicationContext, get()) }
    single<NotificationService> { get<AndroidNotificationService>() }
}

class AndroidNotificationService(
    private val context: Context,
    private val inbox: NotificationInbox,
) : NotificationService {
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)
    private var attachedActivity: java.lang.ref.WeakReference<ComponentActivity>? = null
    private var permissionLauncher: ActivityResultLauncher<String>? = null
    private var askedThisSession: Boolean = false
    private var permissionResult: CompletableDeferred<NotificationPermission>? = null
    override val activations: Flow<NotificationActivation> = inbox.activations

    init {
        manager.createNotificationChannel(
            NotificationChannel(
                MESSAGE_CHANNEL,
                context.getString(R.string.notification_messages_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.notification_messages_description) }
        )
    }

    /** Register before the activity starts. Activity Result registry restores an outstanding permission request. */
    fun attach(activity: ComponentActivity) {
        attachedActivity = java.lang.ref.WeakReference(activity)
        permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissionResult?.complete(currentPermission())
            permissionResult = null
        }
    }

    fun detach(activity: ComponentActivity) {
        if (attachedActivity?.get() !== activity) return
        permissionLauncher = null
        attachedActivity = null
        if (!activity.isChangingConfigurations) {
            permissionResult?.complete(currentPermission())
            permissionResult = null
        }
    }

    fun handleIntent(intent: Intent?) {
        val encoded: String = intent?.getStringExtra(ACTIVATION_EXTRA) ?: return
        intent.removeExtra(ACTIVATION_EXTRA)
        runCatching { Json.decodeFromString<NotificationActivation>(encoded) }
            .onSuccess(inbox::activate)
    }

    override suspend fun permission(): NotificationPermission = currentPermission()

    private fun currentPermission(): NotificationPermission =
        if (manager.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        ) NotificationPermission.GRANTED else NotificationPermission.DENIED

    override suspend fun requestPermission(): NotificationPermission = withContext(Dispatchers.Main.immediate) {
        if (Build.VERSION.SDK_INT < 33 || currentPermission() == NotificationPermission.GRANTED) {
            return@withContext currentPermission()
        }
        permissionResult?.let { return@withContext it.await() }
        if (askedThisSession) return@withContext currentPermission()
        val launcher: ActivityResultLauncher<String> = permissionLauncher ?: return@withContext currentPermission()
        askedThisSession = true
        val result: CompletableDeferred<NotificationPermission> = CompletableDeferred()
        permissionResult = result
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        result.await()
    }

    override suspend fun show(notification: UserNotification): Boolean {
        if (currentPermission() != NotificationPermission.GRANTED) return false
        val intent: Intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return false
        intent.data = android.net.Uri.Builder().scheme("picasso-notification").authority("chat")
            .appendPath(notification.id).build()
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        intent.putExtra(
            ACTIVATION_EXTRA,
            Json.encodeToString(NotificationActivation(notification.id, notification.target)),
        )
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val native: Notification = Notification.Builder(context, MESSAGE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .build()
        return try {
            manager.notify(notification.id, NOTIFICATION_NUMBER, native)
            true
        } catch (_: SecurityException) { false }
    }

    override suspend fun remove(id: String) { manager.cancel(id, NOTIFICATION_NUMBER) }
    override suspend fun removeAll() { manager.cancelAll() }
    override fun close() {
        permissionLauncher?.unregister()
        permissionLauncher = null
        attachedActivity = null
        permissionResult?.complete(currentPermission())
        permissionResult = null
    }
}
