package com.dns.salarytracker.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.model.BonusBreakdown
import com.dns.salarytracker.data.model.EmployeeRole
import com.dns.salarytracker.data.model.HistoryAnchor
import com.dns.salarytracker.data.model.SnapshotChange
import com.dns.salarytracker.data.model.SalaryTimeline
import com.dns.salarytracker.data.model.StatsBreakdown
import com.dns.salarytracker.ui.components.formatMoney
import com.dns.salarytracker.ui.components.formatSignedMoney
import com.dns.salarytracker.ui.components.softShadow
import kotlinx.coroutines.flow.emptyFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fullRussianDate = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru", "RU"))
private val shortDayMonth = DateTimeFormatter.ofPattern("dd.MM", Locale("ru", "RU"))

@OptIn(ExperimentalMaterial3Api::class)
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
    var anchorDate by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }
    var scrollToAnchorCard by remember(selectedEmployeeId) { mutableStateOf(false) }
    var selectedMonthKey by remember(selectedEmployeeId) { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val anchorResult = remember(sorted, anchorDate) {
        anchorDate?.let { date -> HistoryAnchor.findAnchor(sorted, date) }
    }
    val displayedSnapshots = remember(sorted, selectedMonthKey) {
        HistoryAnchor.filterByMonth(sorted, selectedMonthKey)
    }
    val daysStartIndex = 4 + if (anchorResult != null) 1 else 0

    LaunchedEffect(sorted, requestedDate, selectedEmployeeId) {
        if (sorted.isEmpty()) return@LaunchedEffect
        val fromRequest = requestedDate?.takeIf { req -> sorted.any { it.date == req } }
        // Раскрываем день только по явному запросу (переход с диаграммы), а не при простом входе на вкладку.
        if (fromRequest != null && lastHandledRequest != fromRequest) {
            lastHandledRequest = fromRequest
            selectedMonthKey = fromRequest.take(7)
            expandedDate = fromRequest
            pendingScrollDate = fromRequest
        }
    }

    LaunchedEffect(anchorResult, scrollToAnchorCard) {
        if (scrollToAnchorCard && anchorResult != null) {
            // Карточка «Срез на дату» стоит под «За вчера» — индекс 3.
            listState.animateScrollToItem(3)
            scrollToAnchorCard = false
        }
    }

    LaunchedEffect(pendingScrollDate, displayedSnapshots, daysStartIndex) {
        val target = pendingScrollDate ?: return@LaunchedEffect
        val index = displayedSnapshots.indexOfFirst { it.date == target }
        if (index >= 0) {
            listState.animateScrollToItem(daysStartIndex + index)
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
                    "Выплаты по дням",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (sorted.isEmpty()) "Основные значения, премии и статистика"
                    else "Записей сохранено: ${sorted.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "date_nav") {
            DateMonthNavCard(
                selectedMonthKey = selectedMonthKey,
                anchorDate = anchorDate,
                defaultMonthKey = sorted.lastOrNull()?.monthKey ?: LocalDate.now().toString().take(7),
                onMonthChange = { selectedMonthKey = it },
                onPickDateClick = { showDatePicker = true },
                onShowAllMonths = {
                    selectedMonthKey = null
                    anchorDate = null
                },
            )
        }

        when {
            selectedEmployeeId == null -> item(key = "empty_employee") {
                MessageCard("Сначала выберите сотрудника на главном экране.")
            }
            sorted.isEmpty() -> item(key = "empty_snapshots") {
                MessageCard("Пока нет записей. Нажмите «Обновить зарплату» на главной или загрузите историю из облака в «Настройках».")
            }
            else -> {
                item(key = "yesterday_summary") {
                    YesterdaySummaryCard(change = yesterdayChange)
                }

                if (anchorResult != null) {
                    item(key = "anchor_summary") {
                        AnchorSummaryCard(
                            result = anchorResult,
                            onOpenDay = { target ->
                                selectedMonthKey = target.monthKey
                                expandedDate = target.date
                                pendingScrollDate = target.date
                            },
                            onClose = { anchorDate = null },
                        )
                    }
                }

                item(key = "history_header") {
                    Column(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            if (selectedMonthKey != null) {
                                "Записи: ${HistoryAnchor.monthTitle(selectedMonthKey!!)}"
                            } else {
                                "Записи по дням"
                            },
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

                if (displayedSnapshots.isEmpty()) {
                    item(key = "empty_month") {
                        MessageCard(
                            "За выбранный месяц записей пока нет. Выберите другой месяц или загрузите историю из облака в «Настройках».",
                        )
                    }
                }

                items(displayedSnapshots, key = { "day_${it.date}" }) { snapshot ->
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
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        shortCompareCaption(itemChange),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        formatMoney(snapshot.currentSalary),
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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

    if (showDatePicker) {
        val context = LocalContext.current
        val ruConfig = remember(context) {
            Configuration(context.resources.configuration).apply { setLocale(Locale("ru", "RU")) }
        }
        CompositionLocalProvider(LocalConfiguration provides ruConfig) {
            val initialMillis = remember(anchorDate) {
                runCatching { LocalDate.parse(anchorDate ?: LocalDate.now().toString()) }
                    .getOrDefault(LocalDate.now())
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        val chosen = pickerState.selectedDateMillis?.let { millis ->
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                        if (chosen != null) {
                            anchorDate = chosen
                            val found = HistoryAnchor.findAnchor(sorted, chosen)?.snapshot
                            if (found != null) {
                                selectedMonthKey = found.monthKey
                                expandedDate = found.date
                                pendingScrollDate = null
                                scrollToAnchorCard = true
                            } else {
                                selectedMonthKey = chosen.take(7)
                            }
                        }
                    }) { Text("ОК") }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text("Отмена") }
                },
            ) {
                CompositionLocalProvider(LocalConfiguration provides ruConfig) {
                    DatePicker(
                        state = pickerState,
                        title = {
                            Text(
                                "Выберите дату",
                                modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                            )
                        },
                    )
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
                    "Запись за вчера есть, но нет предыдущей записи",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Прибавка появится, когда в таблице появится запись за позавчера или более раннюю дату.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Нет записи за вчерашний день",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Прибавка появится, когда в таблице будут записи за вчера и предыдущий день.",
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
                    "Для этой записи нет категорий премий.",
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
    change?.previousDate == null -> "Первая сохранённая запись"
    change.isExactPreviousDay -> "К прошлому дню (${shortDate(change.previousDate)})"
    else -> "К записи ${shortDate(change.previousDate)}"
}

private fun comparisonCaption(change: SnapshotChange?): String = when {
    change?.previousDate == null -> "Сравнения нет: это первая запись. Прибавка появится на следующий день."
    change.isExactPreviousDay -> "Сравнение с прошлым днем — записью от ${shortDate(change.previousDate)}."
    else -> "Записи за прошлый день нет — сравнение с записью от ${shortDate(change.previousDate)} (период больше 1 дня)."
}

private fun periodCaption(change: SnapshotChange?): String = when {
    change == null || change.previousDate == null -> "Нет предыдущей записи для сравнения"
    change.isExactPreviousDay -> "Период: относительно записи за позавчера (${shortDate(change.previousDate)})"
    else -> "Период: от предыдущей доступной записи ${shortDate(change.previousDate)} (не за 1 день)"
}

private fun formatFullDate(iso: String): String =
    runCatching {
        LocalDate.parse(iso).format(fullRussianDate).replaceFirstChar { it.uppercase() }
    }.getOrDefault(iso)

private fun shortDate(iso: String?): String =
    iso?.let { runCatching { LocalDate.parse(it).format(shortDayMonth) }.getOrDefault(it) }.orEmpty()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateMonthNavCard(
    selectedMonthKey: String?,
    anchorDate: String?,
    defaultMonthKey: String,
    onMonthChange: (String?) -> Unit,
    onPickDateClick: () -> Unit,
    onShowAllMonths: () -> Unit,
) {
    val currentMonth = selectedMonthKey ?: anchorDate?.take(7) ?: defaultMonthKey
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Просмотр за месяц и на дату",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "В том числе прошлые месяцы и любой телефон",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onMonthChange(HistoryAnchor.shiftMonth(currentMonth, -1)) }) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Предыдущий месяц")
                }
                Text(
                    HistoryAnchor.monthTitle(currentMonth),
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = { onMonthChange(HistoryAnchor.shiftMonth(currentMonth, 1)) }) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Следующий месяц")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPickDateClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (anchorDate != null) "Дата: ${shortDate(anchorDate)}" else "Выбрать дату",
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                if (selectedMonthKey != null || anchorDate != null) {
                    TextButton(
                        onClick = onShowAllMonths,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Все месяцы")
                    }
                }
            }
        }
    }
}

@Composable
private fun AnchorSummaryCard(
    result: com.dns.salarytracker.data.model.AnchorResult,
    onOpenDay: (DailySnapshotEntity) -> Unit,
    onClose: () -> Unit,
) {
    val snapshot = result.snapshot
    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Срез на ${HistoryAnchor.formatHumanDate(result.targetDate)}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Сбросить дату", modifier = Modifier.size(18.dp))
                }
            }

            if (!result.isExactDate) {
                Text(
                    "Записи ровно на этот день нет — показана ближайшая запись: ${shortDate(snapshot.date)} (${formatFullDate(snapshot.date)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                formatMoney(snapshot.currentSalary),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            val change = result.change
            if (change?.salaryDelta != null && change.previousDate != null) {
                Text(
                    "Прибавка к записи от ${shortDate(change.previousDate)}: ${formatSignedMoney(change.salaryDelta)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = deltaColor(change.salaryDelta),
                )
                Text(
                    "«Премия Общая» за период: ${formatSignedMoney(change.bonusDelta ?: 0L)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Это самая ранняя сохранённая запись — предыдущей для сравнения нет.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                "Оклад: ${formatMoney(snapshot.oklad)} • Прогноз ЗП: ${formatMoney(snapshot.forecastSalary)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedButton(
                onClick = { onOpenDay(snapshot) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Открыть подробно за ${shortDate(snapshot.date)}")
            }
        }
    }
}

