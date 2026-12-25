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
import com.dns.salarytracker.data.notifications.NotificationMoney
import com.dns.salarytracker.data.notifications.NotificationStore
import com.dns.salarytracker.data.notifications.NotificationType
import com.dns.salarytracker.data.repository.CloudHistoryRepository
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
        if (settings.salaryUrl.isBlank() && settings.scheduleUrl.isBlank() && settings.appsScriptUrl.isBlank()) {
            return Result.success()
        }
        val database = com.dns.salarytracker.data.local.AppDatabase.getInstance(applicationContext)
        val watchEmployeeId = settings.viewerEmployeeId ?: settings.salaryEmployeeId
        val beforeCount = database.snapshotDao().countSnapshots()
        val beforeLatest = watchEmployeeId?.let { database.snapshotDao().getLatest(it) }

        return runCatching {
            if (settings.salaryUrl.isNotBlank() || settings.scheduleUrl.isNotBlank()) {
                SheetsRepository(applicationContext).syncAll(
                    settings.salaryUrl,
                    settings.scheduleUrl,
                    settings.salaryEmployeeId,
                    settings.scheduleEmployeeId,
                )
            }
            if (settings.appsScriptUrl.isNotBlank()) {
                runCatching {
                    CloudHistoryRepository(applicationContext)
                        .downloadAll(settings.appsScriptUrl, settings.appsScriptToken)
                }
            }
            val added = (database.snapshotDao().countSnapshots() - beforeCount).coerceAtLeast(0)
            val afterLatest = watchEmployeeId?.let { database.snapshotDao().getLatest(it) }
            val salaryChanged = beforeLatest != null && afterLatest != null &&
                (beforeLatest.currentSalary != afterLatest.currentSalary || beforeLatest.date != afterLatest.date)

            if (added > 0 || salaryChanged) {
                val store = NotificationStore.get(applicationContext)
                val text = buildString {
                    if (added > 0) append("Новых записей в истории: $added")
                    if (afterLatest != null) {
                        if (isNotEmpty()) append(". ")
                        append("Текущая ЗП: ${NotificationMoney.rub(afterLatest.currentSalary)} (${afterLatest.date})")
                        if (beforeLatest != null && afterLatest.currentSalary != beforeLatest.currentSalary) {
                            val delta = afterLatest.currentSalary - beforeLatest.currentSalary
                            append(", изменение ${NotificationMoney.signedRub(delta)}")
                        }
                    }
                }
                store.add(
                    type = if (salaryChanged) NotificationType.Salary else NotificationType.Sync,
                    title = if (salaryChanged) "Зарплата изменилась" else "Новые данные в таблице",
                    body = text,
                )
                if (settings.notifyNewData) {
                    UpdateNotifications.showEvent(
                        applicationContext,
                        "DNS | Зарплата — новые данные",
                        text,
                    )
                }
            }
            Result.success()
        }.getOrElse {
            NotificationStore.get(applicationContext).add(
                type = NotificationType.Error,
                title = "Ошибка фонового обновления",
                body = "Не удалось получить данные из таблицы. Повторю при следующей проверке.",
            )
            Result.retry()
        }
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
