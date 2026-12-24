package com.dns.salarytracker.data.remote

import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.roundToLong

/**
 * Минимальный XLSX-парсер без POI: ZIP + XML, sharedStrings, порядок листов
 * из workbook.xml + маппинг r:id → файл листа из workbook.xml.rels.
 * Возвращает лист → строки ячеек (значения как строки).
 */
object XlsxParser {

    fun parse(input: InputStream): Map<String, List<List<String>>> {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readAllBytes().decodeToString()
                }
                entry = zip.nextEntry
            }
        }
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val rels = parseRels(entries["xl/_rels/workbook.xml.rels"])
        val workbook = entries["xl/workbook.xml"] ?: return emptyMap()
        val sheets = mutableMapOf<String, List<List<String>>>()
        Regex("""<sheet[^>]*name="([^"]+)"[^>]*r:id="([^"]+)"""").findAll(workbook).forEach { match ->
            val target = rels[match.groupValues[2]] ?: return@forEach
            val path = if (target.startsWith("/")) target.removePrefix("/") else "xl/$target"
            entries[path]?.let { sheets[match.groupValues[1]] = parseSheet(it, sharedStrings) }
        }
        return sheets
    }

    private fun parseSharedStrings(xml: String?): List<String> {
        if (xml.isNullOrBlank()) return emptyList()
        return Regex("""<si>(.*?)</si>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { match ->
            Regex("""<t[^>]*>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(match.groupValues[1]).joinToString("") { it.groupValues[1] }
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
        }.toList()
    }

    private fun parseRels(xml: String?): Map<String, String> {
        if (xml.isNullOrBlank()) return emptyMap()
        return Regex("""<Relationship[^>]*Id="([^"]+)"[^>]*Target="([^"]+)"""")
            .findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun parseSheet(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        Regex("""<row[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { rowMatch ->
            val cells = mutableListOf<String>()
            Regex("""<c\s([^>]*?)(?:/>|>(.*?)</c>)""", RegexOption.DOT_MATCHES_ALL)
                .findAll(rowMatch.groupValues[1]).forEach { cellMatch ->
                    val attrs = cellMatch.groupValues[1]
                    val type = Regex("""t="([^"]+)"""").find(attrs)?.groupValues?.get(1)
                    val ref = Regex("""r="([A-Z]+)\d+"""").find(attrs)?.groupValues?.get(1)
                    while (cells.size < columnIndex(ref)) cells.add("")
                    val body = cellMatch.groupValues.getOrNull(2).orEmpty()
                    val raw = Regex("""<v>(.*?)</v>""", RegexOption.DOT_MATCHES_ALL)
                        .find(body)?.groupValues?.get(1)
                        ?: Regex("""<t[^>]*>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
                            .find(body)?.groupValues?.get(1).orEmpty()
                    cells.add(
                        when (type) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: ""
                            "n", null -> raw.toDoubleOrNull()?.roundToLong()?.toString() ?: raw
                            else -> raw
                        },
                    )
                }
            if (cells.any { it.isNotBlank() }) rows.add(cells)
        }
        return rows
    }

    private fun columnIndex(letters: String?): Int {
        var index = 0
        letters?.forEach { index = index * 26 + (it - 'A' + 1) }
        return index - 1
    }
}
