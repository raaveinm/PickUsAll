package com.raaveinm.core.model.responses

//
// Created by Kirill "Raaveinm" on 9/1/26.
//

import com.raaveinm.core.model.user.OwnedGame
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GetOwnedGamesResponse(
    val response: OwnedGamesBody
)

@Serializable
data class OwnedGamesBody(
    @SerialName("game_count")
    val gameCount: Int? = null,
    val games: List<OwnedGame> = emptyList()
)
