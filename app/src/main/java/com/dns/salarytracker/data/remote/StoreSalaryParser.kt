package com.dns.salarytracker.data.remote

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Сотрудник со сводкой зарплаты с листа магазина (один снимок на дату из заголовка). */
data class ParsedStoreSalary(
    val employeeName: String,
    val role: String,
    val date: String,
    val oklad: Long,
    val fixedBonus: Long,
    val totalBonus: Long,
    val currentSalary: Long,
    val forecastSalary: Long,
    val bonusDetails: String?,
    val statsDetails: String?,
)

/**
 * Лист магазина из CSV по gid (три строки шапки: группы, дата, названия колонок) либо из однострочного gviz.
 * Строго разделяет:
 * - основные поля (Оклад, Фикс премия, Премия Общая, Текущая ЗП, Прогноз ЗП);
 * - денежные премии «Премия за …» (без «Премия для переноса в 1С» и «Доля Продаж»);
 * - неденежную «Статистику» («Кол-во…», «Объём…») — она хранится отдельно и без знака рубля.
 */
object StoreSalaryParser {

    private val excludedRoles = setOf("тсо/ксо", "нет роли", "▼")

    fun parse(rows: List<List<String>>): List<ParsedStoreSalary> {
        val headerIndex = rows.indexOfFirst { row ->
            row.any { CsvParser.normalizeHeader(it) == "текущая зп" }
        }
        if (headerIndex < 0) return emptyList()

        // Сохраняем читаемые названия, но без стрелок групп и склейки «Статистика » от gviz.
        val displayHeader = rows[headerIndex].map { cleanLabel(it) }
        val normHeader = displayHeader.map { CsvParser.normalizeHeader(it) }

        fun idx(predicate: (String) -> Boolean): Int =
            normHeader.indexOfFirst(predicate).takeIf { it >= 0 } ?: -1

        val roleIdx = idx { it == "роль" || it.endsWith(" роль") }
        val okladIdx = idx { it == "оклад" }
        val fixedIdx = idx { it == "фикс премия за уровень" }
        val totalIdx = idx { it == "премия общая" || it.endsWith(" премия общая") }
        val currentIdx = idx { it == "текущая зп" }
        val forecastIdx = idx { it == "прогноз зп" }
        if (currentIdx < 0) return emptyList()

        fun isStatName(name: String): Boolean =
            name.startsWith("кол-во") || name.startsWith("объем") || name.startsWith("объём")

        // Бонусная секция начинается после «Прогноз ЗП» и заканчивается «Доля Продаж» / «Статистикой».
        val bonusCols = mutableListOf<Int>()
        var b = (forecastIdx.takeIf { it >= 0 } ?: currentIdx) + 1
        while (b < normHeader.size) {
            val h = normHeader[b]
            if (h.startsWith("доля") || isStatName(h) || h.startsWith("премия для")) break
            if (h.startsWith("премия за ")) bonusCols.add(b)
            b++
        }

        // Секция «Статистика» идёт подряд до служебного поля «Премия для переноса в 1С».
        val statStart = normHeader.indexOfFirst(::isStatName)
        val transferIdx = normHeader.indexOfFirst { it.startsWith("премия для переноса") }
        val statEnd = if (transferIdx >= 0) transferIdx else normHeader.size
        val statCols = if (statStart >= 0 && statStart < statEnd) {
            (statStart until statEnd).filter { isStatName(normHeader[it]) }
        } else {
            emptyList()
        }

        val date = parseDateAbove(rows, headerIndex) ?: LocalDate.now().toString()
        val result = mutableListOf<ParsedStoreSalary>()

        for (row in rows.drop(headerIndex + 1)) {
            val name = row.firstOrNull()?.trim().orEmpty()
            if (name.isBlank()) continue // в CSV по gid бывают пустые строки внутри листа
            if (name.contains("▼") || name.startsWith("Рублей за") || name.equals("Категория", ignoreCase = true)) {
                break // служебный блок после сотрудников — не сотрудник
            }

            val role = roleIdx.takeIf { it >= 0 }?.let { row.getOrNull(it)?.trim() }.orEmpty()
            val roleNorm = role.lowercase()
            val oklad = CsvParser.parseMoney(row.getOrNull(okladIdx))
            val current = CsvParser.parseMoney(row.getOrNull(currentIdx))

            val isStaffRole = roleNorm.startsWith("усм") || roleNorm.startsWith("свм")
            val hasSalary = current > 0L || oklad > 0L
            val allowedRole = roleNorm !in excludedRoles && role.isNotEmpty()
            if (!allowedRole && roleIdx >= 0) continue
            if (roleIdx >= 0 && !isStaffRole && !hasSalary) continue
            if (roleIdx < 0 && !hasSalary) continue
            // Отсекаем короткие служебные подписи, но не настоящие ФИО.
            if (name.split(Regex("""\s+""")).size < 2) continue

            val bonuses = JSONObject()
            for (col in bonusCols) {
                // Все реальные колонки «Премия за …» сохраняем (включая 0 ₽ для стабильного состава).
                bonuses.put(displayHeader[col], CsvParser.parseMoney(row.getOrNull(col)))
            }

            val stats = JSONArray()
            for (col in statCols) {
                val rawValue = row.getOrNull(col)?.trim().orEmpty()
                if (rawValue.isEmpty()) continue
                stats.put(JSONObject().put("label", displayHeader[col]).put("value", rawValue))
            }

            result.add(
                ParsedStoreSalary(
                    employeeName = name,
                    role = role,
                    date = date,
                    oklad = oklad,
                    fixedBonus = CsvParser.parseMoney(row.getOrNull(fixedIdx)),
                    totalBonus = CsvParser.parseMoney(row.getOrNull(totalIdx)),
                    currentSalary = current,
                    forecastSalary = CsvParser.parseMoney(row.getOrNull(forecastIdx)),
                    bonusDetails = bonuses.takeIf { it.length() > 0 }?.toString(),
                    statsDetails = stats.takeIf { it.length() > 0 }?.toString(),
                ),
            )
        }
        return result
    }

    private fun cleanLabel(raw: String): String {
        var text = raw.trim().replace(Regex("""\s+"""), " ")
        text = text.replace(Regex("""^[▼\s]+"""), "").trim()
        if (text.startsWith("Статистика ", ignoreCase = true)) {
            val rest = text.substringAfter(" ").trim()
            if (rest.startsWith("кол-во", ignoreCase = true) || rest.startsWith("объ", ignoreCase = true)) {
                text = rest
            }
        }
        return text
    }

    /** Дата может быть в первой ячейке объединённой шапки gviz либо на строку выше («23.12.2026 23:59:59»). */
    private fun parseDateAbove(rows: List<List<String>>, headerIndex: Int): String? {
        val candidates = buildList {
            add(rows.getOrNull(headerIndex)?.firstOrNull())
            for (i in headerIndex - 1 downTo maxOf(0, headerIndex - 4)) {
                add(rows.getOrNull(i)?.firstOrNull())
            }
        }
        for (cell in candidates) {
            val match = Regex("""\b(\d{2})\.(\d{2})\.(\d{4})\b""").find(cell.orEmpty()) ?: continue
            val (day, month, year) = match.destructured
            val parsed = runCatching {
                LocalDate.of(year.toInt(), month.toInt(), day.toInt()).toString()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
