package com.dns.salarytracker.data.model

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import java.time.LocalDate

data class SalaryGrowth(
    val currentSalary: Long,
    val forecastSalary: Long,
    val totalBonus: Long,
    /** Прирост «Текущая ЗП» относительно снимка за вчера (0, если снимка за вчера нет). */
    val yesterdayDelta: Long,
    val yesterdayBonusDelta: Long,
    val hasYesterdaySnapshot: Boolean,
    /** Накопительный прирост с первого снимка текущего месяца (monthKey). */
    val monthDelta: Long,
    val monthBonusDelta: Long,
    /** Дата первого снимка месяца — база месячного прироста. */
    val monthStartDate: String,
    val oklad: Long = 0L,
    val fixedBonus: Long = 0L,
)

/**
 * Чистая логика расчёта прироста без зависимостей от Room/UI.
 * Месячный прирост считается от первого снимка с тем же [DailySnapshotEntity.monthKey];
 * при смене месяца база автоматически сбрасывается (новый первый снимок).
 */
object GrowthCalculator {

    fun calculate(snapshots: List<DailySnapshotEntity>): SalaryGrowth? {
        if (snapshots.isEmpty()) return null
        val sorted = snapshots.sortedBy { it.date }
        val today = sorted.last()
        val yesterday = findYesterday(sorted, today)
        val monthStart = sorted.first { it.monthKey == today.monthKey }
        return SalaryGrowth(
            currentSalary = today.currentSalary,
            forecastSalary = today.forecastSalary,
            totalBonus = today.totalBonus,
            yesterdayDelta = if (yesterday != null) today.currentSalary - yesterday.currentSalary else 0L,
            yesterdayBonusDelta = if (yesterday != null) today.totalBonus - yesterday.totalBonus else 0L,
            hasYesterdaySnapshot = yesterday != null,
            monthDelta = today.currentSalary - monthStart.currentSalary,
            monthBonusDelta = today.totalBonus - monthStart.totalBonus,
            monthStartDate = monthStart.date,
            oklad = today.oklad,
            fixedBonus = today.fixedBonus,
        )
    }

    /** Сначала точная дата «вчера», затем запасной вариант — предыдущий доступный снимок. */
    private fun findYesterday(
        sorted: List<DailySnapshotEntity>,
        today: DailySnapshotEntity,
    ): DailySnapshotEntity? {
        val yesterdayDate = runCatching {
            LocalDate.parse(today.date).minusDays(1).toString()
        }.getOrNull()
        if (yesterdayDate != null) {
            sorted.firstOrNull { it.date == yesterdayDate }?.let { return it }
        }
        val index = sorted.indexOfLast { it.date == today.date }
        return if (index > 0) sorted[index - 1] else null
    }
}
