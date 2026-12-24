package com.dns.salarytracker.data.repository

import android.util.Log
import com.dns.salarytracker.data.remote.SheetsUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request

/** Загрузка листов через gviz/tq, параллельно — до 4 потоков (limitedParallelism). */
class SheetsFetcher(baseClient: OkHttpClient = OkHttpClient()) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .dns(com.dns.salarytracker.data.remote.FallbackDns())
        .build()

    var lastErrorMessage: String? = null
        private set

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

    /** Имена и gid магазинных листов из HTML редактора. */
    fun fetchSheetGids(spreadsheetId: String): Map<String, String> {
        val html = fetchCsv("https://docs.google.com/spreadsheets/d/$spreadsheetId/edit") ?: return emptyMap()
        return com.dns.salarytracker.data.remote.SheetsUrls.parseSheetGidPairs(html)
    }

    /** CSV магазинных листов по gid (роли сохраняются); без gid — запасной gviz. */
    suspend fun fetchStoreSalarySheets(
        spreadsheetId: String,
        sheetNames: List<String>,
        gidByName: Map<String, String>,
    ): List<Pair<String, String>> = coroutineScope {
        val dispatcher = Dispatchers.IO.limitedParallelism(4)
        sheetNames.map { name ->
            async(dispatcher) {
                val gid = gidByName[name]
                val url = if (gid != null) {
                    SheetsUrls.exportCsvGidUrl(spreadsheetId, gid)
                } else {
                    SheetsUrls.gvizCsvUrl(spreadsheetId, name)
                }
                fetchCsv(url)?.let { name to it }
            }
        }.awaitAll().filterNotNull()
    }

    /** Реальные имена листов из HTML редактора (без API-ключа); пусто при ошибке сети. */
    fun fetchSheetNames(spreadsheetId: String): List<String> {
        val html = fetchCsv("https://docs.google.com/spreadsheets/d/$spreadsheetId/edit") ?: return emptyList()
        return Regex("""docs-sheet-tab-caption">([^<]*)<""").findAll(html)
            .map { it.groupValues[1].trim().replace("&quot;", "\"").replace("&amp;", "&") }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    fun fetchFirstSheet(spreadsheetId: String): String? =
        fetchCsv("https://docs.google.com/spreadsheets/d/$spreadsheetId/gviz/tq?tqx=out:csv")

    fun fetchCsv(url: String): String? {
        lastErrorMessage = null
        return runCatching {
            val request = Request.Builder().url(url)
                .header("User-Agent", "DNS Salary Tracker").build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else {
                    lastErrorMessage = "HTTP ${response.code}"
                    Log.w("SheetsFetcher", "HTTP ${response.code} for $url")
                    null
                }
            }
        }.onFailure { error ->
            lastErrorMessage = "${error.javaClass.simpleName}: ${error.message}"
            Log.w("SheetsFetcher", "Fetch failed: $lastErrorMessage for $url")
        }.getOrNull()
    }
}
