package com.raaveinm.features.notification

import android.app.Service
import android.content.Intent
import android.os.IBinder
import org.koin.mp.KoinPlatformTools

private const val SERVICE_OWNER: String = "android_notification_service"

/**
 * A regular started service, deliberately without startForeground(). Android can stop it
 * when the app becomes idle; START_STICKY requests recreation after process death and does
 * not bypass background execution, Doze, force-stop, or OEM power-management restrictions.
 */
class NotificationConnectionService : Service() {
    private lateinit var connection: BackgroundConnection

    override fun onCreate() {
        super.onCreate()
        // Application.onCreate initializes DI even when Android recreates us with a null Intent.
        connection = KoinPlatformTools.defaultContext().get().get<BackgroundConnection>()
        connection.acquire(SERVICE_OWNER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        connection.release(SERVICE_OWNER)
        super.onDestroy()
    }
}
