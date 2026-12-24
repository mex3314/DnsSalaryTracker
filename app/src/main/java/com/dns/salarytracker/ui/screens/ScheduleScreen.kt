package com.dns.salarytracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.ScheduleShiftEntity
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.ui.components.softShadow
import com.dns.salarytracker.ui.theme.LocalAccentColor
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val RussianLocale = Locale("ru", "RU")

@Composable
fun ScheduleScreen(selectedEmployeeId: Long?) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getInstance(context) }
    val settingsStore = remember { AppSettingsStore(appContext) }
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val shifts by remember(selectedEmployeeId) {
        if (selectedEmployeeId != null) db.scheduleDao().observeShifts(selectedEmployeeId)
        else emptyFlow()
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val today = remember { LocalDate.now() }
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(today) }
    var isRefreshing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(selectedEmployeeId) {
        displayedMonth = YearMonth.from(LocalDate.now())
        selectedDate = LocalDate.now()
        status = ""
    }

    if (selectedEmployeeId == null) {
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            InfoCard(
                "Сначала выберите сотрудника",
                "Нажмите на кнопку выбора сотрудника в верхней плашке. Выбор сохранится.",
            )
        }
        return
    }

    val monthShifts = shifts.filter { shift ->
        runCatching { YearMonth.from(LocalDate.parse(shift.date)) == displayedMonth }
            .getOrDefault(false)
    }
    val shiftsByDate = monthShifts.associateBy { it.date }
    val selectedShift = shiftsByDate[selectedDate.toString()]
    val workDays = monthShifts.count { it.isWorkDay }
    val totalHours = monthShifts.sumOf { it.hours }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Календарь смен",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Сегодня: ${today.format(DateTimeFormatter.ofPattern("d MMMM", RussianLocale))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = {
                    if (isRefreshing) return@OutlinedButton
                    scope.launch {
                        isRefreshing = true
                        status = ""
                        runCatching {
                            SheetsRepository(appContext).syncScheduleOnly(settings?.scheduleUrl.orEmpty())
                        }.onSuccess { count ->
                            status = if (count > 0) {
                                "График обновлён · загружено смен: $count"
                            } else {
                                "Новые смены не найдены — проверьте ссылку и доступ"
                            }
                        }.onFailure { error ->
                            status = "Ошибка обновления: ${error.message ?: "ошибка сети"}"
                        }
                        isRefreshing = false
                    }
                },
                enabled = !isRefreshing && settings?.scheduleUrl.isNullOrBlank().not(),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Обновить")
            }
        }

        if (status.isNotBlank()) {
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Смен в месяце", workDays.toString(), Modifier.weight(1f))
            StatCard("Часов", formatHours(totalHours), Modifier.weight(1f))
        }

        Card(
            modifier = Modifier.softShadow(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            displayedMonth = displayedMonth.minusMonths(1)
                            selectedDate = firstDateOfMonth(displayedMonth)
                        },
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Предыдущий месяц")
                    }
                    Text(
                        text = formatMonth(displayedMonth),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = {
                            displayedMonth = YearMonth.from(today)
                            selectedDate = today
                        },
                    ) { Text("Сегодня", fontSize = 12.sp) }
                    IconButton(
                        onClick = {
                            displayedMonth = displayedMonth.plusMonths(1)
                            selectedDate = firstDateOfMonth(displayedMonth)
                        },
                    ) {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Следующий месяц")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { day ->
                        Text(
                            text = day,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                buildMonthCells(displayedMonth).chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        week.forEach { date ->
                            if (date == null) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                CalendarDay(
                                    date = date,
                                    shift = shiftsByDate[date.toString()],
                                    selected = date == selectedDate,
                                    today = date == today,
                                    onClick = { selectedDate = date },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    LegendDot("I · Первая", shiftColorFor("I"))
                    LegendDot("II · Вторая", shiftColorFor("II"))
                    LegendDot("ПС · Полная", shiftColorFor("ПС"))
                }
            }
        }

        SelectedShiftCard(selectedDate, selectedShift)
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    shift: ScheduleShiftEntity?,
    selected: Boolean,
    today: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentColor.current
    val isWork = shift?.isWorkDay == true
    val isDark = MaterialTheme.colorScheme.surface.red < 0.5f
    val markerColor = shiftColorFor(shift?.shiftType)
    val backgroundColor = when {
        isWork -> shiftFillFor(shift?.shiftType, isDark)
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val contentColor = when {
        isWork && !isDark -> Color(0xFF1E293B)
        isWork -> Color(0xFFF8FAFC)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        selected && isWork -> markerColor
        today && !selected -> accent
        isWork && !isDark -> markerColor.copy(alpha = 0.35f)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(13.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(backgroundColor)
            .border(
                width = if (selected && isWork) 2.dp else if (today || isWork) 1.dp else 0.dp,
                color = borderColor,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = 13.sp,
                fontWeight = if (selected || today) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
            )
            if (shift != null && shift.shiftType != "В") {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(markerColor),
                )
            }
        }
    }
}

