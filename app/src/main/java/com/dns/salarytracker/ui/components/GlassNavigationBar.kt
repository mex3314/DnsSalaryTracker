package com.dns.salarytracker.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dns.salarytracker.ui.theme.LocalAccentColor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/** Один пункт Liquid Glass навигации. */
data class GlassNavItem(
    val id: String,
    val label: String,
    @DrawableRes val iconRes: Int,
)

/**
 * Liquid Glass панель: отдельный перетекающий индикатор, стеклянное размытие и капсула.
 * Активный цвет индикатора всегда совпадает с выбранным пользователем акцентом.
 */
@Composable
fun GlassNavigationBar(
    items: List<GlassNavItem>,
    selectedId: String,
    onItemSelected: (GlassNavItem) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val localHazeState = remember { HazeState() }
    val state = hazeState ?: localHazeState
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accent = LocalAccentColor.current
    val shape = RoundedCornerShape(40.dp)

    val glassColor = if (isDark) {
        Color(0xFF19191C).copy(alpha = 0.60f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }
    val borderColor = accent.copy(alpha = if (isDark) 0.26f else 0.18f)
    val highlightBrush = Brush.verticalGradient(
        listOf(
            accent.copy(alpha = if (isDark) 0.16f else 0.10f),
            Color.White.copy(alpha = if (isDark) 0.04f else 0.18f),
            Color.Transparent,
        ),
    )
    val shadowColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .hazeEffect(state) {
                blurRadius = 24.dp
                backgroundColor = glassColor
                noiseFactor = 0.035f
            }
            .clip(shape)
            .background(highlightBrush, shape)
            .border(1.dp, borderColor, shape)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidNavContent(
            items = items,
            selectedId = selectedId,
            onItemSelected = onItemSelected,
        )
    }
}

@Composable
private fun LiquidNavContent(
    items: List<GlassNavItem>,
    selectedId: String,
    onItemSelected: (GlassNavItem) -> Unit,
) {
    val accent = LocalAccentColor.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    var pressedId by remember { mutableStateOf<String?>(null) }
    var isMoving by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }
    val offsetAnimatable = remember { Animatable(0f) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val count = items.size.coerceAtLeast(1)
        val tabWidthDp = maxWidth / count
        val tabWidthPx = with(density) { tabWidthDp.toPx() }

        LaunchedEffect(selectedIndex, tabWidthPx) {
            val target = selectedIndex * tabWidthPx
            if (!initialized) {
                offsetAnimatable.snapTo(target)
                initialized = true
            } else {
                isMoving = true
                try {
                    offsetAnimatable.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.80f,
                            stiffness = 290f,
                            visibilityThreshold = 0.5f,
                        ),
                    )
                } finally {
                    isMoving = false
                }
            }
        }

        val scaleX by animateFloatAsState(
            targetValue = when {
                pressedId != null -> 1.10f
                isMoving -> 1.07f
                else -> 1f
            },
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 260f),
            label = "liquidDropScaleX",
        )
        val scaleY by animateFloatAsState(
            targetValue = when {
                pressedId != null -> 0.91f
                isMoving -> 0.94f
                else -> 1f
            },
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 260f),
            label = "liquidDropScaleY",
        )

        Box(modifier = Modifier.fillMaxSize()) {
            // Отдельный абсолютный слой активной пилюли.
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetAnimatable.value.roundToInt(), 0) }
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        this.scaleX = scaleX
                        this.scaleY = scaleY
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.88f), accent, accent.copy(alpha = 0.94f)),
                        ),
                    ),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEach { item ->
                    LiquidNavItemView(
                        item = item,
                        isSelected = item.id == selectedId,
                        onPressChange = { pressed ->
                            pressedId = if (pressed) item.id else null
                        },
                        onClick = { onItemSelected(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.LiquidNavItemView(
    item: GlassNavItem,
    isSelected: Boolean,
    onPressChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) Color.White else scheme.onSurfaceVariant,
        animationSpec = tween(380),
        label = "liquidNavIconTint",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else scheme.onSurfaceVariant,
        animationSpec = tween(380),
        label = "liquidNavLabelColor",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f),
        label = "liquidNavIconScale",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { selected = isSelected }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChange(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onPressChange(false)
                    }
                }
            },
    ) {
        Image(
            painter = painterResource(item.iconRes),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconTint, BlendMode.SrcIn),
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Text(
            text = item.label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
