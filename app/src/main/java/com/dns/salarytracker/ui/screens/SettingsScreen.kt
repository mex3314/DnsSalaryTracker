package com.dns.salarytracker.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.data.worker.DailySyncWorker
import com.dns.salarytracker.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
            .padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Настройки",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Google Таблицы",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        UrlCard(
            label = "Ссылка на Google-таблицу с зарплатой",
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
            label = "Ссылка на Google-таблицу с графиком",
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
            Text(status, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }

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
        VersionSection()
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "DNS | Зарплата · $versionName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Text(
                text = "Бета",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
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
            SheetsRepository(appContext).syncAll(
                salaryUrl, scheduleUrl, salaryEmployeeId, scheduleEmployeeId,
            )
        }.onSuccess {
            onStatus("Снимок сохранён: зарплата ${it.salarySnapshots}, график ${it.scheduleShifts}.")
        }.onFailure {
            onStatus("Ошибка синхронизации: ${it.message}")
        }
    }
}
