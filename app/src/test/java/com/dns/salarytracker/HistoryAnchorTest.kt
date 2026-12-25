package com.dns.salarytracker

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.model.HistoryAnchor
import com.dns.salarytracker.data.remote.CloudSnapshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryAnchorTest {

    private fun snap(date: String, salary: Long, bonus: Long = 4000, id: Long = 1) = DailySnapshotEntity(
        date = date,
        monthKey = date.take(7),
        employeeId = id,
        oklad = 12000,
        currentSalary = salary,
        totalBonus = bonus,
        forecastSalary = salary + 20000,
        bonusDetails = """{"Премия за продажи":1500}""",
        statsDetails = """[{"label":"Кол-во","value":"12"}]""",
    )

    @Test
    fun exactDateReturnsSnapshotAndDelta() {
        val list = listOf(
            snap("2025-11-18", 40000),
            snap("2025-11-20", 46000, bonus = 5000),
            snap("2025-11-21", 48000),
        )
        val res = HistoryAnchor.findAnchor(list, "2025-11-20")
        assertNotNull(res)
        assertTrue(res!!.isExactDate)
        assertEquals(46000L, res.snapshot.currentSalary)
        assertEquals(6000L, res.change?.salaryDelta)
        assertEquals(1000L, res.change?.bonusDelta)
        assertEquals("2025-11-18", res.change?.previousDate)
    }

    @Test
    fun missingDatePicksNearestSnapshotBeforeTarget() {
        // Отталкиваемся от 25 ноября: снимка за 25 нет — берём 23 и считаем прирост к 20.
        val list = listOf(
            snap("2025-11-20", 30000),
            snap("2025-11-23", 35000),
        )
        val res = HistoryAnchor.findAnchor(list, "2025-11-25")!!
        assertFalse(res.isExactDate)
        assertEquals("2025-11-23", res.snapshot.date)
        assertEquals(5000L, res.change?.salaryDelta)
    }

    @Test
    fun targetBeforeAllSnapshotsPicksEarliestAfter() {
        val list = listOf(snap("2025-11-05", 20000), snap("2025-11-10", 25000))
        val res = HistoryAnchor.findAnchor(list, "2025-10-30")!!
        assertFalse(res.isExactDate)
        assertEquals("2025-11-05", res.snapshot.date)
        assertNull(res.change)
    }

    @Test
    fun previousMonthFilteringAndTitlesWork() {
        val list = listOf(
            snap("2025-10-31", 90000),
            snap("2025-11-15", 31000),
            snap("2025-11-30", 52000),
            snap("2025-12-10", 12000),
        )
        val nov = HistoryAnchor.filterByMonth(list, "2025-11")
        assertEquals(2, nov.size)
        assertEquals("Ноябрь 2025", HistoryAnchor.monthTitle("2025-11"))
        assertEquals("2025-10", HistoryAnchor.shiftMonth("2025-11", -1))
        assertEquals("2026-01", HistoryAnchor.shiftMonth("2025-12", 1))
        assertEquals(4, HistoryAnchor.filterByMonth(list, null).size)
    }

    @Test
    fun emptyListGivesNullAnchor() {
        assertNull(HistoryAnchor.findAnchor(emptyList(), "2025-11-20"))
    }

    @Test
    fun cloudSnapshotItemSurvivesJsonRoundTrip() {
        val item = CloudSnapshotItem(
            date = "2025-11-20",
            employeeName = "Щербина Максим",
            position = "СВМ (стажёр)",
            storeName = "Ростов ТК Военвед",
            oklad = 12192,
            fixedBonus = 3111,
            totalBonus = 4441,
            currentSalary = 55456,
            forecastSalary = 78942,
            bonusDetails = """{"Премия за продажи Личная":23446}""",
            statsDetails = """[{"label":"Кол-во заказов","value":"17"}]""",
            updatedAt = 1732990000000L,
        )
        val restored = CloudSnapshotItem.fromJson(item.toJson())
        assertEquals(item, restored)
    }
}
