package com.dns.salarytracker.data.model

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import java.time.LocalDate

data class SnapshotChange(
    val snapshotDate: String,
    val previousDate: String?,
    val salaryDelta: Long?,
    val bonusDelta: Long?,
    val isExactPreviousDay: Boolean,
)

/** Расчёты прибавки по датам снимков без подмены календарного дня произвольной записью. */
object SalaryTimeline {

    fun changeForDate(
        snapshots: List<DailySnapshotEntity>,
        date: String,
    ): SnapshotChange? {
        val sorted = snapshots.sortedBy { it.date }
        val target = sorted.firstOrNull { it.date == date } ?: return null
        val exactPreviousDate = runCatching { LocalDate.parse(date).minusDays(1).toString() }.getOrNull()
        val previousExact = if (exactPreviousDate != null) {
            sorted.firstOrNull { it.date == exactPreviousDate }
        } else null
        val previous = previousExact ?: sorted.filter { it.date < target.date }.lastOrNull()

        return SnapshotChange(
            snapshotDate = target.date,
            previousDate = previous?.date,
            salaryDelta = previous?.let { target.currentSalary - it.currentSalary },
            bonusDelta = previous?.let { target.totalBonus - it.totalBonus },
            isExactPreviousDay = previousExact != null,
        )
    }

    fun yesterdayChange(
        snapshots: List<DailySnapshotEntity>,
        today: LocalDate = LocalDate.now(),
    ): SnapshotChange? = changeForDate(snapshots, today.minusDays(1).toString())

    fun latestChange(snapshots: List<DailySnapshotEntity>): SnapshotChange? {
        val latest = snapshots.maxByOrNull { it.date } ?: return null
        return changeForDate(snapshots, latest.date)
    }
}
