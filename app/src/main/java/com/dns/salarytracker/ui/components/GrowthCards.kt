package com.dns.salarytracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dns.salarytracker.data.model.SalaryGrowth
import com.dns.salarytracker.ui.theme.Green
import com.dns.salarytracker.ui.theme.LocalAccentColor
import com.dns.salarytracker.ui.theme.Red

@Composable
fun SalaryOverview(growth: SalaryGrowth) {
    val accent = LocalAccentColor.current
    val targetProgress = if (growth.forecastSalary > 0L) {
        (growth.currentSalary.toFloat() / growth.forecastSalary.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val progress = remember { Animatable(0f) }
    LaunchedEffect(targetProgress) {
        progress.animateTo(
            targetValue = targetProgress,
            animationSpec = tween(850, easing = FastOutSlowInEasing),
        )
    }

    Card(
        modifier = Modifier.softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Динамика зарплаты",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = accent.copy(alpha = 0.14f)
                Canvas(modifier = Modifier.size(220.dp)) {
                    val stroke = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke,
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(accent.copy(alpha = 0.7f), accent, accent.copy(alpha = 0.9f)),
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        style = stroke,
                    )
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
                            "${(targetProgress * 100).toInt()}% от прогноза"
                        } else "Текущая зарплата",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Прогноз: ${formatMoney(growth.forecastSalary)} · Бонусы: ${formatMoney(growth.totalBonus)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DeltaCard(
                    modifier = Modifier.weight(1f),
                    title = "За вчера",
                    value = formatSignedMoney(growth.yesterdayDelta),
                    valueColor = deltaColor(growth.yesterdayDelta),
                    subtitle = if (growth.hasYesterdaySnapshot) "Сравнение со снимком" else "Нет снимка за вчера",
                )
                DeltaCard(
                    modifier = Modifier.weight(1f),
                    title = "За месяц",
                    value = formatSignedMoney(growth.monthDelta),
                    valueColor = deltaColor(growth.monthDelta),
                    subtitle = "С ${growth.monthStartDate}",
                )
            }
        }
    }
}

@Composable
private fun DeltaCard(
    title: String,
    value: String,
    valueColor: Color,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = valueColor)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun GrowthCards(growth: SalaryGrowth) {
    SalaryOverview(growth)
}

private fun deltaColor(delta: Long): Color = when {
    delta > 0 -> Green
    delta < 0 -> Red
    else -> Color.Unspecified
}
