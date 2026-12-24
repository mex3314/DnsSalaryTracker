package com.dns.salarytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "employees",
    indices = [Index(value = ["key"], unique = true)],
)
data class EmployeeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val name: String,
    val storeId: Long? = null,
    val position: String = "",
    val isActive: Boolean = true,
)

@Entity(
    tableName = "stores",
    indices = [Index(value = ["key"], unique = true)],
)
data class StoreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val name: String,
    val city: String = "",
)
