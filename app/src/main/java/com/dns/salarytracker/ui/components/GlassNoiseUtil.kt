package com.dns.salarytracker.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.random.Random

/**
 * Тайловый шум 64x64 px для зернистости матового стекла (Liquid Glass):
 * монохромные микроточки с низкой прозрачностью, генерируются один раз.
 */
@Composable
fun rememberNoiseBitmap(size: Int = 64): ImageBitmap = remember(size) {
    val random = Random(42)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    for (x in 0 until size) {
        for (y in 0 until size) {
            val alpha = (random.nextFloat() * 0.05f + 0.02f).coerceIn(0.02f, 0.07f)
            val channel = if (random.nextBoolean()) 255 else 0
            val color = (alpha.coerceIn(0f, 1f) * 255).toInt().shl(24) or
                (channel shl 16) or (channel shl 8) or channel
            bitmap.setPixel(x, y, color)
        }
    }
    bitmap.asImageBitmap()
}
