package com.raaveinm.picasso.ui.settings.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.raaveinm.picasso.ui.app.viewmodel.AppViewModel
import com.raaveinm.picasso.ui.settings.viewmodel.SettingsViewModel

//
// Created by Kirill "Raaveinm" on 10/3/26.
//

// Behavior settings are platform related - Keybinding won't be relevant for mobile
// but if there will be attached physical keyboard - default bindings will be handled

@Composable
expect fun BehaviourScreen(
    viewModel: SettingsViewModel,
    appViewModel: AppViewModel,
    modifier: Modifier = Modifier
)
