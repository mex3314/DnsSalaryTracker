package com.dns.salarytracker.data.model

import org.json.JSONArray

data class StatEntry(val label: String, val value: String)

/** Чтение неденежного блока «Статистика» в исходном порядке колонок таблицы. */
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
}
