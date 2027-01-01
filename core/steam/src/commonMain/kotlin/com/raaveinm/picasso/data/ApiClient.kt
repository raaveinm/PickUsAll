package com.raaveinm.picasso.data

import com.raaveinm.core.model.game.Game
import com.raaveinm.core.model.responses.GetFriendListResponse
import com.raaveinm.core.model.responses.GetGameStoreInfoResponse
import com.raaveinm.core.model.responses.GetOwnedGamesResponse
import com.raaveinm.core.model.responses.GetPlayerSummariesResponse
import com.raaveinm.core.model.responses.GetProfileItemsEquippedResponse
import com.raaveinm.core.model.responses.ProfileItem
import com.raaveinm.core.model.responses.ResolveVanityUrlResponse
import com.raaveinm.core.model.user.Friend
import com.raaveinm.core.model.user.OwnedGame
import com.raaveinm.core.model.user.User
import com.raaveinm.core.model.responses.GameStoreInfoEntry
import com.raaveinm.core.model.responses.ProtonDBResponse
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

//
// Created by Kirill "Raaveinm" on 8/5/26.
// Copyright (c) 2026 RetrogradeMercury. All rights reserved.
//
const val PLAYER_SUMMARIES_LIMIT = 100

/**
 * Steam's public Web API. Deliberately has no notion of "the current user" - every
 * call takes the steamId it acts on, because identity now comes from the
 * authenticated session (see `AuthRepository`) and is resolved by the caller.
 */
class ApiClient(private val httpClient: HttpClient, private val steamApi: String) {

    ///////////////////////////////////////////////
    // User's profile fetch
    ///////////////////////////////////////////////

    suspend fun getPlayerSummary(steamId: Long): User? =
        getPlayerSummaries(listOf(steamId)).firstOrNull()

    suspend fun getPlayerSummaries(steamIds: List<Long>): List<User> {
        if (steamIds.isEmpty()) return emptyList()
        require(steamIds.size <= PLAYER_SUMMARIES_LIMIT) {
            "GetPlayerSummaries takes at most $PLAYER_SUMMARIES_LIMIT ids, got ${steamIds.size}"
        }
        return httpClient.get("https://api.steampowered.com/ISteamUser/GetPlayerSummaries/v0002/") {
            parameter("key", steamApi)
            parameter("steamids", steamIds.joinToString(","))
            parameter("format", "json")
        }.body<GetPlayerSummariesResponse>().response.players
    }

    /** The steamId behind a custom profile URL (`steamcommunity.com/id/<vanity>`), or null when Steam knows none. */
    suspend fun resolveVanityUrl(vanity: String): Long? =
        httpClient.get("https://api.steampowered.com/ISteamUser/ResolveVanityURL/v0001/") {
            parameter("key", steamApi)
            parameter("vanityurl", vanity)
            parameter("url_type", 1) // 1 = individual profile
            parameter("format", "json")
        }.body<ResolveVanityUrlResponse>().response
            .takeIf { it.success == 1 }
            ?.steamId?.toLongOrNull()

    /** The background the user has equipped on their Steam profile, or null when none is. */
    suspend fun getProfileBackground(steamId: Long): ProfileItem? =
        httpClient.get("https://api.steampowered.com/IPlayerService/GetProfileItemsEquipped/v1/") {
            parameter("key", steamApi)
            parameter("steamid", steamId)
            parameter("format", "json")
        }.body<GetProfileItemsEquippedResponse>().response.profileBackground

    ///////////////////////////////////////////////
    // User's friend list fetch
    ///////////////////////////////////////////////

    suspend fun getFriendList(steamId: Long): List<Friend> {
        val result = httpClient.get("https://api.steampowered.com/ISteamUser/GetFriendList/v0001/") {
            parameter("key", steamApi)
            parameter("steamid", steamId)
            parameter("relationship", "friend")
            parameter("format", "json")
        }
        if (!result.status.isSuccess()) throw LibraryError.Unavailable()
        return result.body<GetFriendListResponse>().friendsList?.friends ?: throw LibraryError.Private()
    }

    ///////////////////////////////////////////////
    // User's owned games fetch
    ///////////////////////////////////////////////

    suspend fun getOwnedGames(steamId: Long): List<OwnedGame> {
        val result = httpClient.get("https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/") {
            parameter("key", steamApi)
            parameter("steamid", steamId)
            parameter("include_appinfo", true)
            parameter("include_played_free_games", true)
            parameter("format", "json")
        }
        if (result.status.value in listOf(401, 403)) throw LibraryError.Denied()
        if (!result.status.isSuccess()) throw LibraryError.Unavailable()
        val payload = result.body<GetOwnedGamesResponse>().response
        if (payload.gameCount == null) throw LibraryError.Private()
        if ((payload.gameCount ?: 0) > 0 && payload.games.isEmpty()) throw LibraryError.Unavailable()
        return payload.games
    }

    ///////////////////////////////////////////////
    // Store's game info fetch
    ///////////////////////////////////////////////
    suspend fun getGameStoreInfo(appId: Long): Game? =
        httpClient.get("https://store.steampowered.com/api/appdetails") {
            parameter("appids", appId)
            parameter("format", "json")
        }.body<GetGameStoreInfoResponse>()[appId.toString()]?.data

    suspend fun storeEntry(appId: Int, countryCode: String, language: String): GameStoreInfoEntry? {
        val response: GetGameStoreInfoResponse = httpClient.get(
            urlString = "https://store.steampowered.com/api/appdetails",
        ) {
            parameter("appids", appId)
            parameter("cc", countryCode)
            parameter("l", language)
        }.body<GetGameStoreInfoResponse>()

        return response[appId.toString()]
    }

    suspend fun protonSummary(appId: Int): ProtonDBResponse? {
        val response: HttpResponse = httpClient.get(
            "https://www.protondb.com/data/reports/newSummaries/$appId.json"
        )
        return if (response.status.isSuccess()) response.body<ProtonDBResponse>() else null
    }
}


sealed class LibraryError : Exception() {
    class Denied : LibraryError()
    class Private : LibraryError()
    class Unavailable : LibraryError()
}
