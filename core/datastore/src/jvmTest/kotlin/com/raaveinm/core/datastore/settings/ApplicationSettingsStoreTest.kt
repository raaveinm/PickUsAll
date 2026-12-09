package com.raaveinm.core.datastore.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApplicationSettingsStoreTest {
    @Test
    fun notificationsArePrivateByDefaultAndTheOptInSurvivesReopening() = runBlocking {
        val directory = Files.createTempDirectory("picasso-application-settings").toFile()
        val path = directory.resolve("settings.preferences_pb").absolutePath.toPath()
        val initialJob = SupervisorJob()
        val reopenedJob = SupervisorJob()

        fun store(job: Job): ApplicationSettingsStore = ApplicationSettingsStore(
            PreferenceDataStoreFactory.createWithPath(
                scope = CoroutineScope(Dispatchers.IO + job),
                produceFile = { path }
            )
        )

        try {
            val initial = store(initialJob)
            assertFalse(initial.showMessageTextInNotifications.first())
            initial.setShowMessageTextInNotifications(true)
            initialJob.cancelAndJoin()

            val reopened = store(reopenedJob)
            assertTrue(reopened.showMessageTextInNotifications.first())
            reopened.setShowMessageTextInNotifications(false)
            assertFalse(reopened.showMessageTextInNotifications.first())
        } finally {
            initialJob.cancelAndJoin()
            reopenedJob.cancelAndJoin()
            directory.deleteRecursively()
        }
    }
}
