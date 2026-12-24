package com.dns.salarytracker.data.remote

import java.net.URLEncoder
import java.time.YearMonth

/** Извлечение ID Google-таблицы и построение лёгкого gviz-URL для конкретного листа. */
object SheetsUrls {

    private val ID_REGEX = Regex("""/spreadsheets/d/([a-zA-Z0-9_-]+)""")
    private val GID_REGEX = Regex("""[?&#]gid=(\d+)""")

    private val MONTHS = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )

    fun extractId(url: String): String? = ID_REGEX.find(url.trim())?.groupValues?.get(1)

    fun extractGid(url: String): String? = GID_REGEX.find(url.trim())?.groupValues?.get(1)

    fun gvizGidUrl(spreadsheetId: String, gid: String): String =
        "https://docs.google.com/spreadsheets/d/$spreadsheetId/gviz/tq?tqx=out:csv&gid=$gid"

    fun gvizCsvUrl(spreadsheetId: String, sheetName: String): String {
        val encoded = URLEncoder.encode(sheetName, Charsets.UTF_8.name())
        return "https://docs.google.com/spreadsheets/d/$spreadsheetId/gviz/tq" +
            "?tqx=out:csv&sheet=$encoded"
    }

    /** Сырой CSV по gid: в отличие от gviz, сохраняет текстовую колонку «Роль» и 3 строки шапки. */
    fun exportCsvGidUrl(spreadsheetId: String, gid: String): String =
        "https://docs.google.com/spreadsheets/d/$spreadsheetId/export?format=csv&gid=$gid"

    /** Имя листа → gid из бутстрап-данных HTML книги. Не зависит от склеенных заголовков gviz. */
    fun parseSheetGidPairs(html: String): Map<String, String> {
        var unescaped = html
        while (unescaped.contains("\\\"")) {
            val next = unescaped.replace("\\\"", "\"")
            if (next == unescaped) break
            unescaped = next
        }

        fun decodeEntities(raw: String): String = raw
            .replace("\\\"", "\"")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")

        val result = linkedMapOf<String, String>()
        val regex = Regex("""[,\[]"?(\d{1,12})"?,\[\{"1":\[\[0,0,"(.*?)"\],\[\{""")
        for (match in regex.findAll(unescaped)) {
            val gid = match.groupValues[1]
            val name = decodeEntities(match.groupValues[2]).trim()
            if (name.isNotBlank()) result[name] = gid
        }
        return result
    }

    /** Имена месячных листов «Зарплата за <месяц> <год>»: текущий, назад и вперёд. */
    fun salaryMonthSheetNames(monthsBack: Int = 3, monthsAhead: Int = 1): List<String> {
        val current = YearMonth.now()
        return (-monthsBack..monthsAhead).map { offset ->
            val ym = current.plusMonths(offset.toLong())
            "Зарплата за ${MONTHS[ym.monthValue - 1]} ${ym.year}"
        }
    }

    /** Месячный лист зарплаты (служебные и немесячные листы отсекаются). */
    fun isMonthlySalarySheet(sheetName: String): Boolean {
        val parts = sheetName.trim().split(" ")
        return parts.size == 4 && parts[0] == "Зарплата" && parts[1] == "за" &&
            parts[2] in MONTHS && parts[3].toIntOrNull() in 2000..2100
    }

    private val MONTHS_NOMINATIVE = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )

    /** Имена месячных листов графика «<месяц> <год>» в именительном падеже. */
    fun scheduleMonthSheetNames(monthsBack: Int = 3, monthsAhead: Int = 1): List<String> {
        val current = YearMonth.now()
        return (-monthsBack..monthsAhead).map { offset ->
            val ym = current.plusMonths(offset.toLong())
            "${MONTHS_NOMINATIVE[ym.monthValue - 1]} ${ym.year}"
        }
    }

    /** Месячный лист графика: ровно «<месяц> <год>» (например, «Декабрь 2026»). */
    fun isMonthlyScheduleSheet(sheetName: String): Boolean {
        val parts = sheetName.trim().split(Regex("""\s+"""))
        return parts.size == 2 &&
            parts[0].lowercase() in MONTHS_NOMINATIVE.map { it.lowercase() } &&
            parts[1].toIntOrNull() in 2000..2100
    }

    /** Служебные листы, которые никогда не содержат данных сотрудников. */
    fun isServiceSheet(sheetName: String): Boolean {
        val name = sheetName.trim().lowercase()
        return SERVICE_MARKERS.any { name.contains(it) }
    }

    private val SERVICE_MARKERS = listOf(
        "не удалять", "инвентаризация", "служебн", "шаблон", "архив", "не использовать",
    )
}
