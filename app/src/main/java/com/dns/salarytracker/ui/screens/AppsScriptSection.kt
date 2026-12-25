package com.dns.salarytracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.dns.salarytracker.data.remote.AppsScriptClient
import com.dns.salarytracker.data.repository.CloudHistoryRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.ui.components.softShadow
import kotlinx.coroutines.launch

/** Тестовое подключение Google Apps Script: ссылка и токен пустые, пока пользователь их не вставит. */
@Composable
fun AppsScriptSection() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val store = remember { AppSettingsStore(appContext) }
    val historyRepo = remember { CloudHistoryRepository(appContext) }
    val client = remember { AppsScriptClient() }

    val settings by store.settingsFlow.collectAsState(initial = null)
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var initialized by remember { mutableStateOf(false) }
    var tokenVisible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(settings) {
        val current = settings ?: return@LaunchedEffect
        if (!initialized) {
            url = current.appsScriptUrl
            token = current.appsScriptToken
            initialized = true
        }
    }

    fun runAction(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "Выполняю запрос к Google Apps Script…"
        scope.launch {
            try {
                store.saveAppsScript(url, token)
                status = block()
            } catch (e: Exception) {
                status = "Ошибка: ${e.message ?: "неизвестная ошибка"}"
            } finally {
                busy = false
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().softShadow(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSectionHeader(
                icon = Icons.Outlined.Cloud,
                title = "Облако Apps Script (тест)",
                subtitle = "Точные цифры и история на любом телефоне",
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Ссылка веб‑приложения (/exec)") },
                placeholder = { Text("https://script.google.com/macros/s/…/exec") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Токен доступа (API_TOKEN)") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            imageVector = if (tokenVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (tokenVisible) "Скрыть токен" else "Показать токен",
                        )
                    }
                },
            )

            Button(
                onClick = {
                    if (url.isBlank() || token.isBlank()) {
                        status = "Сначала вставьте ссылку веб‑приложения и токен."
                        return@Button
                    }
                    runAction {
                        val ping = client.ping(url, token)
                        "Подключено! Листов найдено: ${ping.sheets.size}, записей в облачной истории: ${ping.historyCount}."
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                } else {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("Сохранить и проверить связь")
            }

            OutlinedButton(
                onClick = {
                    if (url.isBlank() || token.isBlank()) {
                        status = "Сначала вставьте ссылку и токен."
                        return@OutlinedButton
                    }
                    runAction {
                        val count = historyRepo.uploadAll(url.trim(), token.trim())
                        "Разовый перенос: отправлено записей $count. Дальше архив пополняет автопилот Apps Script."
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Разово перенести мои старые записи в облако")
            }

            OutlinedButton(
                onClick = {
                    if (url.isBlank() || token.isBlank()) {
                        status = "Сначала вставьте ссылку и токен."
                        return@OutlinedButton
                    }
                    runAction {
                        val count = historyRepo.downloadAll(url.trim(), token.trim())
                        "Загружено записей на это устройство: $count. Откройте «Выплаты» и выберите нужный месяц или дату."
                    }
                },
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Загрузить историю из облака")
            }

            if (status.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    ),
                ) {
                    Text(
                        text = status,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                "В сборку ничего не зашито: без ссылки и токена приложение работает по‑старому. " +
                    "Ссылка и токен хранятся только в настройках этого телефона. " +
                    "Облачный архив пополняется автоматически каждые 15 минут — телефон только читает его и подтягивает записи при обновлении. " +
                    "Кнопка переноса нужна один раз для старых дат со старого телефона. " +
                    "История лежит по месяцам во вкладках YYYY-MM в отдельной таблице «DNS Salary History» на вашем Google‑диске.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
