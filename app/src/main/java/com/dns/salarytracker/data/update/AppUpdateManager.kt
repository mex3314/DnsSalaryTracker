package com.dns.salarytracker.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.dns.salarytracker.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val tagName: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val sha256: String?,
)

data class AppUpdateCheck(
    val update: AppUpdateInfo?,
    val message: String,
    val retryable: Boolean = false,
)

/** Проверка релизов, скачивание APK и запуск системного установщика. */
class AppUpdateManager(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .dns(com.dns.salarytracker.data.remote.FallbackDns())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun isNetworkAvailable(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun currentVersionCode(): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return PackageInfoCompat.getLongVersionCode(info)
    }

    suspend fun checkForUpdate(): AppUpdateCheck = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext AppUpdateCheck(null, "Нет интернета. Показаны локальные данные.", retryable = true)
        }
        runCatching {
            val repo = "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
            val request = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DnsSalaryTracker-Android")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext AppUpdateCheck(null, "Релизы пока не опубликованы.")
                }
                if (response.code == 403 || response.code == 429) {
                    return@withContext checkLatestViaHtml(repo)
                }
                if (!response.isSuccessful) {
                    return@withContext AppUpdateCheck(
                        null,
                        "GitHub вернул ошибку ${response.code}. Попробуйте позже.",
                        retryable = response.code >= 500,
                    )
                }
                val json = JSONObject(response.body?.string().orEmpty())
                val tag = json.optString("tag_name")
                val remoteVersion = parseVersionCode(tag)
                    ?: return@withContext AppUpdateCheck(null, "Неизвестный формат версии релиза: $tag")
                val currentVersion = currentVersionCode().toInt()
                if (remoteVersion <= currentVersion) {
                    return@withContext AppUpdateCheck(
                        null, "Установлена последняя версия (код $currentVersion).",
                    )
                }
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var sha256: String? = null
                if (assets != null) {
                    for (index in 0 until assets.length()) {
                        val asset = assets.getJSONObject(index)
                        val name = asset.optString("name")
                        if (name.endsWith(".apk")) {
                            if (apkUrl.isEmpty() || name == "app-release.apk") {
                                apkUrl = asset.optString("browser_download_url")
                                sha256 = asset.optString("digest")
                                    .removePrefix("sha256:")
                                    .takeIf { it.length == 64 }
                            }
                            if (name == "app-release.apk") break
                        }
                    }
                }
                if (apkUrl.isBlank()) {
                    AppUpdateCheck(null, "В последнем релизе не найден APK-файл.")
                } else {
                    AppUpdateCheck(
                        AppUpdateInfo(
                            versionCode = remoteVersion,
                            tagName = tag,
                            title = json.optString("name").ifBlank { "Версия $tag" },
                            notes = json.optString("body").take(1200),
                            apkUrl = apkUrl,
                            sha256 = sha256,
                        ),
                        "",
                    )
                }
            }
        }.getOrElse { error ->
            AppUpdateCheck(
                null,
                "Не удалось проверить обновление: ${error.message ?: "ошибка сети"}",
                retryable = true,
            )
        }
    }

    suspend fun downloadUpdate(
        update: AppUpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val directory = File(context.filesDir, "updates").apply { mkdirs() }
        val target = File(directory, "app-release.apk")
        val temporary = File(directory, "app-release.downloading")
        temporary.delete()

        val request = Request.Builder()
            .url(update.apkUrl)
            .header("User-Agent", "DnsSalaryTracker-Android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Ошибка скачивания: ${response.code}")
            val body = response.body ?: throw IllegalStateException("Пустой ответ при скачивании")
            val total = body.contentLength()
            body.byteStream().use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) onProgress(((copied * 100L) / total).toInt().coerceIn(0, 100))
                    }
                }
            }
        }

        if (update.sha256 != null && sha256(temporary) != update.sha256) {
            temporary.delete()
            throw IllegalStateException("Контрольная сумма APK не совпала")
        }
        val packageInfo = context.packageManager.getPackageArchiveInfo(
            temporary.absolutePath,
            PackageManager.GET_ACTIVITIES,
        )
        if (packageInfo?.packageName != context.packageName) {
            temporary.delete()
            throw IllegalStateException("Скачанный файл не является пакетом ${context.packageName}")
        }
        if (target.exists()) target.delete()
        if (!temporary.renameTo(target)) throw IllegalStateException("Не удалось сохранить APK")
        onProgress(100)
        target
    }

    fun canRequestPackageInstalls(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun launchInstaller(apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Запасной путь при исчерпании лимита анонимного API GitHub: редирект /releases/latest без лимита. */
    private suspend fun checkLatestViaHtml(repo: String): AppUpdateCheck =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("https://github.com/$repo/releases/latest")
                    .header("User-Agent", "DnsSalaryTracker-Android")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext AppUpdateCheck(
                            null,
                            "GitHub недоступен (код ${response.code}). Попробуйте позже.",
                            retryable = true,
                        )
                    }
                    val tag = extractReleaseTagFromUrl(response.request.url.toString())
                        ?: return@withContext AppUpdateCheck(null, "Релизы пока не опубликованы.")
                    val remoteVersion = parseVersionCode(tag)
                        ?: return@withContext AppUpdateCheck(null, "Неизвестный формат версии релиза: $tag")
                    val currentVersion = currentVersionCode().toInt()
                    if (remoteVersion <= currentVersion) {
                        return@withContext AppUpdateCheck(
                            null,
                            "Установлена последняя версия (код $currentVersion).",
                        )
                    }
                    val apkUrl = "https://github.com/$repo/releases/download/$tag/app-release.apk"
                    AppUpdateCheck(
                        AppUpdateInfo(
                            versionCode = remoteVersion,
                            tagName = tag,
                            title = "DNS Зарплата $tag",
                            notes = "Прямая проверка через страницу GitHub Releases.",
                            apkUrl = apkUrl,
                            sha256 = null,
                        ),
                        "",
                    )
                }
            }.getOrElse { error ->
                AppUpdateCheck(
                    null,
                    "Не удалось проверить обновление: ${error.message ?: "ошибка сети"}",
                    retryable = true,
                )
            }
        }

    private fun parseVersionCode(tag: String): Int? = parseReleaseVersionCode(tag)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

internal fun parseReleaseVersionCode(tag: String): Int? =
    tag.trim().removePrefix("v").removePrefix("V").toIntOrNull()

internal fun extractReleaseTagFromUrl(url: String): String? {
    val marker = "/releases/tag/"
    val index = url.indexOf(marker)
    if (index < 0) return null
    val rawTag = url.substring(index + marker.length).substringBefore("?").substringBefore("#").trim()
    return rawTag.takeIf { it.isNotBlank() && !it.contains('/') }
}
