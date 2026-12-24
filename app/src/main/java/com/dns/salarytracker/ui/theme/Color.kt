package com.dns.salarytracker.ui.theme

import androidx.compose.ui.graphics.Color

// Токены из finance.html: фон/карточки/текст/линии в светлой и тёмной теме.
val LightBackground = Color(0xFFF5F5F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F2F5)
val LightOnBackground = Color(0xFF171A21)
val LightOnSurface = Color(0xFF171A21)
val LightOnSurfaceVariant = Color(0xFF8A90A0)
val LightOutlineVariant = Color(0xFFE7E9EF)

val DarkBackground = Color(0xFF0F1218)
val DarkSurface = Color(0xFF1B202B)
val DarkSurfaceVariant = Color(0xFF242B3A)
val DarkOnBackground = Color(0xFFF2F4F8)
val DarkOnSurface = Color(0xFFF2F4F8)
val DarkOnSurfaceVariant = Color(0xFF9AA3B5)
val DarkOutlineVariant = Color(0xFF272D3B)

val Green = Color(0xFF1FA968)
val Red = Color(0xFFE5484D)
val Amber = Color(0xFFE8A13A)
val White = Color(0xFFFFFFFF)
val Black = Color(0xFF000000)

// Акценты по присланной палитре Colors: value — средний тон (500), container — светлый 5-й тон,
// dark — тёмный 900-й тон шкалы (для onPrimaryContainer, secondary, тёмной темы).
data class AccentOption(val id: String, val label: String, val value: Color, val container: Color, val dark: Color)

val AccentOptions = listOf(
    AccentOption("orange", "Orange", Color(0xFFF38A2A), Color(0xFFFBC9A0), Color(0xFFA34D0A)),
    AccentOption("red", "Red", Color(0xFFE53935), Color(0xFFF9C0C0), Color(0xFF8E1B1B)),
    AccentOption("mustard", "Mustard", Color(0xFFE8A13A), Color(0xFFF8D9A0), Color(0xFF8A5A12)),
    AccentOption("yellow", "Yellow", Color(0xFFF2C94C), Color(0xFFFBE79A), Color(0xFFA8860B)),
    AccentOption("lime", "Lime", Color(0xFF86B93C), Color(0xFFCDE8A0), Color(0xFF4A7014)),
    AccentOption("green", "Green", Color(0xFF1FA968), Color(0xFFA9E6C3), Color(0xFF0E5C38)),
    AccentOption("mint", "Mint", Color(0xFF00B8A9), Color(0xFFA7E8D8), Color(0xFF00695C)),
    AccentOption("turquoise", "Turquoise", Color(0xFF17A9B8), Color(0xFFA8E4EA), Color(0xFF005B66)),
    AccentOption("blue", "Blue", Color(0xFF2E7CF6), Color(0xFFA9CFFB), Color(0xFF123E8C)),
    AccentOption("periwinkle", "Periwinkle", Color(0xFF6C7FE8), Color(0xFFC5CBF5), Color(0xFF2E3A8F)),
    AccentOption("purple", "Purple", Color(0xFF9B5DE5), Color(0xFFD8BFF2), Color(0xFF4B1D8F)),
    AccentOption("pink", "Pink", Color(0xFFE5488C), Color(0xFFF7B8DC), Color(0xFF8E1E4A)),
    AccentOption("plum", "Plum", Color(0xFFB8327A), Color(0xFFF2B8D8), Color(0xFF5C1038)),
)

val DefaultAccent: AccentOption = AccentOptions.first()

fun accentById(id: String?): AccentOption {
    AccentOptions.firstOrNull { it.id == id }?.let { return it }
    if (id?.startsWith("custom:") == true) {
        val hex = id.removePrefix("custom:").trimStart('#')
        if (hex.length == 6) {
            val value = runCatching {
                Color(
                    red = hex.substring(0, 2).toInt(16) / 255f,
                    green = hex.substring(2, 4).toInt(16) / 255f,
                    blue = hex.substring(4, 6).toInt(16) / 255f,
                )
            }.getOrNull()
            if (value != null) {
                return AccentOption(
                    id = id,
                    label = "Свой: #${hex.uppercase()}",
                    value = value,
                    container = value.lighten(0.72f),
                    dark = value.darken(0.45f),
                )
            }
        }
    }
    return DefaultAccent
}
