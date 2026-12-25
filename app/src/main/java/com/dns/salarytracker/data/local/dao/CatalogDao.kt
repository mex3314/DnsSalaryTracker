package com.dns.salarytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.dns.salarytracker.data.local.entity.EmployeeEntity
import com.dns.salarytracker.data.local.entity.StoreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {

    @Upsert
    suspend fun upsertEmployee(employee: EmployeeEntity): Long

    @Upsert
    suspend fun upsertEmployees(employees: List<EmployeeEntity>)

    @Upsert
    suspend fun upsertStore(store: StoreEntity): Long

    @Upsert
    suspend fun upsertStores(stores: List<StoreEntity>)

    @Query("SELECT * FROM employees WHERE isActive = 1 ORDER BY name ASC")
    fun observeEmployees(): Flow<List<EmployeeEntity>>

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    suspend fun getEmployeeById(id: Long): EmployeeEntity?

    @Query("UPDATE employees SET position = :position WHERE id = :id")
    suspend fun updateEmployeePosition(id: Long, position: String)

    @Query("SELECT * FROM employees WHERE key = :key LIMIT 1")
    suspend fun getEmployeeByKey(key: String): EmployeeEntity?

    @Query("SELECT * FROM employees WHERE lower(name) = lower(:name) ORDER BY isActive DESC LIMIT 1")
    suspend fun getEmployeeByNameIgnoreCase(name: String): EmployeeEntity?

    @Query("SELECT * FROM stores ORDER BY name ASC")
    fun observeStores(): Flow<List<StoreEntity>>

    @Query("SELECT * FROM employees")
    suspend fun getAllEmployeesOnce(): List<EmployeeEntity>

    @Query("SELECT * FROM stores")
    suspend fun getAllStoresOnce(): List<StoreEntity>

    @Query("SELECT * FROM stores WHERE key = :key LIMIT 1")
    suspend fun getStoreByKey(key: String): StoreEntity?
}
