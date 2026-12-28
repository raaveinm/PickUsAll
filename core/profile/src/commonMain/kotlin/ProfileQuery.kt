package com.raaveinm.core.profile

/** SteamID64s are 17 digits and start at this value (individual accounts, public universe). */
private const val STEAM_ID64_BASE: Long = 76561197960265728L

sealed interface ProfileQuery {
    data class ById(val steamId: Long) : ProfileQuery
    data class ByVanity(val vanity: String) : ProfileQuery
}

/** Steam vanity names: 2..32 characters of letters, digits, `_` and `-`. */
private val VANITY_NAME = Regex("^[A-Za-z0-9_-]{2,32}$")

/**
 * Turns what a user typed into something Steam can answer, without a network call:
 * `76561198…` -> id, `…steamcommunity.com/profiles/<id>` -> id, `…/id/<name>` -> vanity,
 * a bare `name` -> vanity. Anything else (spaces, other sites) -> null.
 */
fun parseProfileQuery(query: String): ProfileQuery? {
    val trimmed = query.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null

    trimmed.toLongOrNull()?.let { id ->
        return if (id >= STEAM_ID64_BASE) ProfileQuery.ById(id) else null
    }

    val path = trimmed.substringAfter("steamcommunity.com/", missingDelimiterValue = "")
    if (path.isNotEmpty()) {
        val segments = path.split('/')
        val value = segments.getOrNull(1)?.substringBefore('?') ?: return null
        return when (segments.first()) {
            "profiles" -> value.toLongOrNull()?.takeIf { it >= STEAM_ID64_BASE }?.let { ProfileQuery.ById(it) }
            "id" -> value.takeIf { VANITY_NAME.matches(it) }?.let { ProfileQuery.ByVanity(it) }
            else -> null
        }
    }

    return if (VANITY_NAME.matches(trimmed)) ProfileQuery.ByVanity(trimmed) else null
}
