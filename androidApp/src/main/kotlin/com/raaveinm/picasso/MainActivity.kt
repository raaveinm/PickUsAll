package com.raaveinm.picasso

import android.Manifest
import android.os.Bundle
import android.content.Intent
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.raaveinm.features.notification.AndroidNotificationService
import com.raaveinm.features.notification.NotificationConnectionService
import org.koin.mp.KoinPlatformTools
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.raaveinm.picasso.ui.app.viewmodel.AppViewModel
import com.raaveinm.picasso.ui.navigation.SideWindowRequest
import org.koin.compose.viewmodel.koinViewModel

class MainActivity : ComponentActivity() {
    private val notifications: AndroidNotificationService by lazy {
        KoinPlatformTools.defaultContext().get().get<AndroidNotificationService>()
    }
    private val requestRecordAudioPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            /* denied - mic capture just fails silently for now, no in-flow UX built yet */
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        notifications.attach(this)
        notifications.handleIntent(intent)
        // Serialize permission dialogs instead of launching two overlapping requests.
        lifecycleScope.launch {
            notifications.requestPermission()
            requestRecordAudioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            val appViewModel: AppViewModel = koinViewModel<AppViewModel>()
            val appUiState by appViewModel.uiState.collectAsState()
            val request: SideWindowRequest? = appUiState.sideWindowRequest

            App(appViewModel = appViewModel)
            if (request != null) {
                Dialog(
                    onDismissRequest = { appViewModel.resetSideWindowRequest(request.id) },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnClickOutside = false,
                    ),
                ) {
                    AppSideWindow(appViewModel = appViewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            startService(Intent(this, NotificationConnectionService::class.java))
        } catch (error: IllegalStateException) {
            // If the activity lost visibility during startup, its next onStart can retry.
            Log.w("PicassoNotifications", "Background service start deferred", error)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notifications.handleIntent(intent)
    }

    override fun onDestroy() {
        notifications.detach(this)
        super.onDestroy()
    }
}
