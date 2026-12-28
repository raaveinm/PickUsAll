package com.raaveinm.picasso

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.raaveinm.core.database.PicassoDatabase
import com.raaveinm.core.datastore.auth.AuthTokenStore
import com.raaveinm.core.datastore.auth.UserAuthToken
import com.raaveinm.core.datastore.auth.createAuthDataStore
import com.raaveinm.core.datastore.auth.createSettingsDataStore
import com.raaveinm.core.datastore.settings.ServerSettingsStore
import com.raaveinm.picasso.data.server.ServerSettingsService
import com.raaveinm.picasso.data.sync.NotificationStrings
import com.raaveinm.picasso.di.applicationModule
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerSettingsServiceTest {
    @Test
    fun activeServerIsProtectedAndDeletionOnlyClearsItsOwnSession() = runBlocking {
        val dir = kotlin.io.path.createTempDirectory("server-settings").toFile()
        val db = Room.databaseBuilder<PicassoDatabase>(name = File(dir, "servers.db").path)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        val tokens = AuthTokenStore(createAuthDataStore { File(dir, "auth.preferences_pb").path })
        val settings = ServerSettingsStore(createSettingsDataStore { File(dir, "settings.preferences_pb").path })
        val strings = object : NotificationStrings {
            override suspend fun unknownSender() = "Unknown"
            override suspend fun newMessages(count: Int) = count.toString()
        }
        val app = koinApplication {
            modules(applicationModule("", strings), module {
                single { db.getServerDao() }
                single { tokens }
                single { settings }
            })
        }
        try {
            val service = app.koin.get<ServerSettingsService>()
            service.addServer("one.invalid", "One")
            service.addServer("two.invalid", "Two")
            val (first, second) = service.serverStates.first()
            service.selectServer(first)
            val session = UserAuthToken("first", 42)
            tokens.save(first.id, session)
            tokens.save(second.id, UserAuthToken("second", 43))
            service.deleteServer(first)
            assertEquals(2, service.serverStates.first().size)
            service.deleteServer(second)
            assertEquals(first.id, service.serverStates.first().single().id)
            assertEquals(first.id, service.selectedServer.first()?.id)
            assertEquals(session, tokens.current(first.id))
            assertNull(tokens.current(second.id))
        } finally {
            app.koin.get<HttpClient>().close()
            app.close()
            db.close()
            dir.deleteRecursively()
        }
    }
}
