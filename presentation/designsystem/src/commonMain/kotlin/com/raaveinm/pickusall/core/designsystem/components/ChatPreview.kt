package com.raaveinm.pickusall.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.raaveinm.pickusall.core.designsystem.theme.Dimensions
import com.raaveinm.pickusall.core.designsystem.theme.Shapes
import org.jetbrains.compose.resources.painterResource
import pickusall.core.designsystem.generated.resources.Res
import pickusall.core.designsystem.generated.resources.ic_default_icon

@Composable
fun ChatPreview(
    modifier: Modifier = Modifier,
    chatTitle: String,
    iconLink: String,
    lastMessage: String? = null,
    surfaceColor: Color = MaterialTheme.colorScheme.inverseOnSurface,
    headlineColor: Color = MaterialTheme.colorScheme.onSurface,
    tintColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null // null = the caller makes the row interactive through [modifier] (e.g. a side action)
) {
    Row(
        modifier = modifier
            .sizeIn(minHeight = 80.dp)
            .clip(RoundedCornerShape(Shapes.SMALL_SHAPE))
            .background(color = surfaceColor)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        //region: PFP
        Box(
            modifier = Modifier
                .padding(Dimensions.small)
                .size(64.dp)
                .clip(Shapes.circleShape),
            Alignment.Center
        ) {  // return@Box
            AsyncImage(
                model = iconLink,
                contentDescription = "chat_icon/$chatTitle",
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .heightIn(min = 180.dp)
                    .clip(Shapes.circleShape),
                error = painterResource(Res.drawable.ic_default_icon)
            )
            //endregion
        }
        //region: Chat Title
        Column(
            modifier = Modifier
                .padding(start = Dimensions.medium)
                .wrapContentSize()
                .fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = chatTitle,
                color = headlineColor,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                softWrap = true
            )

            if (lastMessage != null) {
                Text(
                    text = lastMessage,
                    color = tintColor,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    softWrap = true
                )
            }
        }
        //endregion
    }
}

@Preview
@Composable
fun ChatPPreview() {
    ChatPreview(
        modifier = Modifier,
        chatTitle = "Cool Name",
        iconLink = "",
        lastMessage = "hi",
        onClick = {}
    )
}