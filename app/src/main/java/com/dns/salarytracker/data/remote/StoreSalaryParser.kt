package com.dns.salarytracker.data.remote

import org.json.JSONObject
import java.time.LocalDate

/** Сотрудник со сводкой зарплаты с листа магазина (один снимок на дату из заголовка). */
data class ParsedStoreSalary(
    val employeeName: String,
    val date: String,
    val oklad: Long,
    val fixedBonus: Long,
    val totalBonus: Long,
    val currentSalary: Long,
    val forecastSalary: Long,
    val bonusDetails: String?,
)

/**
 * Лист магазина (например, «Ростов ТЦ Плаза»): первая строка — заголовок с датой
 * вида «Ростов ТЦ Плаза 23.12.2026 23:59:59 Сотрудник», далее колонки Оклад,
 * Фикс премия за Уровень, Премия Общая, Текущая ЗП, Прогноз ЗП и премии по
 * категориям. Строки сотрудников идут подряд до первой пустой строки.
 */
object StoreSalaryParser {

    fun parse(rows: List<List<String>>): List<ParsedStoreSalary> {
        val headerIndex = rows.indexOfFirst { row ->
            row.any { CsvParser.normalizeHeader(it) == "текущая зп" }
        }
        if (headerIndex < 0) return emptyList()
        val header = rows[headerIndex].map(CsvParser::normalizeHeader)

        fun idx(predicate: (String) -> Boolean): Int =
            header.indexOfFirst(predicate).takeIf { it >= 0 } ?: -1
        val okladIdx = idx { it == "оклад" }
        val fixedIdx = idx { it == "фикс премия за уровень" }
        val totalIdx = idx { it.contains("премия общая") }
        val currentIdx = idx { it == "текущая зп" }
        val forecastIdx = idx { it == "прогноз зп" }
        if (currentIdx < 0) return emptyList()

        val date = parseHeaderDate(rows[headerIndex].firstOrNull()) ?: LocalDate.now().toString()
        val bonusStart = maxOf(currentIdx, forecastIdx.takeIf { it >= 0 } ?: currentIdx) + 1
        val result = mutableListOf<ParsedStoreSalary>()
        for (row in rows.drop(headerIndex + 1)) {
            val name = row.firstOrNull()?.trim().orEmpty()
            if (name.isEmpty()) break // конец блока сотрудников — дальше детали статистики
            if (name.split(Regex("""\s+""")).size < 2) continue // «Автокасса» и служебные строки
            val current = CsvParser.parseMoney(row.getOrNull(currentIdx))
            val oklad = CsvParser.parseMoney(row.getOrNull(okladIdx))
            if (current <= 0L && oklad <= 0L) continue
            val details = JSONObject()
            for (col in bonusStart until header.size) {
                if (header[col].isBlank()) continue
                val value = CsvParser.parseMoney(row.getOrNull(col))
                if (value != 0L) details.put(header[col], value)
            }
            result.add(
                ParsedStoreSalary(
                    employeeName = name,
                    date = date,
                    oklad = oklad,
                    fixedBonus = CsvParser.parseMoney(row.getOrNull(fixedIdx)),
                    totalBonus = CsvParser.parseMoney(row.getOrNull(totalIdx)),
                    currentSalary = current,
                    forecastSalary = CsvParser.parseMoney(row.getOrNull(forecastIdx)),
                    bonusDetails = details.takeIf { it.length() > 0 }?.toString(),
                ),
            )
        }
        return result
    }

    /** «Ростов ТЦ Плаза 23.12.2026 23:59:59 Сотрудник» → «2026-12-23». */
    private fun parseHeaderDate(cell: String?): String? {
        val match = Regex("""\b(\d{2})\.(\d{2})\.(\d{4})\b""").find(cell.orEmpty()) ?: return null
        val (day, month, year) = match.destructured
        return runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()).toString() }.getOrNull()
    }
}
