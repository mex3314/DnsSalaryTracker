package com.dns.salarytracker.data.model

import org.json.JSONObject
import java.util.Locale

data class BonusEntry(
    val label: String,
    val value: Long,
    val delta: Long?,
)

/** Детализация премий из JSON снимка и её сравнение с предыдущим снимком. */
object BonusBreakdown {

    fun parse(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            obj.keys().asSequence().mapNotNull { key ->
                val number = obj.opt(key) as? Number ?: return@mapNotNull null
                key to number.toLong()
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    /**
     * В снимке хранятся только ненулевые категории, поэтому берём объединение ключей:
     * исчезнувшая категория корректно покажет уменьшение до 0 ₽.
     */
    fun compare(
        currentJson: String?,
        previousJson: String?,
        hasPreviousSnapshot: Boolean,
    ): List<BonusEntry> {
        val current = parse(currentJson)
        val previous = if (hasPreviousSnapshot) parse(previousJson) else emptyMap()
        return (current.keys + previous.keys)
            .map { key ->
                val value = current[key] ?: 0L
                BonusEntry(
                    label = humanLabel(key),
                    value = value,
                    delta = if (hasPreviousSnapshot) value - (previous[key] ?: 0L) else null,
                )
            }
            .sortedWith(compareByDescending<BonusEntry> { it.value }.thenBy { it.label })
    }

    private fun humanLabel(raw: String): String {
        val cleaned = raw.replace('_', ' ').trim()
        if (cleaned.isEmpty()) return raw
        return cleaned.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(Locale("ru", "RU")) else char.toString()
        }
    }
}
