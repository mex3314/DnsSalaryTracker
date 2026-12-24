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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.model.GrowthCalculator
import com.dns.salarytracker.data.repository.SheetsRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.ui.components.SalaryOverview
import com.dns.salarytracker.ui.components.softShadow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(selectedEmployeeId: Long?, selectedStoreId: Long?) {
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
                modifier = Modifier.softShadow(),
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
                        "Сотрудник сохранён на главной",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        runCatching {
                            SheetsRepository(appContext).syncSalaryOnly(
                                salaryUrl,
                                settings?.salaryEmployeeId,
                            )
                        }.onSuccess { count ->
                            refreshStatus = if (count > 0) {
                                "Обновлено · получено записей: $count"
                            } else {
                                "Новый снимок не создан — проверьте ссылку и доступ к таблице"
                            }
                        }.onFailure { error ->
                            refreshStatus = "Не удалось обновить: ${error.message ?: "ошибка сети"}"
                        }
                        connectivityTick++
                        isRefreshing = false
                    }
                },
                enabled = !isRefreshing && salaryUrl.isNotBlank(),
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
                snapshots.lastOrNull()?.let {
                    Text(
                        "Последний снимок в таблице: ${it.date}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GrowthCalculator.calculate(snapshots)?.let { SalaryOverview(it) }
            }
        }
    }
}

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
