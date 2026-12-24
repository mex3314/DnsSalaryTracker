package com.dns.salarytracker.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Мягкая iOS-тень для карточек и плавающих плашек. */
fun Modifier.softShadow(radius: Dp = 24.dp, elevation: Dp = 8.dp): Modifier {
    val alpha = if (elevation >= 16.dp) 0.12f else 0.08f
    return this.shadow(
        elevation = elevation,
        shape = RoundedCornerShape(radius),
        ambientColor = Color.Black.copy(alpha = alpha),
        spotColor = Color.Black.copy(alpha = alpha),
    )
}

/** Радиус карточек по референсу. */
val AppCardShape = RoundedCornerShape(24.dp)
