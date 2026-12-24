package com.dns.salarytracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.model.BonusBreakdown
import com.dns.salarytracker.data.model.EmployeeRole
import com.dns.salarytracker.data.model.SnapshotChange
import com.dns.salarytracker.data.model.SalaryTimeline
import com.dns.salarytracker.data.model.StatsBreakdown
import com.dns.salarytracker.ui.components.formatMoney
import com.dns.salarytracker.ui.components.formatSignedMoney
import com.dns.salarytracker.ui.components.softShadow
import kotlinx.coroutines.flow.emptyFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fullRussianDate = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru", "RU"))
private val shortDayMonth = DateTimeFormatter.ofPattern("dd.MM", Locale("ru", "RU"))

@Composable
fun PayoutsScreen(selectedEmployeeId: Long?, requestedDate: String? = null) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val snapshots by remember(selectedEmployeeId) {
        if (selectedEmployeeId != null) db.snapshotDao().observeSnapshots(selectedEmployeeId)
        else emptyFlow()
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val stores by db.catalogDao().observeStores()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val employees by db.catalogDao().observeEmployees()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val sorted = remember(snapshots) { snapshots.sortedBy { it.date } }
    var selectedDate by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }

    LaunchedEffect(sorted, requestedDate, selectedEmployeeId) {
        if (sorted.isEmpty()) {
            selectedDate = null
            return@LaunchedEffect
        }
        val fromRequest = requestedDate?.takeIf { req -> sorted.any { it.date == req } }
        val currentValid = selectedDate?.takeIf { cur -> sorted.any { it.date == cur } }
        selectedDate = fromRequest ?: currentValid ?: sorted.last().date
    }

    val yesterdayChange = remember(sorted) { SalaryTimeline.yesterdayChange(sorted) }
    val currentSnapshot = sorted.firstOrNull { it.date == selectedDate } ?: sorted.lastOrNull()
    val selectedChange = remember(sorted, currentSnapshot?.date) {
        currentSnapshot?.let { SalaryTimeline.changeForDate(sorted, it.date) }
    }
    val previousSnapshot = sorted.firstOrNull { it.date == selectedChange?.previousDate }
    val storeName = stores.firstOrNull { it.id == currentSnapshot?.storeId }?.name
    val employeeRole = EmployeeRole.subtitle(employees.firstOrNull { it.id == selectedEmployeeId }?.position)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Выплаты и снимки",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (sorted.isEmpty()) "Основные значения, премии и статистика"
                    else "Снимков сохранено: ${sorted.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            selectedEmployeeId == null -> item(key = "empty_employee") {
                MessageCard("Сначала выберите сотрудника на главном экране.")
            }
            sorted.isEmpty() -> item(key = "empty_snapshots") {
                MessageCard("Пока нет снимков. Нажмите «Обновить зарплату» на главной, чтобы загрузить данные из таблицы.")
            }
            else -> {
                item(key = "yesterday_summary") {
                    YesterdaySummaryCard(change = yesterdayChange)
                }

                currentSnapshot?.let { current ->
                    item(key = "main_${current.date}") {
                        MainSalaryCard(
                            snapshot = current,
                            change = selectedChange,
                            storeName = storeName,
                            roleSubtitle = employeeRole,
                        )
                    }

                    item(key = "bonuses_${current.date}") {
                        BonusesCard(snapshot = current, previous = previousSnapshot)
                    }

                    item(key = "stats_${current.date}") {
                        StatisticsCard(snapshot = current)
                    }

                    item(key = "history_header") {
                        Text(
                            "История снимков",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    items(sorted.asReversed(), key = { "history_${it.date}" }) { snapshot ->
                        val itemChange = remember(sorted, snapshot.date) {
                            SalaryTimeline.changeForDate(sorted, snapshot.date)
                        }
                        val isSelected = snapshot.date == current.date
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .softShadow(radius = 18.dp, elevation = 3.dp)
                                .clickable { selectedDate = snapshot.date },
                            shape = RoundedCornerShape(20.dp),
                            border = if (isSelected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        formatFullDate(snapshot.date),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        periodCaption(itemChange),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        formatMoney(snapshot.currentSalary),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    itemChange?.salaryDelta?.let { delta ->
                                        Text(
                                            formatSignedMoney(delta),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = deltaColor(delta),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YesterdaySummaryCard(change: SnapshotChange?) {
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val yesterday = LocalDate.now().minusDays(1)
            Text(
                "Заработано за вчера (${yesterday.format(shortDayMonth)})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (change?.salaryDelta != null) {
                Text(
                    formatSignedMoney(change.salaryDelta),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = deltaColor(change.salaryDelta),
                )
                Text(
                    "Изменение премий: ${formatSignedMoney(change.bonusDelta ?: 0L)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    periodCaption(change),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (change != null) {
                Text(
                    "Снимок за вчера есть, но нет предыдущего снимка",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Прибавка появится, когда в таблице появится снимок за позавчера или более раннюю дату.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Нет снимка за вчерашний день",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Прибавка появится, когда в таблице будут снимки за вчера и предыдущий день.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MainSalaryCard(
    snapshot: DailySnapshotEntity,
    change: SnapshotChange?,
    storeName: String?,
    roleSubtitle: String?,
) {
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                formatFullDate(snapshot.date),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!storeName.isNullOrBlank()) {
                Text(
                    "Лист магазина: $storeName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (!roleSubtitle.isNullOrBlank()) {
                Text(
                    roleSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Выделенная «Текущая ЗП» — главное число снимка.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(20.dp),
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Текущая ЗП",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    formatMoney(snapshot.currentSalary),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (change?.salaryDelta != null) {
                    Text(
                        "Прибавка: ${formatSignedMoney(change.salaryDelta)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = deltaColor(change.salaryDelta),
                    )
                }
            }

            Text(
                periodCaption(change),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailRow("Оклад", formatMoney(snapshot.oklad))
            DetailRow("Фикс премия за Уровень", formatMoney(snapshot.fixedBonus))
            DetailRow("Премия Общая", formatMoney(snapshot.totalBonus))
            DetailRow("Прогноз ЗП", formatMoney(snapshot.forecastSalary), highlight = true)
        }
    }
}

@Composable
private fun BonusesCard(snapshot: DailySnapshotEntity, previous: DailySnapshotEntity?) {
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Премии по категориям",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val bonusEntries = remember(snapshot.bonusDetails, previous?.bonusDetails, previous?.date) {
                BonusBreakdown.compare(
                    currentJson = snapshot.bonusDetails,
                    previousJson = previous?.bonusDetails,
                    hasPreviousSnapshot = previous != null,
                )
            }
            if (bonusEntries.isEmpty()) {
                Text(
                    "Для этого снимка нет категорий премий.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (previous != null) {
                    Text(
                        "Прибавка указана относительно снимка ${shortDate(previous.date)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                bonusEntries.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.label,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                formatMoney(entry.value),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            entry.delta?.let { delta ->
                                if (delta != 0L) {
                                    Text(
                                        formatSignedMoney(delta),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = deltaColor(delta),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsCard(snapshot: DailySnapshotEntity) {
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Статистика",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Количество и объём работ из блока «Статистика» — не деньги, в премии не складываются.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val stats = remember(snapshot.statsDetails) { StatsBreakdown.parse(snapshot.statsDetails) }
            if (stats.isEmpty()) {
                Text(
                    "Нажмите «Обновить зарплату» на главной — блок «Статистика» загрузится из таблицы.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                stats.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            entry.label,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            entry.value.replace('.', ','),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MessageCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Text(
            text,
            modifier = Modifier.padding(18.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun deltaColor(value: Long): Color = when {
    value > 0L -> Color(0xFF16A34A)
    value < 0L -> Color(0xFFDC2626)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun periodCaption(change: SnapshotChange?): String = when {
    change == null || change.previousDate == null -> "Нет предыдущего снимка для сравнения"
    change.isExactPreviousDay -> "Период: относительно снимка за позавчера (${shortDate(change.previousDate)})"
    else -> "Период: от предыдущего доступного снимка ${shortDate(change.previousDate)} (не за 1 день)"
}

private fun formatFullDate(iso: String): String =
    runCatching {
        LocalDate.parse(iso).format(fullRussianDate).replaceFirstChar { it.uppercase() }
    }.getOrDefault(iso)

private fun shortDate(iso: String?): String =
    iso?.let { runCatching { LocalDate.parse(it).format(shortDayMonth) }.getOrDefault(it) }.orEmpty()
