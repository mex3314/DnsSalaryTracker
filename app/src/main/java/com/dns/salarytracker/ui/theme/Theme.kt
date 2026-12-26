package com.dns.salarytracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Исходный акцент пользователя до адаптации палитры под светлую или тёмную тему. */
val LocalAccentColor = staticCompositionLocalOf { Color(0xFFF26B2E) }

// Светлая схема: primary — акцент, secondary — затемнённый тон,
// tertiary — приглушённый дополнительный оттенок; нейтрали тонированы акцентом.
private fun lightScheme(accent: AccentOption) = lightColorScheme(
    primary = accent.value,
    onPrimary = accent.value.onColor(),
    primaryContainer = accent.container,
    onPrimaryContainer = accent.dark,
    secondary = accent.value.darken(0.28f),
    onSecondary = White,
    secondaryContainer = accent.value.lighten(0.78f),
    onSecondaryContainer = accent.value.darken(0.45f),
    tertiary = accent.value.shiftHue(180f, 0.55f),
    onTertiary = accent.value.shiftHue(180f, 0.55f).onColor(),
    tertiaryContainer = accent.value.shiftHue(180f, 0.55f).lighten(0.78f),
    onTertiaryContainer = accent.value.shiftHue(180f, 0.55f).darken(0.45f),
    background = LightBackground.mix(accent.value, 0.04f),
    onBackground = LightOnBackground,
    surface = White.mix(accent.value, 0.015f),
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant.mix(accent.value, 0.05f),
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceTint = accent.value,
    outline = LightOutlineVariant,
    outlineVariant = LightOutlineVariant,
    error = Red,
    onError = Red.onColor(),
    inversePrimary = accent.dark,
    inverseSurface = DarkSurface,
    inverseOnSurface = DarkOnSurface,
)

// Тёмная схема: primary — светлый тон шкалы, контейнеры — тёмные уровни (800–900),
// нейтрали — тёмные тона с лёгкой акцентной тонировкой, как на референсе.
private fun darkScheme(accent: AccentOption) = darkColorScheme(
    primary = accent.value.lighten(0.28f),
    onPrimary = accent.dark,
    primaryContainer = accent.value.darken(0.45f),
    onPrimaryContainer = accent.value.lighten(0.55f),
    secondary = accent.value.darken(0.28f).lighten(0.35f),
    onSecondary = accent.value.darken(0.28f).lighten(0.35f).onColor(),
    secondaryContainer = accent.value.darken(0.28f).darken(0.55f),
    onSecondaryContainer = accent.value.darken(0.28f).lighten(0.5f),
    tertiary = accent.value.shiftHue(180f, 0.55f).lighten(0.35f),
    onTertiary = accent.value.shiftHue(180f, 0.55f).lighten(0.35f).onColor(),
    tertiaryContainer = accent.value.shiftHue(180f, 0.55f).darken(0.55f),
    onTertiaryContainer = accent.value.shiftHue(180f, 0.55f).lighten(0.5f),
    background = DarkBackground.mix(accent.value, 0.07f),
    onBackground = DarkOnBackground,
    surface = DarkSurface.mix(accent.value, 0.05f),
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant.mix(accent.value, 0.06f),
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = accent.value.lighten(0.28f),
    outline = DarkOutlineVariant,
    outlineVariant = DarkOutlineVariant,
    error = Red,
    onError = Red.onColor(),
    inversePrimary = accent.value,
    inverseSurface = LightSurface,
    inverseOnSurface = LightOnSurface,
)

@Composable
fun DnsSalaryTrackerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentId: String? = null,
    content: @Composable () -> Unit,
) {
    val accent = accentById(accentId)
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // На разных Android пользователи выставляют очень крупный системный шрифт (до 1.5–2.0):
    // от этого капсулы и кнопки ломаются в две строки. Мягко ограничиваем масштаб шрифта,
    // сохраняя комфортное чтение и стабильную вёрстку на любом экране.
    val baseDensity = LocalDensity.current
    val stableFontScale = baseDensity.fontScale.coerceIn(0.85f, 1.15f)
    val stableDensity = Density(density = baseDensity.density, fontScale = stableFontScale)
    CompositionLocalProvider(
        LocalAccentColor provides accent.value,
        LocalDensity provides stableDensity,
    ) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme(accent) else lightScheme(accent),
            typography = Typography,
            content = content,
        )
    }
}
