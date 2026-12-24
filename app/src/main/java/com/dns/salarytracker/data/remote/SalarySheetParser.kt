package com.dns.salarytracker.data.remote

import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import org.json.JSONObject

/**
 * Лист «Зарплата за <месяц> <год>»: Дата, Оклад, Фикс премия за Уровень,
 * Премия Общая, Текущая ЗП, Прогноз ЗП, далее детали бонусов.
 * Дублирующиеся заголовки (например, вторая «Текущая ЗП») — всегда первое вхождение.
 */
object SalarySheetParser {

    fun parse(
        rows: List<List<String>>,
        employeeId: Long,
        storeId: Long?,
    ): List<DailySnapshotEntity> {
        val headerIndex = rows.indexOfFirst { row ->
            row.any { CsvParser.normalizeHeader(it) == "дата" }
        }
        if (headerIndex < 0) return emptyList()
        val header = rows[headerIndex].map(CsvParser::normalizeHeader)

        fun firstIndex(predicate: (String) -> Boolean): Int =
            header.indexOfFirst(predicate).takeIf { it >= 0 } ?: -1
        val dateIdx = firstIndex { it == "дата" }
        val okladIdx = firstIndex { it == "оклад" }
        val fixedIdx = firstIndex { it == "фикс премия за уровень" }
        val totalBonusIdx = firstIndex { it == "премия общая" }
        val currentIdx = firstIndex { it == "текущая зп" }
        val forecastIdx = firstIndex { it == "прогноз зп" }
        if (dateIdx < 0 || currentIdx < 0) return emptyList()

        val bonusStart = maxOf(currentIdx, forecastIdx.takeIf { it >= 0 } ?: currentIdx) + 1
        val result = mutableListOf<DailySnapshotEntity>()
        for (row in rows.drop(headerIndex + 1)) {
            val date = CsvParser.parseDate(row.getOrNull(dateIdx)) ?: continue
            val details = JSONObject()
            for (col in bonusStart until header.size) {
                val name = header[col]
                if (name.isBlank()) continue
                val value = CsvParser.parseMoney(row.getOrNull(col))
                if (value != 0L) details.put(name, value)
            }
            result.add(
                DailySnapshotEntity(
                    date = date,
                    monthKey = date.take(7),
                    employeeId = employeeId,
                    storeId = storeId,
                    oklad = CsvParser.parseMoney(row.getOrNull(okladIdx)),
                    fixedBonus = CsvParser.parseMoney(row.getOrNull(fixedIdx)),
                    totalBonus = CsvParser.parseMoney(row.getOrNull(totalBonusIdx)),
                    currentSalary = CsvParser.parseMoney(row.getOrNull(currentIdx)),
                    forecastSalary = CsvParser.parseMoney(row.getOrNull(forecastIdx)),
                    bonusDetails = details.takeIf { it.length() > 0 }?.toString(),
                ),
            )
        }
        return result
    }
}
