package com.dns.salarytracker.data.model

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Срез зарплаты относительно выбранной пользователем даты. */
data class AnchorResult(
    val targetDate: String,
    val snapshot: DailySnapshotEntity,
    val isExactDate: Boolean,
    /** Сравнение выбранного снимка с предыдущим сохранённым снимком до него. */
    val change: SnapshotChange?,
)

/** Логика просмотра «отталкиваясь от даты» и по месяцам — без привязки к Android. */
object HistoryAnchor {

    private val monthsGenitive = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val monthsNominative = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    private val dayMonthFull = DateTimeFormatter.ofPattern("d MMMM", Locale("ru", "RU"))

    /**
     * Находит снимок на дату [targetDate] (YYYY-MM-DD). Если точного снимка в этот день нет —
     * берёт ближайший снимок ДО этой даты (исторический срез на момент даты), а если все снимки позже —
     * самый ранний снимок после неё.
     */
    fun findAnchor(snapshots: List<DailySnapshotEntity>, targetDate: String): AnchorResult? {
        val sorted = snapshots.sortedBy { it.date }
        if (sorted.isEmpty()) return null
        val exact = sorted.firstOrNull { it.date == targetDate }
        val anchor = exact
            ?: sorted.filter { it.date < targetDate }.lastOrNull()
            ?: sorted.firstOrNull { it.date > targetDate }
            ?: return null
        val change = changeBefore(sorted, anchor.date)
        return AnchorResult(
            targetDate = targetDate,
            snapshot = anchor,
            isExactDate = anchor.date == targetDate,
            change = change,
        )
    }

    private fun changeBefore(sorted: List<DailySnapshotEntity>, anchorDate: String): SnapshotChange? {
        val target = sorted.first { it.date == anchorDate }
        val prev = sorted.filter { it.date < anchorDate }.lastOrNull() ?: return null
        return SnapshotChange(
            snapshotDate = target.date,
            previousDate = prev.date,
            salaryDelta = target.currentSalary - prev.currentSalary,
            bonusDelta = target.totalBonus - prev.totalBonus,
            isExactPreviousDay = runCatching {
                LocalDate.parse(prev.date).plusDays(1).toString() == anchorDate
            }.getOrDefault(false),
        )
    }

    fun filterByMonth(snapshots: List<DailySnapshotEntity>, monthKey: String?): List<DailySnapshotEntity> =
        if (monthKey == null) snapshots else snapshots.filter { it.monthKey == monthKey }

    fun shiftMonth(monthKey: String, deltaMonths: Long): String =
        YearMonth.parse(monthKey).plusMonths(deltaMonths).toString()

    fun monthTitle(monthKey: String): String {
        val ym = runCatching { YearMonth.parse(monthKey) }.getOrNull() ?: return monthKey
        return "${monthsNominative[ym.monthValue - 1]} ${ym.year}"
    }

    fun formatHumanDate(date: String): String {
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        return "${parsed.dayOfMonth} ${monthsGenitive[parsed.monthValue - 1]} ${parsed.year}"
    }

    fun monthKeyOf(date: String): String = date.take(7)

    fun formattedDayMonth(date: String): String {
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
        return parsed.format(dayMonthFull)
    }
}
