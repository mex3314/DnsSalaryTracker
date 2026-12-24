package com.dns.salarytracker.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.rotate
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
    val newestFirst = remember(sorted) { sorted.asReversed() }
    var expandedDate by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }
    var pendingScrollDate by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }
    var lastHandledRequest by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(sorted, requestedDate, selectedEmployeeId) {
        if (sorted.isEmpty()) return@LaunchedEffect
        val fromRequest = requestedDate?.takeIf { req -> sorted.any { it.date == req } }
        // Раскрываем день только по явному запросу (переход с диаграммы), а не при простом входе на вкладку.
        if (fromRequest != null && lastHandledRequest != fromRequest) {
            lastHandledRequest = fromRequest
            expandedDate = fromRequest
            pendingScrollDate = fromRequest
        }
    }

    LaunchedEffect(pendingScrollDate, newestFirst) {
        val target = pendingScrollDate ?: return@LaunchedEffect
        val index = newestFirst.indexOfFirst { it.date == target }
        if (index >= 0) {
            // 0 — заголовок, 1 — «за вчера», 2 — подпись истории, дни начинаются с индекса 3.
            listState.animateScrollToItem(3 + index)
        }
        pendingScrollDate = null
    }

    val yesterdayChange = remember(sorted) { SalaryTimeline.yesterdayChange(sorted) }
    val roleSubtitle = EmployeeRole.subtitle(employees.firstOrNull { it.id == selectedEmployeeId }?.position)

    LazyColumn(
        state = listState,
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

                item(key = "history_header") {
                    Column(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            "Снимки по дням",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Нажмите на дату — откроются премии, статистика и сравнение с прошлым днем.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(newestFirst, key = { "day_${it.date}" }) { snapshot ->
                    val isExpanded = expandedDate == snapshot.date
                    val itemChange = remember(sorted, snapshot.date) {
                        SalaryTimeline.changeForDate(sorted, snapshot.date)
                    }
                    val previous = remember(sorted, itemChange?.previousDate) {
                        sorted.firstOrNull { it.date == itemChange?.previousDate }
                    }
                    val storeName = stores.firstOrNull { it.id == snapshot.storeId }?.name
                    val rotation by animateFloatAsState(if (isExpanded) 180f else 0f, label = "chevron")

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .softShadow(radius = 18.dp, elevation = 3.dp)
                                .clickable {
                                    if (isExpanded) {
                                        expandedDate = null
                                    } else {
                                        expandedDate = snapshot.date
                                        pendingScrollDate = snapshot.date
                                    }
                                },
                            shape = RoundedCornerShape(20.dp),
                            border = if (isExpanded) {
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
                                        shortCompareCaption(itemChange),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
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
                                Icon(
                                    Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = if (isExpanded) "Свернуть" else "Открыть",
                                    modifier = Modifier.padding(start = 6.dp).rotate(rotation),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        if (isExpanded) {
                            MainSalaryCard(
                                snapshot = snapshot,
                                change = itemChange,
                                previous = previous,
                                storeName = storeName,
                                roleSubtitle = roleSubtitle,
                            )
                            BonusesCard(snapshot = snapshot, previous = previous)
                            StatisticsCard(snapshot = snapshot, previous = previous)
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
                    "«Премия Общая» за день: ${formatSignedMoney(change.bonusDelta ?: 0L)}",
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
    previous: DailySnapshotEntity?,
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
                "Значения за ${shortDate(snapshot.date)}",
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
                comparisonCaption(change),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CompareMoneyRow("Оклад", snapshot.oklad, previous?.oklad)
            CompareMoneyRow("Фикс премия за Уровень", snapshot.fixedBonus, previous?.fixedBonus)
            CompareMoneyRow("Премия Общая", snapshot.totalBonus, previous?.totalBonus)
            CompareMoneyRow("Прогноз ЗП", snapshot.forecastSalary, previous?.forecastSalary, highlight = true)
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
                "Премии и прибавка по категориям",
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
                            if (entry.delta != null) {
                                Text(
                                    formatSignedMoney(entry.delta),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = deltaColor(entry.delta),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsCard(snapshot: DailySnapshotEntity, previous: DailySnapshotEntity?) {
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
                "Статистика и прибавка за день",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Количество и объём работ — не рубли. Под числом указана разница с прошлым днем.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val stats = remember(snapshot.statsDetails, previous?.statsDetails, previous?.date) {
                StatsBreakdown.compare(
                    currentJson = snapshot.statsDetails,
                    previousJson = previous?.statsDetails,
                    hasPreviousSnapshot = previous != null,
                )
            }
            if (stats.isEmpty()) {
                Text(
                    "Нажмите «Обновить зарплату» на главной — блок «Статистика» загрузится из таблицы.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                stats.forEach { stat ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stat.label,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                stat.value,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (stat.deltaText != null && stat.deltaSign != null) {
                                Text(
                                    stat.deltaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = deltaColor(stat.deltaSign.toLong()),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareMoneyRow(label: String, current: Long, previous: Long?, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatMoney(current),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (previous != null) {
                val delta = current - previous
                Text(
                    formatSignedMoney(delta),
                    style = MaterialTheme.typography.labelSmall,
                    color = deltaColor(delta),
                )
            }
        }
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

private fun shortCompareCaption(change: SnapshotChange?): String = when {
    change?.previousDate == null -> "Первый сохранённый снимок"
    change.isExactPreviousDay -> "К прошлому дню (${shortDate(change.previousDate)})"
    else -> "К снимку ${shortDate(change.previousDate)}"
}

private fun comparisonCaption(change: SnapshotChange?): String = when {
    change?.previousDate == null -> "Сравнения нет: это первый снимок. Прибавка появится на следующий день."
    change.isExactPreviousDay -> "Сравнение с прошлым днем — снимком от ${shortDate(change.previousDate)}."
    else -> "Снимка за прошлый день нет — сравнение со снимком от ${shortDate(change.previousDate)} (период больше 1 дня)."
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
