package com.raaveinm.pickusall.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.raaveinm.pickusall.core.designsystem.obj.GameCardSize
import com.raaveinm.pickusall.core.designsystem.theme.Shapes
import com.raaveinm.pickusall.core.designsystem.utils.ImageUtility

//
// Created by Kirill "Raaveinm" on 8/4/26.
//

@Composable
fun GameCard(
    modifier: Modifier = Modifier,
    gameId: Int,
    sourceSize: String = GameCardSize.LIBRARY_600_X_900,
    text: String? = "blep",
    onClick: (() -> Unit)? = null,
    enableGlowEffect: Boolean = false
) {
    val imageLink =
        "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/$gameId/$sourceSize"

    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.BottomCenter
    ) {

        ///////////////////////////////////////////////
        // Card
        ///////////////////////////////////////////////

        ImageUtility(
            imageUrl = imageLink,
            modifier = Modifier,
            contentDescription = "game_card",
            contentScale = ContentScale.Crop,
            enableGlowEffect = enableGlowEffect,
            blurPadding = if (enableGlowEffect) 12.dp else 0.dp,
            cornerRadius = Shapes.AVERAGE_SHAPE
        )

        if (text == null) return@Box // do not displaying text card if text is null

        ///////////////////////////////////////////////
        // Low Bar Text Chip
        ///////////////////////////////////////////////

        Box(
            modifier = Modifier
                .sizeIn(minWidth = 128.dp, minHeight =  32.dp)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface))),
            contentAlignment = Alignment.BottomCenter,
            content = {
                Text(
                    text = text,
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        )
    }
}

@Preview(device = Devices.DEFAULT) @Composable
fun GameCardPreviewArcRaiders() { GameCard(gameId = 1808500) }

@Preview(device = Devices.DEFAULT) @Composable
fun GameCardPreviewCyberpunk() { GameCard(gameId = 1091500) }

@Preview(device = Devices.DEFAULT) @Composable
fun GameCardPreviewPlain() { GameCard(gameId = -1) }

@Preview(device = Devices.DEFAULT) @Composable
fun GameCardPreviewCyberpunk1() { GameCard(gameId = 1091500, enableGlowEffect = false) }
