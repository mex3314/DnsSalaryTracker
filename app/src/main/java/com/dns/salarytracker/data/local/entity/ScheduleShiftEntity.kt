package com.dns.salarytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Смена сотрудника на дату [date] (YYYY-MM-DD) из таблицы графика.
 * Часы хранятся как Double (например, 8.0, 11.5); выходной — [isWorkDay] = false.
 */
@Entity(
    tableName = "schedule_shifts",
    primaryKeys = ["date", "employeeId"],
    indices = [Index(value = ["employeeId", "date"])],
)
data class ScheduleShiftEntity(
    val date: String,
    val employeeId: Long,
    val storeId: Long? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val hours: Double = 0.0,
    val shiftType: String? = null,
    val isWorkDay: Boolean = true,
)
