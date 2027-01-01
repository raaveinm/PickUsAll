package com.raaveinm.picasso.data

import com.raaveinm.core.model.user.User
import com.raaveinm.core.profile.ProfileQuery
import com.raaveinm.core.profile.parseProfileQuery
import kotlinx.serialization.json.*

/** Public Steam data. IDs remain decimal strings across the desktop boundary. */
class SteamService(private val api: ApiClient) {
    private fun User.summary() = buildJsonObject {
        put("id", steamId.toString())
        put("name", personaName)
        put("avatar", avatarFull)
        put("state", personaState)
        put("playing", gameExtraInfo.orEmpty())
        put("country", locCountryCode.orEmpty())
    }

    suspend fun profile(query: String): JsonObject? {
        val id = when (val parsed = parseProfileQuery(query)) {
            is ProfileQuery.ById -> parsed.steamId
            is ProfileQuery.ByVanity -> api.resolveVanityUrl(parsed.vanity)
            null -> null
        } ?: return null
        return api.getPlayerSummary(id)?.summary()
    }

    suspend fun friends(id: Long): JsonArray {
        val ids = api.getFriendList(id).map { it.steamId }.distinct()
        val users = ids.chunked(PLAYER_SUMMARIES_LIMIT).flatMap { api.getPlayerSummaries(it) }
        return JsonArray(users.sortedWith(compareBy<User> { it.personaState == 0 }
            .thenBy { it.personaName.lowercase() }).map { it.summary() })
    }

    suspend fun store(id: Int, country: String, language: String): JsonObject? {
        val game = api.storeEntry(id, country, language)?.takeIf { it.success }?.data ?: return null
        return buildJsonObject {
            put("id", game.steamAppId)
            put("name", game.name)
            put("about", game.shortDescription.orEmpty())
            put("header", game.headerImage.orEmpty())
            put("date", game.releaseDate?.date.orEmpty())
            put("price", game.priceOverview?.finalFormatted.orEmpty())
            put("categories", game.categories.take(3).joinToString(" · ") { it.description })
            put("platforms", with(game.platforms) {
                listOfNotNull("Windows".takeIf { windows }, "macOS".takeIf { mac },
                    "Linux".takeIf { linux }).joinToString(" · ")
            })
            putJsonArray("slides") {
                game.screenshots.forEach { add(it.pathFull) }
            }
            putJsonArray("thumbnails") {
                game.screenshots.forEach { add(it.pathThumbnail) }
            }
        }
    }
}
