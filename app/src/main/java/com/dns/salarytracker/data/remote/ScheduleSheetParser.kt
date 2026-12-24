package com.dns.salarytracker.data.remote

import com.dns.salarytracker.data.local.entity.ScheduleShiftEntity
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Парсер графика: строка дней в B.., сотрудники в A, коды смен I/II/ПС/ОТ/В.
 * Месяц берётся из имени листа, затем из заголовка и лишь затем из системной даты.
 */
object ScheduleSheetParser {

    data class ShiftInfo(
        val start: String,
        val end: String,
        val hours: Double,
        val title: String,
    )

    data class EmployeeSchedule(
        val employeeName: String,
        val shifts: List<ScheduleShiftEntity>,
    )

    private data class DayColumn(val columnIndex: Int, val day: Int)

    val SHIFT_STYLES: Map<String, ShiftInfo> = mapOf(
        "ПС" to ShiftInfo("09:00", "21:00", 12.0, "Полная смена"),
        "II" to ShiftInfo("12:00", "21:00", 9.0, "Вторая смена"),
        "I" to ShiftInfo("09:00", "19:00", 10.0, "Первая смена"),
        "ОТ" to ShiftInfo("", "", 0.0, "Отпуск"),
        "В" to ShiftInfo("", "", 0.0, "Выходной"),
    )

    fun parse(
        rows: List<List<String>>,
        employeeId: Long,
        storeId: Long?,
        employeeName: String? = null,
        sheetName: String? = null,
    ): List<ScheduleShiftEntity> {
        val groups = parseAll(rows, storeId, sheetName)
        val query = normalizeEmployeeName(employeeName.orEmpty()).lowercase(Locale.ROOT)
        val surname = query.substringBefore(' ')
        val group = groups.firstOrNull { group ->
            val candidate = group.employeeName.lowercase(Locale.ROOT)
            query.isBlank() ||
                candidate == query ||
                candidate.contains(query) ||
                candidate.startsWith("$surname ")
        } ?: return emptyList()

        return group.shifts.map { it.copy(employeeId = employeeId, storeId = storeId) }
    }

    /** Разбирает всех сотрудников листа, объединяя повторные строки одного человека. */
    fun parseAll(
        rows: List<List<String>>,
        storeId: Long? = null,
        sheetName: String? = null,
    ): List<EmployeeSchedule> {
        val dayRowIndex = findDayRow(rows) ?: return emptyList()
        val days = dayColumns(rows[dayRowIndex])
        if (days.size < 28) return emptyList()
        val ym = parseSheetMonth(sheetName) ?: findMonthInRows(rows) ?: YearMonth.now()

        val grouped = linkedMapOf<String, MutableList<ScheduleShiftEntity>>()
        for (row in rows.drop(dayRowIndex + 1)) {
            val rawName = row.firstOrNull()?.trim().orEmpty()
            if (rawName.isBlank() || rawName in SECTION_HEADERS) continue
            if (rawName.split(Regex("""\s+""")).size < 2) continue

            val codes = days.map { row.getOrNull(it.columnIndex)?.trim().orEmpty() }
            if (codes.none { it in SHIFT_STYLES }) continue

            val normalizedName = normalizeEmployeeName(rawName)
            val target = grouped.getOrPut(normalizedName) { mutableListOf() }
            days.forEach { dayColumn ->
                val code = row.getOrNull(dayColumn.columnIndex)?.trim().orEmpty()
                val info = SHIFT_STYLES[code] ?: return@forEach
                val date = runCatching {
                    LocalDate.of(ym.year, ym.monthValue, dayColumn.day)
                }.getOrNull() ?: return@forEach
                target.add(
                    ScheduleShiftEntity(
                        date = date.toString(),
                        employeeId = 0L,
                        storeId = storeId,
                        startTime = info.start.takeIf { it.isNotEmpty() },
                        endTime = info.end.takeIf { it.isNotEmpty() },
                        hours = info.hours,
                        shiftType = code,
                        isWorkDay = info.hours > 0.0,
                    ),
                )
            }
        }

        return grouped.mapNotNull { (name, shifts) ->
            val distinct = shifts.distinctBy { it.date }.sortedBy { it.date }
            if (distinct.isEmpty()) null else EmployeeSchedule(name, distinct)
        }
    }

    fun normalizeEmployeeName(raw: String): String =
        raw.replace(Regex("""\s*\([^)]*\)"""), "")
            .trim()
            .replace(Regex("""\s+"""), " ")

    private fun dayColumns(row: List<String>): List<DayColumn> =
        row.drop(1).mapIndexedNotNull { index, value ->
            value.trim().toIntOrNull()?.let { DayColumn(index + 1, it) }
        }

    private fun findDayRow(rows: List<List<String>>): Int? {
        rows.forEachIndexed { index, row ->
            val nums = row.drop(1).mapNotNull { it.trim().toIntOrNull() }
            if (nums.size >= 28 && nums.first() == 1 &&
                nums.zipWithNext().all { (a, b) -> b == a + 1 }
            ) return index
        }
        return null
    }

    private fun parseSheetMonth(value: String?): YearMonth? {
        val tokens = value?.trim()?.lowercase(Locale.ROOT)
            ?.split(Regex("""[^\p{L}\d]+"""))
            ?.filter { it.isNotBlank() }
            ?: return null
        val month = tokens.firstNotNullOfOrNull { MONTH_NAMES[it] } ?: return null
        val year = tokens.firstNotNullOfOrNull { token ->
            token.toIntOrNull()?.takeIf { it in 2000..2100 }
        } ?: return null
        return YearMonth.of(year, month)
    }

    private fun findMonthInRows(rows: List<List<String>>): YearMonth? {
        for (row in rows.take(20)) {
            for (cell in row) {
                parseSheetMonth(cell)?.let { return it }
            }
        }
        return null
    }

    fun extractNormHours(rows: List<List<String>>): Double? {
        val dayRowIndex = findDayRow(rows) ?: return null
        for (row in rows.subList(0, dayRowIndex)) {
            row.forEachIndexed { index, cell ->
                if (cell.lowercase(Locale.ROOT).contains("норма")) {
                    for (next in row.drop(index + 1)) {
                        val value = CsvParser.parseHours(next)
                        if (value in 80.0..240.0) return value
                    }
                }
            }
        }
        for (row in rows.subList(0, dayRowIndex)) {
            for (cell in row) {
                val value = CsvParser.parseHours(cell)
                if (value in 120.0..200.0 && cell.trim().matches(Regex("\\d+"))) return value
            }
        }
        return null
    }

    private val MONTH_NAMES = mapOf(
        "январь" to 1, "января" to 1,
        "февраль" to 2, "февраля" to 2,
        "март" to 3, "марта" to 3,
        "апрель" to 4, "апреля" to 4,
        "май" to 5, "мая" to 5,
        "июнь" to 6, "июня" to 6,
        "июль" to 7, "июля" to 7,
        "август" to 8, "августа" to 8,
        "сентябрь" to 9, "сентября" to 9,
        "октябрь" to 10, "октября" to 10,
        "ноябрь" to 11, "ноября" to 11,
        "декабрь" to 12, "декабря" to 12,
    )

    private val SECTION_HEADERS = setOf(
        "Управляющий", "Зам. управляющего магазина", "Выдача", "УСМ", "Промоутер",
    )
}
