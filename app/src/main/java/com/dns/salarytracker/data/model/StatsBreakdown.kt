package com.dns.salarytracker.data.model

import org.json.JSONArray
import java.math.BigDecimal

data class StatEntry(val label: String, val value: String)

data class StatComparison(
    val label: String,
    val value: String,
    val deltaText: String?,
    /** Числовой знак дельты для цвета: >0, <0, 0; null — нет прошлого значения. */
    val deltaSign: Int?,
)

/** Чтение неденежного блока «Статистика» и сравнение дня с прошлым снимком без знака ₽. */
object StatsBreakdown {

    fun parse(json: String?): List<StatEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val label = obj.optString("label").trim()
                val value = obj.optString("value").trim()
                if (label.isBlank() || value.isBlank()) null else StatEntry(label, value)
            }
        }.getOrDefault(emptyList())
    }

    fun compare(
        currentJson: String?,
        previousJson: String?,
        hasPreviousSnapshot: Boolean,
    ): List<StatComparison> {
        val previousMap = if (hasPreviousSnapshot) {
            parse(previousJson).associateBy { normalizeLabel(it.label) }
        } else emptyMap()

        return parse(currentJson).map { entry ->
            val prev = previousMap[normalizeLabel(entry.label)]
            val delta = if (hasPreviousSnapshot && prev != null) {
                val curNum = parseDecimal(entry.value)
                val prevNum = parseDecimal(prev.value)
                if (curNum != null && prevNum != null) curNum.subtract(prevNum) else null
            } else null

            StatComparison(
                label = entry.label,
                value = entry.value.replace('.', ','),
                deltaText = delta?.let(::formatSignedDecimal),
                deltaSign = delta?.signum(),
            )
        }
    }

    private fun normalizeLabel(label: String): String =
        label.trim().lowercase().replace('ё', 'е').replace(Regex("""\s+"""), " ")

    private fun parseDecimal(raw: String): BigDecimal? {
        val cleaned = raw.replace('\u00A0', ' ').replace(" ", "").replace(',', '.').trim()
        if (!Regex("""-?\d+(?:\.\d+)?""").matches(cleaned)) return null
        return runCatching { BigDecimal(cleaned) }.getOrNull()
    }

    private fun formatSignedDecimal(value: BigDecimal): String {
        val plain = value.stripTrailingZeros().toPlainString().replace('.', ',')
        return when {
            value.signum() > 0 -> "+$plain"
            value.signum() < 0 -> "−${plain.removePrefix("-")}"
            else -> "0"
        }
    }
}
