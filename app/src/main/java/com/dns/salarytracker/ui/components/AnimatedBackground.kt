package com.dns.salarytracker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.dns.salarytracker.ui.theme.LocalAccentColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientSpot(
    val x: Float,
    val y: Float,
    val radius: Float,
    val durationMs: Int,
    val strength: Float,
    val driftX: Float,
    val driftY: Float,
)

/**
 * Мягкий ambient glow: три асимметричных пятна по краям экрана, центр остаётся чистым.
 * Оттенок и плотность зависят от выбранного пользователем акцента и текущей темы.
 */
@Composable
fun AmbientBackground(modifier: Modifier = Modifier, dark: Boolean = false) {
    val accent = LocalAccentColor.current
    val animatedAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = tween(500),
        label = "ambientAccentColor",
    )
    val baseColor by animateColorAsState(
        targetValue = if (dark) Color(0xFF090A12) else Color(0xFFF7F8FC),
        animationSpec = tween(500),
        label = "ambientBaseColor",
    )

    val transition = rememberInfiniteTransition(label = "ambientGlowPulse")
    val phases = spots.map { spot ->
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(spot.durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ambientPulse${spot.durationMs}",
        )
        phase
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = baseColor)
        spots.forEachIndexed { index, spot ->
            val cycle = (phases[index] * 2f * PI).toFloat()
            val pulse = (1f - cos(cycle)) / 2f
            val baseMinAlpha = if (dark) 0.18f else 0.12f
            val baseMaxAlpha = if (dark) 0.28f else 0.20f
            val minAlpha = baseMinAlpha * spot.strength
            val maxAlpha = baseMaxAlpha * spot.strength
            val alpha = minAlpha + (maxAlpha - minAlpha) * pulse
            val scale = 0.95f + (1.08f - 0.95f) * pulse
            val cx = size.width * (spot.x + sin(cycle) * spot.driftX)
            val cy = size.height * (spot.y + cos(cycle) * spot.driftY)
            val radius = spot.radius * size.minDimension * scale

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedAccent.copy(alpha = alpha),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
    }
}

/** Прежнее название сохранено для совместимости с вызовами экрана. */
@Composable
fun AnimatedBackground(modifier: Modifier = Modifier, dark: Boolean = false) {
    AmbientBackground(modifier = modifier, dark = dark)
}

private val spots = listOf(
    AmbientSpot(
        x = 0.06f, y = 0.08f, radius = 0.72f,
        durationMs = 6400, strength = 1.0f, driftX = 0.035f, driftY = 0.022f,
    ),
    AmbientSpot(
        x = 0.94f, y = 0.88f, radius = 0.68f,
        durationMs = 7000, strength = 0.94f, driftX = -0.04f, driftY = -0.025f,
    ),
    AmbientSpot(
        x = 1.02f, y = 0.42f, radius = 0.52f,
        durationMs = 5800, strength = 0.76f, driftX = -0.025f, driftY = 0.03f,
    ),
)
