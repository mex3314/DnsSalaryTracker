package com.dns.salarytracker.data.remote

import kotlin.math.roundToLong

/** Минимальный CSV-парсер: кавычки, экранированные кавычки, BOM и разделитель CRLF. */
object CsvParser {

    fun parse(text: String): List<List<String>> {
        val input = text.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                quoted && ch == '"' && i + 1 < input.length && input[i + 1] == '"' -> {
                    cell.append('"'); i += 2
                }
                ch == '"' -> { quoted = !quoted; i++ }
                !quoted && ch == ',' -> { row.add(cell.toString()); cell.clear(); i++ }
                !quoted && (ch == '\n' || ch == '\r') -> {
                    row.add(cell.toString()); cell.clear()
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                    if (ch == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                    i++
                }
                else -> { cell.append(ch); i++ }
            }
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    /** «11\u00A0000», «1 107,5» → 11000 / 1108. Пустое и нечисловое — 0. */
    fun parseMoney(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.replace('\u00A0', ' ').replace('\u202F', ' ').replace(" ", "")
        val match = Regex("""-?\d+(?:[.,]\d+)?""").find(cleaned) ?: return 0L
        return match.value.replace(',', '.').toDoubleOrNull()?.roundToLong() ?: 0L
    }

    fun parseHours(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val cleaned = raw.replace('\u00A0', ' ').replace(" ", "")
        return Regex("""-?\d+(?:[.,]\d+)?""").find(cleaned)
            ?.value?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
    }

    /** «2026-09-06 23:59:59» → «2026-09-06», иначе null. */
    fun parseDate(raw: String?): String? {
        val datePart = raw?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() } ?: return null
        return if (Regex("""\d{4}-\d{2}-\d{2}""").matches(datePart)) datePart else null
    }

    fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace(Regex("""\s+"""), " ")
}
