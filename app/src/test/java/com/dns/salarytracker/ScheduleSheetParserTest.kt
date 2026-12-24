package com.dns.salarytracker

import com.dns.salarytracker.data.remote.ScheduleSheetParser
import com.dns.salarytracker.data.remote.SheetsUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleSheetParserTest {

    @Test
    fun `смены берутся у привязанного сотрудника а не у первой строки`() {
        val result = ScheduleSheetParser.parse(
            rows = scheduleRows(),
            employeeId = 42L,
            storeId = 7L,
            employeeName = "Петров Петр Петрович",
            sheetName = "Февраль 2027",
        )
        assertEquals(28, result.size)
        assertTrue(result.all { it.employeeId == 42L && it.storeId == 7L })
        assertEquals(setOf("I", "II"), result.map { it.shiftType }.toSet())
    }

    @Test
    fun `месяц берется из имени листа а не из системной даты`() {
        val result = ScheduleSheetParser.parse(
            rows = scheduleRows(title = "Декабрь 2026"),
            employeeId = 42L,
            storeId = null,
            employeeName = "Петров Петр Петрович",
            sheetName = "Февраль 2027",
        )
        assertEquals("2027-02-01", result.first().date)
        assertEquals("2027-02-28", result.last().date)
        assertTrue(result.all { it.date.startsWith("2027-02-") })
    }

    @Test
    fun `при импорте без имени листа месяц берется из заголовка`() {
        val result = ScheduleSheetParser.parse(
            rows = scheduleRows(title = "График на февраль 2027"),
            employeeId = 42L,
            storeId = null,
            employeeName = "Петров Петр Петрович",
            sheetName = null,
        )
        assertTrue(result.isNotEmpty())
        assertTrue(result.all { it.date.startsWith("2027-02-") })
    }

    @Test
    fun `несуществующий сотрудник не получает чужие смены`() {
        val result = ScheduleSheetParser.parse(
            rows = scheduleRows(),
            employeeId = 42L,
            storeId = null,
            employeeName = "Сидоров Сидор Сидорович",
            sheetName = "Февраль 2027",
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `parseAll объединяет повторы и убирает уточнение в скобках`() {
        val base = scheduleRows().toMutableList()
        val duplicate = listOf("Петров Петр Петрович (стажер)") + List(28) { "В" }
        base.add(3, duplicate)
        val groups = ScheduleSheetParser.parseAll(base, sheetName = "Февраль 2027")
        assertEquals(2, groups.size)
        assertEquals(1, groups.count { it.employeeName == "Петров Петр Петрович" })
        assertEquals(28, groups.first { it.employeeName == "Петров Петр Петрович" }.shifts.size)
    }

    @Test
    fun `месячные листы и gid распознаются`() {
        assertTrue(SheetsUrls.isMonthlyScheduleSheet("февраль 2027"))
        assertTrue(SheetsUrls.isMonthlyScheduleSheet("Февраль 2027"))
        val id = "test-id"
        assertEquals("1646389749", SheetsUrls.extractGid("https://docs.google.com/spreadsheets/d/$id/edit?gid=1646389749"))
        assertEquals("1646389749", SheetsUrls.extractGid("https://docs.google.com/spreadsheets/d/$id/edit#gid=1646389749"))
        assertTrue(SheetsUrls.gvizGidUrl(id, "1646389749").endsWith("gid=1646389749"))
    }

    private fun scheduleRows(title: String = "Февраль 2027"): List<List<String>> {
        val dayRow = listOf("Дата") + (1..28).map { it.toString() }
        val firstEmployee = listOf("Иванов Иван Иванович") + List(28) { "ПС" }
        val secondEmployee = listOf("Петров Петр Петрович") +
            List(28) { index -> if (index % 2 == 0) "I" else "II" }
        return listOf(listOf(title), dayRow, firstEmployee, secondEmployee)
    }
}
