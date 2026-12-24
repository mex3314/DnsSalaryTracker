package com.dns.salarytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.dns.salarytracker.data.local.entity.ScheduleShiftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {

    @Upsert
    suspend fun upsertShift(shift: ScheduleShiftEntity)

    @Upsert
    suspend fun upsertShifts(shifts: List<ScheduleShiftEntity>)

    @Query(
        "SELECT * FROM schedule_shifts WHERE employeeId = :employeeId ORDER BY date ASC",
    )
    fun observeShifts(employeeId: Long): Flow<List<ScheduleShiftEntity>>

    @Query(
        "SELECT * FROM schedule_shifts " +
            "WHERE employeeId = :employeeId AND date BETWEEN :fromDate AND :toDate " +
            "ORDER BY date ASC",
    )
    suspend fun getShiftsInRange(employeeId: Long, fromDate: String, toDate: String): List<ScheduleShiftEntity>
}
