package com.dns.salarytracker.data.repository

import com.dns.salarytracker.data.remote.SheetsUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request

/** Загрузка листов через gviz/tq, параллельно — до 4 потоков (limitedParallelism). */
class SheetsFetcher(private val client: OkHttpClient = OkHttpClient()) {

    suspend fun fetchSheets(
        spreadsheetId: String,
        sheetNames: List<String>,
    ): List<Pair<String, String>> = coroutineScope {
        val dispatcher = Dispatchers.IO.limitedParallelism(4)
        sheetNames.map { name ->
            async(dispatcher) {
                fetchCsv(SheetsUrls.gvizCsvUrl(spreadsheetId, name))?.let { name to it }
            }
        }.awaitAll().filterNotNull()
    }

    /** Реальные имена листов из HTML редактора (без API-ключа); пусто при ошибке сети. */
    fun fetchSheetNames(spreadsheetId: String): List<String> {
        val html = fetchCsv("https://docs.google.com/spreadsheets/d/$spreadsheetId/edit") ?: return emptyList()
        return Regex("""docs-sheet-tab-caption">([^<]*)<""").findAll(html)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun fetchFirstSheet(spreadsheetId: String): String? =
        fetchCsv("https://docs.google.com/spreadsheets/d/$spreadsheetId/gviz/tq?tqx=out:csv")

    fun fetchCsv(url: String): String? = runCatching {
        val request = Request.Builder().url(url)
            .header("User-Agent", "DNS Salary Tracker").build()
        client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }.getOrNull()
}
