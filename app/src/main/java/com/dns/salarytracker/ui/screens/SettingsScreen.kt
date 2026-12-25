package com.dns.salarytracker.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dns.salarytracker.R
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.data.worker.DailySyncWorker
import com.dns.salarytracker.ui.components.softShadow
import com.dns.salarytracker.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val store = remember { AppSettingsStore(appContext) }
    val settings by store.settingsFlow.collectAsState(initial = null)
    var salaryUrl by remember { mutableStateOf<String?>(null) }
    var scheduleUrl by remember { mutableStateOf<String?>(null) }
    var salaryEmployeeId by remember { mutableStateOf<Long?>(null) }
    var scheduleEmployeeId by remember { mutableStateOf<Long?>(null) }
    var status by remember { mutableStateOf("") }
    var fieldsInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        val current = settings ?: return@LaunchedEffect
        if (!fieldsInitialized) {
            salaryUrl = current.salaryUrl
            scheduleUrl = current.scheduleUrl
            salaryEmployeeId = current.salaryEmployeeId
            scheduleEmployeeId = current.scheduleEmployeeId
            fieldsInitialized = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Только заголовок «Настройки» — общей плашки «DNS | Зарплата» здесь больше нет.
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Настройки",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Таблицы, оформление, обновления и уведомления",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth().softShadow(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsSectionHeader(
                    icon = Icons.Outlined.TableChart,
                    title = "Google Таблицы",
                    subtitle = "Ссылки на источники зарплаты и графика",
                )
            }
        }

        UrlCard(
            label = "Таблица с зарплатой",
            value = salaryUrl ?: "",
            onValueChange = { salaryUrl = it },
            onSave = {
                saveAndSync(
                    appContext, store, scope, salaryUrl.orEmpty(), scheduleUrl.orEmpty(),
                    salaryEmployeeId, scheduleEmployeeId,
                ) { status = it }
            },
        )
        UrlCard(
            label = "Таблица с графиком",
            value = scheduleUrl ?: "",
            onValueChange = { scheduleUrl = it },
            onSave = {
                saveAndSync(
                    appContext, store, scope, salaryUrl.orEmpty(), scheduleUrl.orEmpty(),
                    salaryEmployeeId, scheduleEmployeeId,
                ) { status = it }
            },
        )
        if (status.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                ),
            ) {
                Text(
                    status,
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        AppsScriptSection()

        settings?.let { current ->
            AppearanceSection(
                themeMode = current.themeMode,
                accentId = current.accentId,
                onThemeSelected = { mode ->
                    scope.launch { store.saveAppearance(mode.name, current.accentId) }
                },
                onAccentSelected = { id ->
                    scope.launch { store.saveAppearance(current.themeMode, id) }
                },
            )
            SyncSettingsSection(
                offlineCachedData = current.offlineCachedData,
                backgroundRefresh = current.backgroundRefresh,
                refreshIntervalHours = current.refreshIntervalHours,
                notifyNewData = current.notifyNewData,
                onOfflineChanged = { enabled ->
                    scope.launch {
                        store.saveSyncPreferences(
                            enabled, current.backgroundRefresh,
                            current.refreshIntervalHours, current.notifyNewData,
                        )
                    }
                },
                onBackgroundChanged = { enabled ->
                    scope.launch {
                        store.saveSyncPreferences(
                            current.offlineCachedData, enabled,
                            current.refreshIntervalHours, current.notifyNewData,
                        )
                        DailySyncWorker.schedule(appContext, enabled, current.refreshIntervalHours)
                    }
                },
                onIntervalChanged = { hours ->
                    scope.launch {
                        store.saveSyncPreferences(
                            current.offlineCachedData, current.backgroundRefresh,
                            hours, current.notifyNewData,
                        )
                        DailySyncWorker.schedule(appContext, current.backgroundRefresh, hours)
                    }
                },
                onNotifyChanged = { enabled ->
                    if (enabled && Build.VERSION.SDK_INT >= 33) {
                        (context as? Activity)?.requestPermissions(
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            1001,
                        )
                    }
                    scope.launch {
                        store.saveSyncPreferences(
                            current.offlineCachedData, current.backgroundRefresh,
                            current.refreshIntervalHours, enabled,
                        )
                    }
                },
            )
        }

        DeveloperSection()
        VersionSection()
    }
}

@Composable
private fun DeveloperSection() {
    val context = LocalContext.current
    val telegramUrl = "https://t.me/max_sherbina"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .softShadow()
            .clip(RoundedCornerShape(26.dp))
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(telegramUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "Не удалось открыть Telegram", Toast.LENGTH_SHORT).show()
                }
            },
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.telegram_icon),
                    contentDescription = "Telegram",
                    modifier = Modifier.size(40.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Разработчик: Максим Щербина",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Написать в Telegram · @max_sherbina",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Открыть Telegram",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VersionSection() {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "—"
    }
    Text(
        text = "DNS | Зарплата · $versionName",
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

private fun saveAndSync(
    appContext: Context,
    store: AppSettingsStore,
    scope: CoroutineScope,
    salaryUrl: String,
    scheduleUrl: String,
    salaryEmployeeId: Long?,
    scheduleEmployeeId: Long?,
    onStatus: (String) -> Unit,
) {
    scope.launch {
        store.saveSalaryBinding(salaryUrl, salaryEmployeeId)
        store.saveScheduleBinding(scheduleUrl, scheduleEmployeeId)
        onStatus("Синхронизация…")
        runCatching {
            withContext(NonCancellable + Dispatchers.IO) {
                SheetsRepository(appContext).syncAll(
                    salaryUrl, scheduleUrl, salaryEmployeeId, scheduleEmployeeId,
                )
            }
        }.onSuccess {
            onStatus("Записи сохранены: зарплата ${it.salarySnapshots}, график ${it.scheduleShifts}.")
        }.onFailure {
            onStatus("Ошибка синхронизации: ${it.message}")
        }
    }
}
