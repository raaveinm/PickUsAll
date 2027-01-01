package com.raaveinm.picasso.data.server

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

data class ServerContext(
    val serverId: Long,
    val baseUrl: String,
    val wsUrl: String,
    val token: String,
    val selfSteamId: Long
)

/**
 * Where the rest of the data layer learns which server it is talking to. An interface so
 * the sync logic can be exercised against a fixed server without a settings database and
 * a login session behind it.
 */
interface ServerContextSource {
    val context: Flow<ServerContext?>

    suspend fun current(): ServerContext? = context.first()
}
