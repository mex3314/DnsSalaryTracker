package com.dns.salarytracker.data.repository

import android.content.Context
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.remote.AppsScriptClient
import com.dns.salarytracker.data.remote.CsvParser
import com.dns.salarytracker.data.remote.SalarySheetParser
import com.dns.salarytracker.data.remote.StoreSalaryParser
import com.dns.salarytracker.data.remote.ScheduleSheetParser
import com.dns.salarytracker.data.remote.SheetsUrls
import com.dns.salarytracker.data.settings.AppSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

data class SyncResult(
    val salarySnapshots: Int = 0,
    val scheduleShifts: Int = 0,
    val errors: List<String> = emptyList(),
)

/** Синхронизация зарплатных и графиковых листов в Room; снимок — результат upsert по дате. */
class SheetsRepository(
    context: Context,
    private val db: AppDatabase = AppDatabase.getInstance(context),
    private val fetcher: SheetsFetcher = SheetsFetcher(),
    private val resolver: CatalogResolver = CatalogResolver(db),
) {
    private val appContext: Context = context.applicationContext

    val fileImporter: FileImporter = FileImporter(db, resolver)

    suspend fun syncAll(
        salaryUrl: String,
        scheduleUrl: String,
        salaryEmployeeId: Long? = null,
        scheduleEmployeeId: Long? = null,
        employeeName: String = "Сотрудник",
        storeName: String? = null,
    ): SyncResult = withContext(Dispatchers.IO) {
        val (salaryEmpId, salaryStoreId) = resolveById(salaryEmployeeId, employeeName, storeName)
        val scheduleStoreId = scheduleEmployeeId
            ?.let { db.catalogDao().getEmployeeById(it)?.storeId }
        SyncResult(
            salarySnapshots = syncSalary(salaryUrl, salaryEmpId, salaryStoreId),
            scheduleShifts = syncSchedule(scheduleUrl, scheduleStoreId),
        )
    }

    /** Ручное обновление только графика с явными ошибками скачивания и разбора. */
    suspend fun syncScheduleOnly(scheduleUrl: String): Int = withContext(Dispatchers.IO) {
        val id = SheetsUrls.extractId(scheduleUrl)
            ?: throw IllegalArgumentException("В настройках некорректная ссылка на таблицу графика")
        val gid = SheetsUrls.extractGid(scheduleUrl)
        if (gid != null) {
            val csv = fetcher.fetchCsv(SheetsUrls.gvizGidUrl(id, gid))
                ?: throw IllegalStateException(fetcher.lastErrorMessage ?: "Не удалось скачать лист графика")
            val discovered = fetcher.fetchSheetNames(id)
            val sheetName = findSheetNameForGid(id, csv, discovered)
            val imported = importSchedule(CsvParser.parse(csv), null, sheetName)
            if (imported == 0) throw IllegalStateException("В листе не найдено распознаваемых смен")
            return@withContext imported
        }
        syncSchedule(scheduleUrl, null)
    }

    /** Ручное обновление только зарплаты для кнопки на главной. */
    suspend fun syncSalaryOnly(salaryUrl: String, salaryEmployeeId: Long? = null): Int =
        withContext(Dispatchers.IO) {
            val (employeeId, storeId) = resolveById(salaryEmployeeId, "Сотрудник", null)
            syncSalary(salaryUrl, employeeId, storeId)
        }

    /** Сотрудник по id из привязки; если не задан или удалён — fallback по имени. */
    private suspend fun resolveById(id: Long?, fallbackName: String, storeName: String?): Pair<Long, Long?> {
        if (id != null) {
            val employee = db.catalogDao().getEmployeeById(id)
            if (employee != null) return employee.id to employee.storeId
        }
        return resolver.resolve(fallbackName, storeName)
    }

    private suspend fun syncSalary(url: String, employeeId: Long, storeId: Long?): Int {
        val settings = runCatching { AppSettingsStore(appContext).read() }.getOrNull()
        if (settings != null && settings.appsScriptUrl.isNotBlank()) {
            val viaScript = runCatching {
                syncSalaryViaScript(settings.appsScriptUrl, settings.appsScriptToken, employeeId, storeId)
            }.getOrDefault(0)
            if (viaScript > 0) return viaScript
        }

        val id = SheetsUrls.extractId(url) ?: return 0
        // CSV по gid сохраняет колонку «Роль» и раздельные строки шапки (gviz теряет УСМ/СВМ).
        val gidByName = fetcher.fetchSheetGids(id)
        val discovered = gidByName.keys.toList().ifEmpty { fetcher.fetchSheetNames(id) }
        val names = discovered.ifEmpty { SheetsUrls.salaryMonthSheetNames() }
            .filter { SheetsUrls.isMonthlySalarySheet(it) || isStoreSheet(it) }
        if (names.isEmpty()) return 0

        val storeNames = names.filter(::isStoreSheet)
        val monthlyNames = names.filter { SheetsUrls.isMonthlySalarySheet(it) }
        val fetched = fetcher.fetchStoreSalarySheets(id, storeNames, gidByName) +
            fetcher.fetchSheets(id, monthlyNames)

        val snapshots = mutableListOf<DailySnapshotEntity>()
        for ((name, csv) in fetched) {
            val rows = CsvParser.parse(csv)
            if (SheetsUrls.isMonthlySalarySheet(name)) {
                snapshots += SalarySheetParser.parse(rows, employeeId, storeId)
            } else {
                for (parsed in StoreSalaryParser.parse(rows)) {
                    val (empId, resolvedStoreId) = resolver.resolve(parsed.employeeName, name)
                    if (parsed.role.isNotBlank()) {
                        db.catalogDao().updateEmployeePosition(empId, parsed.role)
                    }
                    snapshots += DailySnapshotEntity(
                        date = parsed.date, monthKey = parsed.date.take(7),
                        employeeId = empId, storeId = resolvedStoreId,
                        oklad = parsed.oklad, fixedBonus = parsed.fixedBonus,
                        totalBonus = parsed.totalBonus, currentSalary = parsed.currentSalary,
                        forecastSalary = parsed.forecastSalary, bonusDetails = parsed.bonusDetails,
                        statsDetails = parsed.statsDetails,
                    )
                }
            }
        }
        val inserted = if (snapshots.isNotEmpty()) db.snapshotDao().insertSnapshotsIgnore(snapshots) else emptyList()
        // Прошлые дни не перезаписываются новым срезом с той же датой в шапке листа.
        return inserted.count { it > 0L }
    }

    /** Чтение листов напрямую через Apps Script: точные строки и колонка «Роль» без gviz и HTML‑парсинга. */
    private suspend fun syncSalaryViaScript(
        scriptUrl: String,
        token: String,
        employeeId: Long,
        storeId: Long?,
    ): Int = kotlinx.coroutines.coroutineScope {
        val client = AppsScriptClient()
        val ping = client.ping(scriptUrl, token)
        val names = ping.sheets.map { it.first }
        val storeNames = names.filter(::isStoreSheet)
        val monthlyNames = names.filter { SheetsUrls.isMonthlySalarySheet(it) }
        val gidByName = ping.sheets.toMap()
        val dispatcher = Dispatchers.IO.limitedParallelism(4)

        val storeRows = storeNames.map { name ->
            async(dispatcher) {
                name to client.fetchSheetRows(scriptUrl, token, gidByName[name].orEmpty())
            }
        }.map { it.await() }

        val snapshots = mutableListOf<DailySnapshotEntity>()
        for ((name, rows) in storeRows) {
            for (parsed in StoreSalaryParser.parse(rows)) {
                val (empId, resolvedStoreId) = resolver.resolve(parsed.employeeName, name)
                if (parsed.role.isNotBlank()) {
                    db.catalogDao().updateEmployeePosition(empId, parsed.role)
                }
                snapshots += DailySnapshotEntity(
                    date = parsed.date, monthKey = parsed.date.take(7),
                    employeeId = empId, storeId = resolvedStoreId,
                    oklad = parsed.oklad, fixedBonus = parsed.fixedBonus,
                    totalBonus = parsed.totalBonus, currentSalary = parsed.currentSalary,
                    forecastSalary = parsed.forecastSalary, bonusDetails = parsed.bonusDetails,
                    statsDetails = parsed.statsDetails,
                )
            }
        }
        for (name in monthlyNames) {
            val gid = gidByName[name] ?: continue
            val rows = client.fetchSheetRows(scriptUrl, token, gid)
            snapshots += SalarySheetParser.parse(rows, employeeId, storeId)
        }

        if (snapshots.isEmpty()) return@coroutineScope 0
        // Пишем только новые даты: если дата из шапки уже зафиксирована в истории — оставляем исходную запись.
        val inserted = db.snapshotDao().insertSnapshotsIgnore(snapshots)
        inserted.count { it > 0L }
    }

    /** Лист магазина: не служебный, не справочник (имя не начинается с «.»), не числовой («1»). */
    private fun isStoreSheet(name: String): Boolean =
        !name.trimStart().startsWith(".") &&
            name.trim().toIntOrNull() == null &&
            !SheetsUrls.isServiceSheet(name)

    private suspend fun syncSchedule(url: String, fallbackStoreId: Long?): Int {
        val id = SheetsUrls.extractId(url) ?: return 0
        val discovered = fetcher.fetchSheetNames(id)
        val gid = SheetsUrls.extractGid(url)

        if (gid != null) {
            val csv = fetcher.fetchCsv(SheetsUrls.gvizGidUrl(id, gid)) ?: return 0
            val sheetName = findSheetNameForGid(id, csv, discovered)
            return importSchedule(
                rows = CsvParser.parse(csv),
                storeId = fallbackStoreId,
                sheetName = sheetName,
            )
        }

        val monthlyNames = discovered.filter { SheetsUrls.isMonthlyScheduleSheet(it) }
        if (monthlyNames.isNotEmpty()) {
            var imported = 0
            for ((name, csv) in fetcher.fetchSheets(id, monthlyNames)) {
                imported += importSchedule(CsvParser.parse(csv), fallbackStoreId, name)
            }
            return imported
        }

        val csv = fetcher.fetchFirstSheet(id) ?: return 0
        return importSchedule(
            rows = CsvParser.parse(csv),
            storeId = fallbackStoreId,
            sheetName = discovered.firstOrNull(),
        )
    }

    /** Определяет имя конкретного gid-листа для правильного расчёта месяца и года. */
    private suspend fun findSheetNameForGid(
        spreadsheetId: String,
        gidCsv: String,
        discovered: List<String>,
    ): String? {
        val candidates = discovered.filter { SheetsUrls.isMonthlyScheduleSheet(it) }
        if (candidates.isEmpty()) return null
        val targetRows = CsvParser.parse(gidCsv)
        return fetcher.fetchSheets(spreadsheetId, candidates)
            .firstOrNull { (_, csv) -> CsvParser.parse(csv) == targetRows }
            ?.first
    }

    /** Импортирует всех людей с листа и связывает их с сотрудниками из зарплатного справочника. */
    private suspend fun importSchedule(
        rows: List<List<String>>,
        storeId: Long?,
        sheetName: String?,
    ): Int {
        val groups = ScheduleSheetParser.parseAll(rows, null, sheetName)
        val toUpsert = mutableListOf<com.dns.salarytracker.data.local.entity.ScheduleShiftEntity>()
        for (group in groups) {
            val existing = db.catalogDao()
                .getEmployeeByNameIgnoreCase(group.employeeName)
            val employeeId = existing?.id
                ?: resolver.resolve(group.employeeName, null).first
            val resolvedStoreId = existing?.storeId ?: storeId
            toUpsert += group.shifts.map {
                it.copy(employeeId = employeeId, storeId = resolvedStoreId)
            }
        }
        if (toUpsert.isNotEmpty()) db.scheduleDao().upsertShifts(toUpsert)
        return toUpsert.size
    }
}
