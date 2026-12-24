package com.dns.salarytracker.data.repository

import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.remote.CsvParser
import com.dns.salarytracker.data.remote.SalarySheetParser
import com.dns.salarytracker.data.remote.ScheduleSheetParser
import com.dns.salarytracker.data.remote.XlsxParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Импорт локального .xlsx / .csv через SAF: зарплата ищется по заголовку «Дата». */
class FileImporter(
    private val db: AppDatabase,
    private val resolver: CatalogResolver,
) {

    suspend fun importFile(
        bytes: ByteArray,
        mimeType: String,
        employeeName: String = "Сотрудник",
        storeName: String? = null,
    ) = withContext(Dispatchers.IO) {
        val (employeeId, storeId) = resolver.resolve(employeeName, storeName)
        val sheets: Map<String, List<List<String>>> = when {
            mimeType.contains("spreadsheet") || mimeType.contains("excel") ->
                XlsxParser.parse(bytes.inputStream())
            else -> mapOf("import" to CsvParser.parse(bytes.decodeToString()))
        }
        val snapshots = sheets.values.flatMap { SalarySheetParser.parse(it, employeeId, storeId) }
        val shifts = sheets.entries.flatMap { (sheetName, rows) ->
            ScheduleSheetParser.parse(rows, employeeId, storeId, employeeName, sheetName)
        }
        if (snapshots.isNotEmpty()) db.snapshotDao().upsertSnapshots(snapshots)
        if (shifts.isNotEmpty()) db.scheduleDao().upsertShifts(shifts)
    }
}
