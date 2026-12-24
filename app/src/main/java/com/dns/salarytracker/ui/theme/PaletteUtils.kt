package com.dns.salarytracker.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Смешивание двух цветов: weight — доля [other] (0f..1f). */
fun Color.mix(other: Color, weight: Float): Color {
    val w = weight.coerceIn(0f, 1f)
    return Color(
        red = red * (1f - w) + other.red * w,
        green = green * (1f - w) + other.green * w,
        blue = blue * (1f - w) + other.blue * w,
        alpha = alpha,
    )
}

fun Color.darken(f: Float): Color = mix(Black, f)
fun Color.lighten(f: Float): Color = mix(White, f)

/** Относительная яркость (WCAG) для выбора белого/чёрного текста на цвете. */
fun Color.luminance(): Float {
    fun linear(c: Float) = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).let { it * it * it }
    return 0.2126f * linear(red) + 0.7152f * linear(green) + 0.0722f * linear(blue)
}

/** Белый или чёрный — тот, что контрастнее на [this]. */
fun Color.onColor(): Color = if (luminance() > 0.35f) Black else White

private fun Color.toHsv(): Triple<Float, Float, Float> {
    val mx = maxOf(red, green, blue)
    val mn = minOf(red, green, blue)
    val d = mx - mn
    val h = when {
        d == 0f -> 0f
        mx == red -> ((green - blue) / d % 6f + 6f) % 6f * 60f
        mx == green -> ((blue - red) / d + 2f) * 60f
        else -> ((red - green) / d + 4f) * 60f
    }
    return Triple(h, if (mx == 0f) 0f else d / mx, mx)
}

private fun hsvToColor(h: Float, s: Float, v: Float): Color {
    val sector = ((h % 360f + 360f) % 360f) / 60f
    val c = v * s
    val x = c * (1f - abs(sector % 2f - 1f))
    val (r, g, b) = when (sector.toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = v - c
    return Color(r + m, g + m, b + m)
}

/** Сдвиг оттенка на [degrees] и приглушение насыщенности — база для tertiary. */
fun Color.shiftHue(degrees: Float, saturationFactor: Float = 0.6f): Color {
    val (h, s, v) = toHsv()
    return hsvToColor(h + degrees, (s * saturationFactor).coerceIn(0f, 1f), v)
}
