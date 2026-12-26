package com.dns.salarytracker.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.model.GrowthCalculator
import com.dns.salarytracker.data.model.SnapshotChange
import com.dns.salarytracker.data.model.SalaryTimeline
import com.dns.salarytracker.data.notifications.NotificationStore
import com.dns.salarytracker.data.notifications.NotificationType
import com.dns.salarytracker.data.repository.CloudHistoryRepository
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.worker.UpdateNotifications
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.ui.components.SalaryOverview
import com.dns.salarytracker.ui.components.formatMoney
import com.dns.salarytracker.ui.components.formatSignedMoney
import com.dns.salarytracker.ui.components.softShadow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val homeShortDate = DateTimeFormatter.ofPattern("dd.MM")

@Composable
fun HomeScreen(
    selectedEmployeeId: Long?,
    selectedStoreId: Long?,
    onOpenLatestSnapshot: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getInstance(context) }
    val settingsStore = remember { AppSettingsStore(appContext) }
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val employees by db.catalogDao().observeEmployees()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val snapshots by remember(selectedEmployeeId) {
        if (selectedEmployeeId != null) db.snapshotDao().observeSnapshots(selectedEmployeeId)
        else emptyFlow()
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val selectedEmployee = employees.firstOrNull { it.id == selectedEmployeeId }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshStatus by remember { mutableStateOf("") }
    var connectivityTick by remember { mutableIntStateOf(0) }
    val online = remember(connectivityTick) { isOnline(context) }
    val allowCachedData = settings?.offlineCachedData != false || online

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selectedEmployee != null) {
            Card(
                modifier = Modifier.fillMaxWidth().softShadow(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        selectedEmployee.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        com.dns.salarytracker.data.model.EmployeeRole.subtitle(selectedEmployee.position)
                            ?: "Сотрудник сохранён на главной",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (selectedEmployee.position.isNotBlank()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            val salaryUrl = settings?.salaryUrl.orEmpty()
            Button(
                onClick = {
                    if (isRefreshing) return@Button
                    scope.launch {
                        isRefreshing = true
                        refreshStatus = ""
                        val notifyStore = NotificationStore.get(appContext)
                        val beforeCount = db.snapshotDao().countSnapshots()
                        runCatching {
                            kotlinx.coroutines.withContext(
                                kotlinx.coroutines.Dispatchers.IO,
                            ) {
                                val scriptUrl = settings?.appsScriptUrl.orEmpty()
                                var cloudOk = false
                                var cloudErr: String? = null
                                if (scriptUrl.isNotBlank()) {
                                    // Облачный архив — эталон зафиксированных дней: подтягиваем его первым.
                                    val r = runCatching {
                                        CloudHistoryRepository(appContext).downloadAll(
                                            scriptUrl,
                                            settings?.appsScriptToken.orEmpty(),
                                        )
                                    }
                                    cloudOk = r.isSuccess
                                    cloudErr = r.exceptionOrNull()?.message
                                }
                                var addedLive = 0
                                var liveErr: String? = null
                                if (salaryUrl.isNotBlank() || scriptUrl.isNotBlank()) {
                                    val r2 = runCatching {
                                        SheetsRepository(appContext).syncSalaryOnly(
                                            salaryUrl,
                                            settings?.salaryEmployeeId ?: selectedEmployee.id,
                                        )
                                    }
                                    r2.onSuccess { addedLive = it }.onFailure { liveErr = it.message }
                                }
                                if (!cloudOk && addedLive == 0 && liveErr != null) {
                                    throw IllegalStateException(liveErr ?: cloudErr ?: "ошибка сети")
                                }
                                addedLive to (cloudOk || addedLive > 0)
                            }
                        }.onSuccess { (count, ok) ->
                            val totalCount = db.snapshotDao().countSnapshots()
                            val addedCount = (totalCount - beforeCount).coerceAtLeast(0)
                            val afterLatest = db.snapshotDao().getLatest(selectedEmployee.id)
                            val yesterdayDate = LocalDate.now().minusDays(1)
                            val yesterday = db.snapshotDao().getByDate(
                                selectedEmployee.id,
                                yesterdayDate.toString(),
                            )
                            val beforeYesterday = db.snapshotDao().getByDate(
                                selectedEmployee.id,
                                yesterdayDate.minusDays(1).toString(),
                            )
                            val yesterdayText = if (yesterday != null && beforeYesterday != null) {
                                "прибавка за вчера: ${formatSignedMoney(yesterday.currentSalary - beforeYesterday.currentSalary)}"
                            } else null

                            if (count > 0 || addedCount > 0) {
                                refreshStatus = if (yesterdayText != null) {
                                    "Новые записи сохранены · $yesterdayText"
                                } else {
                                    "Добавлены новые записи. Прошлые дни сохранены без изменений."
                                }
                                val eventBody = buildString {
                                    append("Добавлены новые записи (дополнительно: $addedCount дат).")
                                    if (afterLatest != null) {
                                        append(" Последняя запись ${afterLatest.date}: ${formatMoney(afterLatest.currentSalary)}")
                                    }
                                    if (yesterdayText != null) append(". $yesterdayText.")
                                }
                                notifyStore.add(
                                    type = NotificationType.Salary,
                                    title = "Зарплата обновлена",
                                    body = eventBody,
                                )
                                if (settings?.notifyNewData != false) {
                                    UpdateNotifications.showEvent(appContext, "Зарплата обновлена", eventBody)
                                }
                            } else if (ok && afterLatest != null) {
                                refreshStatus = if (yesterdayText != null) {
                                    "Новой даты в таблице пока нет · $yesterdayText. Прошлые даты сохранены."
                                } else {
                                    "Новой даты в таблице пока нет. Последняя запись ${shortHomeDate(afterLatest.date)}: ${formatMoney(afterLatest.currentSalary)}. Прошлые даты не меняются."
                                }
                                notifyStore.add(
                                    type = NotificationType.Sync,
                                    title = "Проверка зарплаты выполнена",
                                    body = "Последняя запись ${afterLatest.date}: ${formatMoney(afterLatest.currentSalary)}" +
                                        (yesterdayText?.let { ". $it" } ?: "") +
                                        ". Записи прошлых дней зафиксированы и не перезаписываются.",
                                )
                            } else {
                                refreshStatus = "Новые записи не найдены — проверьте ссылку и доступ к таблице"
                                notifyStore.add(
                                    type = NotificationType.Sync,
                                    title = "Зарплата проверена",
                                    body = "Новых записей в таблице не найдено. Проверьте ссылку и доступ.",
                                )
                            }
                        }.onFailure { error ->
                            val msg = error.message ?: "ошибка сети"
                            refreshStatus = "Не удалось обновить: $msg"
                            notifyStore.add(
                                type = NotificationType.Error,
                                title = "Ошибка обновления зарплаты",
                                body = msg,
                            )
                            if (settings?.notifyNewData != false) {
                                UpdateNotifications.showEvent(appContext, "Ошибка обновления зарплаты", msg)
                            }
                        }
                        connectivityTick++
                        isRefreshing = false
                    }
                },
                enabled = !isRefreshing &&
                    (salaryUrl.isNotBlank() || !settings?.appsScriptUrl.isNullOrBlank()),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isRefreshing) "Обновление…" else "Обновить зарплату")
            }

            if (refreshStatus.isNotBlank()) {
                Text(
                    refreshStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            selectedEmployeeId == null -> InfoCard(
                "Сначала выберите сотрудника",
                "Нажмите на кнопку выбора сотрудника в верхней плашке. Выбор сохранится после перезапуска.",
            )
            !allowCachedData -> InfoCard(
                "Нет сети",
                "Показ сохранённых данных без сети отключён в настройках.",
            )
            snapshots.isEmpty() -> InfoCard(
                "Нет данных о зарплате",
                "Добавьте ссылку на Google-таблицу в «Настройках» и нажмите «Сохранить и обновить».",
            )
            else -> {
                val latestSnapshot = snapshots.maxByOrNull { it.date }
                val yesterdayChange = remember(snapshots) {
                    SalaryTimeline.yesterdayChange(snapshots)
                }
                val latestChange = remember(snapshots) {
                    SalaryTimeline.latestChange(snapshots)
                }

                Text(
                    "Последняя запись в таблице: ${latestSnapshot?.date.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HomeDeltaCard(
                        modifier = Modifier.weight(1f),
                        title = "За вчера",
                        change = yesterdayChange,
                        missingText = "Нет записи за вчера",
                    )
                    HomeDeltaCard(
                        modifier = Modifier.weight(1f),
                        title = "Последняя запись",
                        change = latestChange,
                        missingText = "Нет прибавки",
                    )
                }

                GrowthCalculator.calculate(snapshots)?.let { growth ->
                    SalaryOverview(
                        growth = growth,
                        onClick = {
                            latestSnapshot?.let { latest ->
                                onOpenLatestSnapshot?.invoke(latest.date)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeDeltaCard(
    modifier: Modifier,
    title: String,
    change: SnapshotChange?,
    missingText: String,
) {
    Card(
        modifier = modifier.softShadow(radius = 18.dp, elevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val delta = change?.salaryDelta
            if (delta != null && change.previousDate != null) {
                Text(
                    formatSignedMoney(delta),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    color = when {
                        delta > 0L -> Color(0xFF16A34A)
                        delta < 0L -> Color(0xFFDC2626)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = if (change.isExactPreviousDay) {
                        "За день (к позавчерашнему)"
                    } else {
                        "От записи ${shortHomeDate(change.previousDate)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Премия общая: ${formatSignedMoney(change.bonusDelta ?: 0L)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(
                    "—",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (change != null) "Нет прошлой записи для сравнения" else missingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun shortHomeDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(homeShortDate) }.getOrDefault(iso)

@Suppress("DEPRECATION")
private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@Composable
private fun InfoCard(title: String, text: String) {
    Card(
        modifier = Modifier.softShadow(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