@Composable
private fun SelectedShiftCard(date: LocalDate, shift: ScheduleShiftEntity?) {
    val accent = LocalAccentColor.current
    val markerColor = shiftColorFor(shift?.shiftType)
    val isOff = shift == null || !shift.isWorkDay
    val title = when {
        shift == null -> "Нет данных о смене"
        shift.shiftType == "ОТ" -> "Отпуск"
        !shift.isWorkDay -> "Выходной"
        shift.shiftType == "I" -> "Первая смена · I"
        shift.shiftType == "II" -> "Вторая смена · II"
        shift.shiftType == "ПС" -> "Полная смена · ПС"
        else -> "Рабочая смена"
    }
    val dateText = date.format(DateTimeFormatter.ofPattern("d LLLL, EEEE", RussianLocale))
        .replaceFirstChar { it.uppercaseChar() }

    Card(
        modifier = Modifier.softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (isOff) MaterialTheme.colorScheme.surfaceVariant else markerColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = if (isOff) MaterialTheme.colorScheme.onSurfaceVariant else markerColor,
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(dateText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    when {
                        shift?.isWorkDay == true -> {
                            val interval = if (!shift.startTime.isNullOrBlank() && !shift.endTime.isNullOrBlank()) {
                                "${shift.startTime}–${shift.endTime} · "
                            } else ""
                            "$interval${formatHours(shift.hours)}"
                        }
                        shift?.shiftType == "ОТ" -> "Отпуск по графику"
                        shift != null -> "Отдых по графику"
                        else -> "Нажмите другую дату или обновите график"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun LegendDot(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Мягкий акцент для точек, легенды и контура выбранной даты. */
private fun shiftColorFor(type: String?): Color = when (type) {
    "I" -> Color(0xFF60A5FA)      // мягкий синий
    "II" -> Color(0xFFFACC15)     // пастельный жёлтый
    "ПС" -> Color(0xFFF87171)     // пастельный красный
    else -> Color(0xFF94A3B8)
}

/** Пастельная заливка дня смены (отдельно для светлой и тёмной темы). */
private fun shiftFillFor(type: String?, isDark: Boolean): Color = when (type) {
    "I" -> if (isDark) Color(0xFF1E3A5F) else Color(0xFFDBEAFE)
    "II" -> if (isDark) Color(0xFF4D4218) else Color(0xFFFEF08A)
    "ПС" -> if (isDark) Color(0xFF59262C) else Color(0xFFFEE2E2)
    else -> if (isDark) Color(0xFF334155) else Color(0xFFF1F5F9)
}

private fun formatMonth(month: YearMonth): String =
    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", RussianLocale))
        .replaceFirstChar { it.uppercaseChar() }

private fun firstDateOfMonth(month: YearMonth): LocalDate = month.atDay(1)

private fun buildMonthCells(month: YearMonth): List<LocalDate?> {
    val leadingEmpty = month.atDay(1).dayOfWeek.value - 1
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val raw = List(leadingEmpty) { null as LocalDate? } + days
    val padded = (7 - raw.size % 7) % 7
    return raw + List(padded) { null as LocalDate? }
}

private fun formatHours(hours: Double): String =
    if (hours % 1.0 == 0.0) "${hours.toInt()} ч" else "${(hours * 10).roundToInt() / 10.0} ч"

@Composable
private fun InfoCard(title: String, text: String) {
    Card(
        modifier = Modifier.softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
