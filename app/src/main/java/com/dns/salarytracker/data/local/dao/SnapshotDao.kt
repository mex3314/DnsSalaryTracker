package com.dns.salarytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SnapshotDao {

    /** Вставляет только даты, которых ещё нет в базе: прошлые дни не перезаписываются новым срезом. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSnapshotsIgnore(snapshots: List<DailySnapshotEntity>): List<Long>

    @Upsert
    suspend fun upsertSnapshot(snapshot: DailySnapshotEntity)

    @Upsert
    suspend fun upsertSnapshots(snapshots: List<DailySnapshotEntity>)

    @Query("SELECT COUNT(*) FROM daily_snapshots")
    suspend fun countSnapshots(): Int

    @Query("SELECT * FROM daily_snapshots ORDER BY date ASC")
    suspend fun getAllSnapshotsOnce(): List<DailySnapshotEntity>

    @Query(
        "SELECT * FROM daily_snapshots WHERE employeeId = :employeeId ORDER BY date ASC",
    )
    fun observeSnapshots(employeeId: Long): Flow<List<DailySnapshotEntity>>

    @Query(
        "SELECT * FROM daily_snapshots WHERE employeeId = :employeeId ORDER BY date DESC LIMIT 1",
    )
    suspend fun getLatest(employeeId: Long): DailySnapshotEntity?

    @Query(
        "SELECT * FROM daily_snapshots WHERE employeeId = :employeeId AND date = :date LIMIT 1",
    )
    suspend fun getByDate(employeeId: Long, date: String): DailySnapshotEntity?

    @Query(
        "SELECT * FROM daily_snapshots WHERE employeeId = :employeeId AND monthKey = :monthKey ORDER BY date ASC",
    )
    suspend fun getForMonth(employeeId: Long, monthKey: String): List<DailySnapshotEntity>

    @Query(
        "SELECT DISTINCT monthKey FROM daily_snapshots WHERE employeeId = :employeeId ORDER BY monthKey DESC",
    )
    suspend fun getMonthKeys(employeeId: Long): List<String>
}
