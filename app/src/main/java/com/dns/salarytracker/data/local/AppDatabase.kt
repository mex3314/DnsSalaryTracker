package com.dns.salarytracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.dns.salarytracker.data.local.dao.CatalogDao
import com.dns.salarytracker.data.local.dao.ScheduleDao
import com.dns.salarytracker.data.local.dao.SnapshotDao
import com.dns.salarytracker.data.local.entity.DailySnapshotEntity
import com.dns.salarytracker.data.local.entity.EmployeeEntity
import com.dns.salarytracker.data.local.entity.ScheduleShiftEntity
import com.dns.salarytracker.data.local.entity.StoreEntity

@Database(
    entities = [
        EmployeeEntity::class,
        StoreEntity::class,
        DailySnapshotEntity::class,
        ScheduleShiftEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun catalogDao(): CatalogDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        private const val DATABASE_NAME = "dns_salary_tracker.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
