package com.raaveinm.picasso.data.server

import com.raaveinm.core.database.dao.ServerDao
import com.raaveinm.core.database.entities.server.Servers
import com.raaveinm.core.database.entities.server.toModel
import com.raaveinm.core.datastore.settings.ServerSettingsStore
import com.raaveinm.core.model.ServerState
import com.raaveinm.core.model.toHttpBaseUrl
import com.raaveinm.picasso.data.repository.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock.System
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlin.time.TimeSource

class ServerSettingsService(
    private val serverDao: ServerDao,
    private val serverSettingsStore: ServerSettingsStore,
    private val selection: ServerSelection,
    private val authRepository: AuthRepository,
    private val httpClient: HttpClient
) {
    private data class PingResult(val reachable: Boolean?, val ping: Int?)
    private val pingResults = MutableStateFlow<Map<Long, PingResult>>(emptyMap())

    val serverStates: Flow<List<ServerState>> = combine(
        serverDao.getAllServers(),
        pingResults
    ) { servers, pings ->
        servers.map { server ->
            val result = pings[server.id]
            server.toModel(reachable = result?.reachable).apply { ping = result?.ping }
        }
    }

    val selectedServer: Flow<ServerState?> = combine(
        serverStates,
        selection.server
    ) { servers, selected ->
        servers.firstOrNull { it.id == selected?.id }
    }

    suspend fun addServer(url: String, name: String) {
        serverDao.addServer(
            Servers(
                id = 0,
                url = url,
                name = name.takeIf { it.isNotBlank() },
                added = System.now().epochSeconds
            )
        )
    }

    suspend fun updateServer(server: ServerState, url: String, name: String) {
        serverDao.updateServer(
            Servers(
                id = server.id,
                url = url,
                name = name.takeIf { it.isNotBlank() },
                added = server.addedAt
            )
        )
    }

    suspend fun selectServer(server: ServerState) {
        serverSettingsStore.selectServer(server.id)
    }

    suspend fun deleteServer(server: ServerState) {
        if (server.id == selection.current()?.id) return

        serverDao.deleteServer(
            Servers(
                id = server.id,
                url = server.url,
                name = server.name,
                added = server.addedAt
            )
        )
        authRepository.forgetServer(server.id)
    }

    enum class PingStatus { REACHABLE, UNREACHABLE, ERROR }

    suspend fun pingServer(server: ServerState): PingStatus {
        pingResults.update { it + (server.id to PingResult(null, null)) }
        val start = TimeSource.Monotonic.markNow()
        val status = try {
            val ok = withTimeoutOrNull(7000.milliseconds) {
                httpClient.get("${server.url.toHttpBaseUrl()}/ping").status.value in 200..299
            }
            if (ok == true) PingStatus.REACHABLE else PingStatus.UNREACHABLE
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            PingStatus.ERROR
        }
        val reachable = status == PingStatus.REACHABLE
        val elapsed = if (reachable) start.elapsedNow().inWholeMilliseconds.toInt() else null
        pingResults.update { it + (server.id to PingResult(reachable, elapsed)) }
        serverDao.updatePing(server.id, elapsed)
        return status
    }

    suspend fun getReachableServer(): ServerState? =
        serverDao.getReachableServers().firstOrNull()?.toModel()
}
