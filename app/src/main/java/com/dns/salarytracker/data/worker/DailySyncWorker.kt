package com.dns.salarytracker.data.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import java.util.concurrent.TimeUnit

class DailySyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = AppSettingsStore(applicationContext).read()
        if (!settings.backgroundRefresh) return Result.success()
        if (settings.salaryUrl.isBlank() && settings.scheduleUrl.isBlank()) return Result.success()
        return runCatching {
            val database = com.dns.salarytracker.data.local.AppDatabase.getInstance(applicationContext)
            val beforeCount = database.snapshotDao().countSnapshots()
            SheetsRepository(applicationContext).syncAll(
                settings.salaryUrl,
                settings.scheduleUrl,
                settings.salaryEmployeeId,
                settings.scheduleEmployeeId,
            )
            if (settings.notifyNewData) {
                val added = database.snapshotDao().countSnapshots() - beforeCount
                UpdateNotifications.showNewSnapshots(applicationContext, added)
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "daily_salary_sync"

        fun schedule(context: Context, enabled: Boolean, intervalHours: Int) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<DailySyncWorker>(
                intervalHours.coerceIn(1, 24).toLong(),
                TimeUnit.HOURS,
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun scheduleDaily(context: Context) = schedule(context, true, 24)
    }
}
