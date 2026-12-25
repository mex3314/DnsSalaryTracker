package com.dns.salarytracker.data.repository

import android.content.Context
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.remote.AppsScriptClient
import com.dns.salarytracker.data.remote.CloudSnapshotItem
import com.dns.salarytracker.data.settings.AppSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Перенос истории снимков между телефонами через отдельную закрытую таблицу истории в Apps Script. */
class CloudHistoryRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context.applicationContext),
    private val client: AppsScriptClient = AppsScriptClient(),
    private val settingsStore: AppSettingsStore = AppSettingsStore(context.applicationContext),
) {
    private val resolver = CatalogResolver(db)

    suspend fun uploadLocalHistory(): Int {
        val settings = settingsStore.read()
        check(settings.appsScriptUrl.isNotBlank()) { "Сначала вставьте ссылку Apps Script" }
        return uploadAll(settings.appsScriptUrl, settings.appsScriptToken)
    }

    suspend fun uploadAll(url: String, token: String): Int = withContext(Dispatchers.IO) {
        val snapshots = db.snapshotDao().getAllSnapshotsOnce()
        if (snapshots.isEmpty()) return@withContext 0
        val employeesById = db.catalogDao().getAllEmployeesOnce().associateBy { it.id }
        val storesById = db.catalogDao().getAllStoresOnce().associateBy { it.id }
        val now = System.currentTimeMillis()
        val items = snapshots.map { s ->
            val emp = employeesById[s.employeeId]
            CloudSnapshotItem(
                date = s.date,
                employeeName = emp?.name ?: "Сотрудник ${s.employeeId}",
                position = emp?.position.orEmpty(),
                storeName = storesById[s.storeId]?.name.orEmpty(),
                oklad = s.oklad,
                fixedBonus = s.fixedBonus,
                totalBonus = s.totalBonus,
                currentSalary = s.currentSalary,
                forecastSalary = s.forecastSalary,
                bonusDetails = s.bonusDetails,
                statsDetails = s.statsDetails,
                updatedAt = now,
            )
        }
        client.saveSnapshots(url, token, items).second
    }

    suspend fun downloadToLocalHistory(): Int {
        val settings = settingsStore.read()
        check(settings.appsScriptUrl.isNotBlank()) { "Сначала вставьте ссылку Apps Script" }
        return downloadAll(settings.appsScriptUrl, settings.appsScriptToken)
    }

    suspend fun downloadAll(url: String, token: String): Int = withContext(Dispatchers.IO) {
        val items = client.fetchHistory(url, token)
        val toSave = mutableListOf<DailySnapshotEntity>()
        // Если в облаке несколько версий одного дня и сотрудника — оставляем самую свежую по updatedAt.
        val dedup = LinkedHashMap<String, CloudSnapshotItem>()
        for (it in items) {
            val key = "${it.date}|${it.employeeName.trim().lowercase()}|${it.storeName.trim().lowercase()}"
            val prev = dedup[key]
            if (prev == null || it.updatedAt >= prev.updatedAt) dedup[key] = it
        }
        for (it in dedup.values) {
            if (!it.date.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) continue
            val (empId, storeId) = resolver.resolve(it.employeeName, it.storeName.ifBlank { null })
            if (it.position.isNotBlank()) {
                db.catalogDao().updateEmployeePosition(empId, it.position)
            }
            toSave.add(
                DailySnapshotEntity(
                    date = it.date,
                    monthKey = it.date.take(7),
                    employeeId = empId,
                    storeId = storeId,
                    oklad = it.oklad,
                    fixedBonus = it.fixedBonus,
                    totalBonus = it.totalBonus,
                    currentSalary = it.currentSalary,
                    forecastSalary = it.forecastSalary,
                    bonusDetails = it.bonusDetails,
                    statsDetails = it.statsDetails,
                ),
            )
        }
        if (toSave.isNotEmpty()) db.snapshotDao().upsertSnapshots(toSave)
        toSave.size
    }

    /** Авто‑резервирование свежих снимков в облако. Ошибка облака не должна ломать локальную синхронизацию. */
    suspend fun backupQuietly(snapshots: List<DailySnapshotEntity>) {
        if (snapshots.isEmpty()) return
        val settings = runCatching { settingsStore.read() }.getOrNull() ?: return
        if (settings.appsScriptUrl.isBlank()) return
        runCatching { uploadAll(settings.appsScriptUrl, settings.appsScriptToken) }
    }
}
