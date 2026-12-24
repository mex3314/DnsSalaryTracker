package com.dns.salarytracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dns.salarytracker.data.model.SalaryGrowth
import com.dns.salarytracker.ui.theme.LocalAccentColor

private data class ChartPart(val label: String, val value: Long, val color: Color)

@Composable
fun SalaryOverview(growth: SalaryGrowth, onClick: (() -> Unit)? = null) {
    val accent = LocalAccentColor.current
    val progressPercent = if (growth.forecastSalary > 0L) {
        (growth.currentSalary.toFloat() / growth.forecastSalary.toFloat() * 100f).coerceIn(0f, 100f)
    } else 0f
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(growth.currentSalary, growth.oklad, growth.fixedBonus) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
    }

    val variablePart = (growth.currentSalary - growth.oklad - growth.fixedBonus).coerceAtLeast(0L)
    val parts = listOf(
        ChartPart("Оклад", growth.oklad, Color(0xFF3B82F6)),
        ChartPart("Фикс. премия", growth.fixedBonus, Color(0xFF8B5CF6)),
        ChartPart("Премии и доплаты", variablePart, Color(0xFFF59E0B)),
    ).filter { it.value > 0L }.ifEmpty {
        listOf(ChartPart("Текущая зарплата", growth.currentSalary.coerceAtLeast(0L), accent))
    }
    val partsTotal = parts.sumOf { it.value }.coerceAtLeast(1L)

    Card(
        modifier = Modifier
            .softShadow()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Состав и динамика зарплаты",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(modifier = Modifier.size(220.dp)) {
                    val stroke = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Butt)
                    drawArc(trackColor, -90f, 360f, false, style = stroke)
                    var angle = -90f
                    val gap = if (parts.size > 1) 3f else 0f
                    parts.forEach { part ->
                        val sweep = 360f * (part.value.toFloat() / partsTotal.toFloat()) * reveal.value
                        drawArc(
                            color = part.color,
                            startAngle = angle + gap / 2,
                            sweepAngle = (sweep - gap).coerceAtLeast(0f),
                            useCenter = false,
                            style = stroke,
                        )
                        angle += 360f * (part.value.toFloat() / partsTotal.toFloat())
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatMoney(growth.currentSalary),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (growth.forecastSalary > 0L) {
                            "${progressPercent.toInt()}% от прогноза"
                        } else "Текущая зарплата",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parts.forEach { part ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape)) {
                            Canvas(Modifier.size(10.dp)) { drawCircle(part.color) }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            part.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            formatMoney(part.value),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Прогноз ЗП", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(growth.forecastSalary), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Премия Общая", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(growth.totalBonus), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (onClick != null) {
                Text(
                    "Нажмите — открыть последний снимок",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun GrowthCards(growth: SalaryGrowth) = SalaryOverview(growth)
