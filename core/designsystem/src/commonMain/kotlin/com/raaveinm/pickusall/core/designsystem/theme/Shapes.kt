package com.raaveinm.pickusall.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

//
// Created by Kirill "Raaveinm" on 8/4/26.
//

object Shapes {
    const val EXTRA_SMALL_SHAPE = 6
    const val SMALL_SHAPE = 8
    const val AVERAGE_SHAPE = 12

    val roundedExtraSmall = RoundedCornerShape(EXTRA_SMALL_SHAPE)
    val roundedSmall = RoundedCornerShape(SMALL_SHAPE)
    val roundedAverage = RoundedCornerShape(AVERAGE_SHAPE)
    val roundedSmoother = RoundedCornerShape(16)
    val roundedSmoothest = RoundedCornerShape(32)
    val circleShape = RoundedCornerShape(100)

    val incomeChatShape = RoundedCornerShape(0, AVERAGE_SHAPE, AVERAGE_SHAPE, AVERAGE_SHAPE)
    val outcomeShape =  RoundedCornerShape(AVERAGE_SHAPE, AVERAGE_SHAPE, 0, AVERAGE_SHAPE)

    val sideBarCardShape = RoundedCornerShape(32.dp,8.dp,8.dp,32.dp)
}
