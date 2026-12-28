package com.raaveinm.picasso.ui.settings.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.raaveinm.picasso.ui.settings.fragments.SwitchSetting
import com.raaveinm.picasso.ui.settings.viewmodel.SettingsViewModel
import com.raaveinm.pickusall.core.designsystem.theme.Dimensions
import com.raaveinm.pickusall.core.designsystem.theme.PlatformSpecificDim
import org.jetbrains.compose.resources.stringResource
import pickusall.shared.generated.resources.Res
import pickusall.shared.generated.resources.notification_display
import pickusall.shared.generated.resources.notification_display_private
import pickusall.shared.generated.resources.notification_display_with_text

@Composable
fun ApplicationScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val showMessageText by viewModel.showMessageTextInNotifications.collectAsState()

    LazyVerticalGrid(
        modifier = modifier.padding(horizontal = Dimensions.medium),
        columns = GridCells.Adaptive(minSize = 400.dp),
        contentPadding = PaddingValues(
            top = PlatformSpecificDim.contentPaddingMedium,
            bottom = PlatformSpecificDim.contentPaddingLarge
        )
    ) {
        item {
            SwitchSetting(
                listOfOptions = listOf(
                    stringResource(Res.string.notification_display_private),
                    stringResource(Res.string.notification_display_with_text)
                ),
                selectedOption = if (showMessageText) 1 else 0,
                onSelected = { viewModel.setShowMessageTextInNotifications(it == 1) },
                settingNameRes = Res.string.notification_display,
                asColumn = true
            )
        }
    }
}
