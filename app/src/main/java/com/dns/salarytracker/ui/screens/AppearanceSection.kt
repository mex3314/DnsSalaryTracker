package com.dns.salarytracker.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dns.salarytracker.ui.components.softShadow
import com.dns.salarytracker.ui.theme.AccentOptions
import com.dns.salarytracker.ui.theme.ThemeMode
import com.dns.salarytracker.ui.theme.accentById
import kotlin.math.roundToInt

@Composable
fun AppearanceSection(
    themeMode: String,
    accentId: String,
    onThemeSelected: (ThemeMode) -> Unit,
    onAccentSelected: (String) -> Unit,
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val customColor = accentById(accentId).value

    Card(
        modifier = Modifier.softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSectionHeader(
                icon = Icons.Outlined.Palette,
                title = "Оформление и тема",
                subtitle = "Светлая, тёмная тема и акцентный цвет",
            )
            Text("Тема", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            AnimatedThemeSelector(themeMode, onThemeSelected)
            Text("Акцент", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)

            val cells: List<Any> = AccentOptions + CUSTOM_COLOR_CELL
            cells.chunked(5).forEach { rowCells ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (index in 0 until 5) {
                        val cell = rowCells.getOrNull(index)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            when (cell) {
                                is com.dns.salarytracker.ui.theme.AccentOption ->
                                    AccentDot(cell.value, cell.id == accentId) { onAccentSelected(cell.id) }
                                CUSTOM_COLOR_CELL ->
                                    CustomDot(customColor, accentId.startsWith("custom:")) {
                                        showCustomDialog = true
                                    }
                            }
                        }
                    }
                }
            }

            TextButton(
                onClick = {
                    onThemeSelected(ThemeMode.SYSTEM)
                    onAccentSelected("orange")
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Icon(
                    Icons.Outlined.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text("Сбросить оформление", color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (showCustomDialog) {
        CustomColorDialog(
            initialColor = customColor,
            onDismiss = { showCustomDialog = false },
            onConfirm = { color ->
                val hex = "%06X".format(color.toArgb() and 0xFFFFFF)
                onAccentSelected("custom:#$hex")
                showCustomDialog = false
            },
        )
    }
}

@Composable
private fun AnimatedThemeSelector(themeMode: String, onThemeSelected: (ThemeMode) -> Unit) {
    val selectedIndex = ThemeMode.entries.indexOfFirst { it.name == themeMode }.coerceAtLeast(0)
    val density = LocalDensity.current
    val indicatorOffset = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(3.dp),
    ) {
        val tabWidthPx = with(density) { maxWidth.toPx() } / ThemeMode.entries.size
        LaunchedEffect(selectedIndex, tabWidthPx) {
            if (!initialized) {
                indicatorOffset.snapTo(selectedIndex * tabWidthPx)
                initialized = true
            } else {
                indicatorOffset.animateTo(
                    targetValue = selectedIndex * tabWidthPx,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                )
            }
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.value.roundToInt(), 0) }
                .width(with(density) { tabWidthPx.toDp() })
                .fillMaxHeight()
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            ThemeMode.entries.forEach { mode ->
                val selected = mode == ThemeMode.entries[selectedIndex]
                val color by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "themeLabelColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { onThemeSelected(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label(),
                        color = color,
                        maxLines = 1,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

private fun ThemeMode.label(): String = when (this) {
    ThemeMode.SYSTEM -> "Системная"
    ThemeMode.LIGHT -> "Светлая"
    ThemeMode.DARK -> "Тёмная"
}

private val CUSTOM_COLOR_CELL = Any()

@Composable
private fun selectionRingColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) Color(0xFFD9DCE6) else MaterialTheme.colorScheme.onSurface
}

@Composable
private fun AccentDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(if (selected) 48.dp else 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else color)
            .then(if (selected) Modifier.border(2.dp, selectionRingColor(), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(color))
        }
    }
}

@Composable
private fun CustomDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(if (selected) 48.dp else 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) color else MaterialTheme.colorScheme.surfaceVariant)
            .then(if (selected) Modifier.border(2.dp, selectionRingColor(), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(color))
        } else {
            Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CustomColorDialog(
    initialColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit,
) {
    var red by remember { mutableStateOf(initialColor.red * 255f) }
    var green by remember { mutableStateOf(initialColor.green * 255f) }
    var blue by remember { mutableStateOf(initialColor.blue * 255f) }
    val preview = Color(red = red / 255f, green = green / 255f, blue = blue / 255f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Свой цвет") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(preview)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
                ColorSlider("Красный", red) { red = it }
                ColorSlider("Зелёный", green) { green = it }
                ColorSlider("Синий", blue) { blue = it }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(preview) }) { Text("Применить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun ColorSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Column {
        Text("$label: ${value.toInt()}", style = MaterialTheme.typography.bodySmall)
        Slider(value = value, onValueChange = onValueChange, valueRange = 0f..255f)
    }
}
