package com.dns.salarytracker.data.repository

import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.local.entity.EmployeeEntity
import com.dns.salarytracker.data.local.entity.StoreEntity

/** Get-or-create сотрудника и магазина по ключу (slug имени), личные таблицы — один сотрудник. */
class CatalogResolver(private val db: AppDatabase) {

    suspend fun resolve(employeeName: String, storeName: String?): Pair<Long, Long?> {
        val storeId = storeName?.takeIf { it.isNotBlank() }?.let { name ->
            val key = slug(name)
            db.catalogDao().getStoreByKey(key)?.id
                ?: db.catalogDao().upsertStore(StoreEntity(key = key, name = name))
        }
        val key = slug(employeeName)
        val existing = db.catalogDao().getEmployeeByKey(key)
        val employeeId = existing?.id
            ?: db.catalogDao().upsertEmployee(
                EmployeeEntity(key = key, name = employeeName, storeId = storeId),
            )
        return employeeId to storeId
    }

    private fun slug(value: String): String =
        value.trim().lowercase().replace(Regex("""\s+"""), "-").ifBlank { "employee" }
}
