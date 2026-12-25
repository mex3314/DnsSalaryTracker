package com.dns.salarytracker.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Один облачный снимок сотрудника, независимый от локального autoGenerate id. */
data class CloudSnapshotItem(
    val date: String,
    val employeeName: String,
    val position: String,
    val storeName: String,
    val oklad: Long,
    val fixedBonus: Long,
    val totalBonus: Long,
    val currentSalary: Long,
    val forecastSalary: Long,
    val bonusDetails: String?,
    val statsDetails: String?,
    val updatedAt: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("date", date)
        .put("employeeName", employeeName)
        .put("position", position)
        .put("storeName", storeName)
        .put("oklad", oklad)
        .put("fixedBonus", fixedBonus)
        .put("totalBonus", totalBonus)
        .put("currentSalary", currentSalary)
        .put("forecastSalary", forecastSalary)
        .put("bonusDetails", bonusDetails.orEmpty())
        .put("statsDetails", statsDetails.orEmpty())
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(o: JSONObject) = CloudSnapshotItem(
            date = o.optString("date").trim(),
            employeeName = o.optString("employeeName").trim(),
            position = o.optString("position"),
            storeName = o.optString("storeName"),
            oklad = o.optLong("oklad"),
            fixedBonus = o.optLong("fixedBonus"),
            totalBonus = o.optLong("totalBonus"),
            currentSalary = o.optLong("currentSalary"),
            forecastSalary = o.optLong("forecastSalary"),
            bonusDetails = o.optString("bonusDetails").takeIf { it.isNotBlank() },
            statsDetails = o.optString("statsDetails").takeIf { it.isNotBlank() },
            updatedAt = o.optLong("updatedAt"),
        )
    }
}

data class ScriptPingResult(
    val sheets: List<Pair<String, String>>, // имя листа -> gid
    val historyCount: Int,
)

/** Клиент веб‑приложения Google Apps Script. Ничего не знает о ссылках по умолчанию — они приходят из настроек. */
class AppsScriptClient(baseClient: OkHttpClient = OkHttpClient()) {

    private val client = baseClient.newBuilder()
        .dns(FallbackDns())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
        .writeTimeout(50, TimeUnit.SECONDS)
        .callTimeout(65, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun ping(baseUrl: String, token: String): ScriptPingResult = withContext(Dispatchers.IO) {
        val url = buildGetUrl(baseUrl, token, "ping")
        val root = execute(Request.Builder().url(url).header("Cache-Control", "no-cache").get().build())
        val sheetsJson = root.optJSONArray("sheets") ?: JSONArray()
        val sheets = mutableListOf<Pair<String, String>>()
        for (i in 0 until sheetsJson.length()) {
            val s = sheetsJson.getJSONObject(i)
            sheets.add(s.optString("name") to s.optString("gid"))
        }
        ScriptPingResult(sheets = sheets, historyCount = root.optInt("historyCount", 0))
    }

    /** Возвращает строки листа как их видит пользователь в таблице (getDisplayValues), без потери колонки «Роль». */
    suspend fun fetchSheetRows(baseUrl: String, token: String, gid: String): List<List<String>> =
        withContext(Dispatchers.IO) {
            val url = buildGetUrl(baseUrl, token, "sheet").toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("gid", gid).build()
            val root = execute(Request.Builder().url(url).header("Cache-Control", "no-cache").get().build())
            val arr = root.optJSONArray("rows") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val rowArr = arr.getJSONArray(i)
                    val row = ArrayList<String>(rowArr.length())
                    for (j in 0 until rowArr.length()) {
                        row.add(if (rowArr.isNull(j)) "" else rowArr.optString(j, ""))
                    }
                    add(row)
                }
            }
        }

    suspend fun fetchHistory(baseUrl: String, token: String): List<CloudSnapshotItem> =
        withContext(Dispatchers.IO) {
            val url = buildGetUrl(baseUrl, token, "history")
            val root = execute(Request.Builder().url(url).header("Cache-Control", "no-cache").get().build())
            val arr = root.optJSONArray("items") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = CloudSnapshotItem.fromJson(arr.getJSONObject(i))
                    if (item.date.isNotBlank() && item.employeeName.isNotBlank()) add(item)
                }
            }
        }

    suspend fun saveSnapshots(
        baseUrl: String,
        token: String,
        items: List<CloudSnapshotItem>,
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var saved = 0
        var total = 0
        for (chunk in items.chunked(250)) {
            val body = JSONObject()
                .put("action", "saveSnapshots")
                .put("token", token.trim())
                .put("items", JSONArray(chunk.map { it.toJson() }))
            val request = Request.Builder()
                .url(normalizeUrl(baseUrl))
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val root = execute(request)
            saved += root.optInt("saved", chunk.size)
            total = root.optInt("total", total)
        }
        saved to total
    }

    private fun normalizeUrl(baseUrl: String): String {
        val clean = baseUrl.trim()
        require(clean.startsWith("http://") || clean.startsWith("https://")) {
            "Вставьте полную ссылку веб‑приложения, начинающуюся с https://"
        }
        return clean
    }

    private fun buildGetUrl(baseUrl: String, token: String, action: String): String =
        normalizeUrl(baseUrl).toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("action", action)
            .addQueryParameter("token", token.trim())
            .build()
            .toString()

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty().trim()
            if (!response.isSuccessful) {
                throw IllegalStateException("Сервер вернул HTTP ${response.code}. Проверьте ссылку веб‑приложения.")
            }
            if (raw.startsWith("<")) {
                throw IllegalStateException(
                    "Вместо данных Google вернул HTML‑страницу входа. В настройках развёртывания выберите «Who has access: Anyone».",
                )
            }
            val root = runCatching { JSONObject(raw) }.getOrElse {
                throw IllegalStateException("Ответ скрипта не похож на JSON: ${raw.take(120)}")
            }
            if (!root.optBoolean("ok", false)) {
                throw IllegalStateException(root.optString("error", "Скрипт вернул ошибку без текста"))
            }
            return root
        }
    }
}
