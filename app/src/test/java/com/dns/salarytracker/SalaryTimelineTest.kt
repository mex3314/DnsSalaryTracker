package com.dns.salarytracker

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.model.SalaryTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SalaryTimelineTest {
    @Test
    fun `заработок за вчера считается относительно позавчера`() {
        val snapshots = listOf(
            DailySnapshotEntity("2026-12-22", "2026-12", 1L, currentSalary = 90000L, totalBonus = 10000L),
            DailySnapshotEntity("2026-12-23", "2026-12", 1L, currentSalary = 98000L, totalBonus = 13000L),
        )
        val change = SalaryTimeline.yesterdayChange(snapshots, LocalDate.of(2026, 12, 24))!!
        assertEquals(8000L, change.salaryDelta)
        assertEquals(3000L, change.bonusDelta)
        assertTrue(change.isExactPreviousDay)
    }

    @Test
    fun `при пропуске дня помечается период от предыдущего снимка`() {
        val snapshots = listOf(
            DailySnapshotEntity("2026-12-20", "2026-12", 1L, currentSalary = 80000L),
            DailySnapshotEntity("2026-12-23", "2026-12", 1L, currentSalary = 95000L),
        )
        val change = SalaryTimeline.changeForDate(snapshots, "2026-12-23")!!
        assertEquals(15000L, change.salaryDelta)
        assertFalse(change.isExactPreviousDay)
        assertEquals("2026-12-20", change.previousDate)
    }
}
