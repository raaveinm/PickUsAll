@file:Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")

package com.raaveinm.pickusall.core.designsystem.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

actual object PlatformSpecificDim {
    actual val systemBarsPadding: PaddingValues
        @Composable get() = WindowInsets.systemBars.asPaddingValues()
    actual val contentPaddingMedium: Dp
        get() = 32.dp
    actual val contentPaddingLarge: Dp
        get() = 144.dp
    actual val contentPaddingAdvanced: Dp
        get() = 256.dp
    actual val paddingStoreScreen: Dp
        get() = 0.dp
    actual val storeNavPadding: Dp
        get() = Dimensions.paddingAverage
}