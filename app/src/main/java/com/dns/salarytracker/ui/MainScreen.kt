package com.dns.salarytracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.data.notifications.NotificationEventList
import com.dns.salarytracker.data.notifications.NotificationStore
import com.dns.salarytracker.data.notifications.NotificationType
import com.dns.salarytracker.data.repository.CloudHistoryRepository
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.data.update.AppUpdateCheck
import com.dns.salarytracker.data.update.AppUpdateInfo
import com.dns.salarytracker.data.update.AppUpdateManager
import com.dns.salarytracker.ui.components.AnimatedBackground
import com.dns.salarytracker.ui.components.GlassNavItem
import com.dns.salarytracker.ui.components.GlassNavigationBar
import com.dns.salarytracker.ui.components.NotificationsDialog
import com.dns.salarytracker.ui.components.SelectionDialog
import com.dns.salarytracker.ui.components.TopPill
import com.dns.salarytracker.ui.navigation.DnsDestination
import com.dns.salarytracker.ui.navigation.DnsDestinations
import com.dns.salarytracker.ui.screens.HomeScreen
import com.dns.salarytracker.ui.screens.PayoutsScreen
import com.dns.salarytracker.ui.screens.ScheduleScreen
import com.dns.salarytracker.ui.screens.SettingsScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getInstance(context) }
    val settingsStore = remember { AppSettingsStore(appContext) }
    val updateManager = remember { AppUpdateManager(appContext) }
    val notificationStore = remember { NotificationStore.get(appContext) }
    val notificationEvents by notificationStore.events.collectAsStateWithLifecycle()
    val unreadCount = NotificationEventList.unreadCount(notificationEvents)
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var cloudPullDone by remember { mutableStateOf(false) }
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val employees by database.catalogDao().observeEmployees()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val stores by database.catalogDao().observeStores()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var currentRoute by rememberSaveable { mutableStateOf(DnsDestination.Home.route) }
    var payoutFocusDate by rememberSaveable { mutableStateOf<String?>(null) }
    val currentDestination = DnsDestinations.firstOrNull { it.route == currentRoute } ?: DnsDestination.Home
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val hazeState = remember { HazeState() }

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var selectedEmployeeId by remember { mutableStateOf<Long?>(null) }
    var selectedStoreId by remember { mutableStateOf<Long?>(null) }
    var viewerRestored by remember { mutableStateOf(false) }

    var updateDialogOpen by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateStatus by remember { mutableStateOf("") }
    var updateBusy by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(settings, employees) {
        val currentSettings = settings ?: return@LaunchedEffect
        if (viewerRestored) return@LaunchedEffect
        val savedId = currentSettings.viewerEmployeeId
        if (savedId == null) {
            viewerRestored = true
        } else {
            val employee = employees.firstOrNull { it.id == savedId }
            if (employee != null) {
                selectedEmployeeId = employee.id
                selectedStoreId = employee.storeId
                viewerRestored = true
            } else if (employees.isNotEmpty()) {
                viewerRestored = true
            }
        }
    }

    fun openDownloadedInstaller() {
        val file = downloadedFile ?: return
        runCatching {
            if (updateManager.canRequestPackageInstalls()) {
                updateManager.launchInstaller(file)
            } else {
                updateManager.openInstallPermissionSettings()
                updateStatus = "Разрешите установку из этого источника, затем вернитесь и нажмите «Установить»."
            }
        }.onFailure {
            updateStatus = "Не удалось открыть установщик: ${it.message}"
        }
    }

    fun startDownload() {
        val info = updateInfo ?: return
        if (updateBusy) return
        scope.launch {
            updateBusy = true
            updateStatus = "Скачивание APK…"
            downloadProgress = 0
            runCatching {
                updateManager.downloadUpdate(info) { progress -> downloadProgress = progress }
            }.onSuccess { file ->
                downloadedFile = file
                updateStatus = "APK загружен. Запускаю установщик…"
                openDownloadedInstaller()
            }.onFailure { error ->
                updateStatus = "Ошибка скачивания: ${error.message ?: "неизвестная ошибка"}"
            }
            updateBusy = false
        }
    }

    suspend fun performManualUpdateCheck(): AppUpdateCheck {
        if (updateBusy) {
            updateDialogOpen = true
            return AppUpdateCheck(updateInfo, updateStatus, retryable = true)
        }
        updateBusy = true
        updateDialogOpen = true
        updateStatus = "Проверяю GitHub Releases…"
        return try {
            val result = updateManager.checkForUpdate()
            updateInfo = result.update
            downloadProgress = 0
            if (result.update != null) {
                downloadedFile = null
                updateStatus = ""
            } else {
                updateStatus = result.message
            }
            result
        } finally {
            updateBusy = false
        }
    }

    fun checkForUpdates() {
        scope.launch { performManualUpdateCheck() }
    }

    LaunchedEffect(Unit) {
        // Фоновая проверка не занимает updateBusy, поэтому ручная кнопка всегда отвечает сразу.
        for (attempt in 0 until 3) {
            if (!updateManager.isNetworkAvailable()) {
                kotlinx.coroutines.delay(3000)
                continue
            }
            val result = updateManager.checkForUpdate()
            if (result.update != null) {
                updateInfo = result.update
                downloadProgress = 0
                downloadedFile = null
                updateStatus = ""
                updateDialogOpen = true
                notificationStore.add(
                    type = NotificationType.Update,
                    title = "Доступно обновление приложения",
                    body = "Версия ${result.update.title} (${result.update.tagName}) готова к установке. Нажмите на событие, чтобы открыть обновление.",
                )
                break
            }
            if (!result.retryable) break
            kotlinx.coroutines.delay(3000)
        }
    }

    // Когда вставлена ссылка Apps Script — телефон читает облачный архив автопилота при входе.
    LaunchedEffect(settings?.appsScriptUrl, settings?.appsScriptToken) {
        val s = settings ?: return@LaunchedEffect
        if (cloudPullDone) return@LaunchedEffect
        if (s.appsScriptUrl.isBlank() || s.appsScriptToken.isBlank()) return@LaunchedEffect
        if (!updateManager.isNetworkAvailable()) return@LaunchedEffect
        cloudPullDone = true
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val beforeCount = database.snapshotDao().countSnapshots()
                CloudHistoryRepository(appContext).downloadAll(s.appsScriptUrl, s.appsScriptToken)
                val added = (database.snapshotDao().countSnapshots() - beforeCount).coerceAtLeast(0)
                if (added > 0) {
                    notificationStore.add(
                        type = NotificationType.Sync,
                        title = "Облачная история обновлена",
                        body = "Из архива загружено новых записей на этот телефон: $added. Откройте «Выплаты», чтобы посмотреть.",
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(dark = isDark)
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    AnimatedContent(
                        targetState = currentDestination == DnsDestination.Settings,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(360, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(animationSpec = tween(260, easing = LinearOutSlowInEasing)) using
                                SizeTransform(clip = false)
                        },
                        label = "topBarTransition",
                    ) { isSettings ->
                        if (!isSettings) {
                            TopPill(
                                hasNewChanges = unreadCount > 0,
                                onNotificationsClick = { showNotifications = true },
                                onSelectEmployeeClick = { showPicker = true },
                                updateAvailable = updateInfo != null,
                                onUpdateClick = {
                                    if (updateInfo != null && !updateBusy) updateDialogOpen = true
                                    else checkForUpdates()
                                },
                            )
                        } else {
                            // На «Настройках» только свой заголовок — без плашки «DNS | Зарплата».
                            Spacer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding(),
                            )
                        }
                    }
                },
            ) { padding ->
                Box(modifier = Modifier.padding(padding)) {
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            val fromIndex = DnsDestinations.indexOfFirst { it.route == initialState.route }
                            val toIndex = DnsDestinations.indexOfFirst { it.route == targetState.route }
                            val forward = toIndex >= fromIndex
                            val enter = fadeIn(
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                            ) + slideInHorizontally(
                                animationSpec = tween(440, easing = FastOutSlowInEasing),
                                initialOffsetX = { width -> if (forward) width / 9 else -width / 9 },
                            )
                            val exit = fadeOut(
                                animationSpec = tween(300, easing = LinearOutSlowInEasing),
                            ) + slideOutHorizontally(
                                animationSpec = tween(400, easing = FastOutSlowInEasing),
                                targetOffsetX = { width -> if (forward) -width / 12 else width / 12 },
                            )
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                        label = "tabTransition",
                    ) { destination ->
                        when (destination) {
                            DnsDestination.Home -> HomeScreen(
                                selectedEmployeeId = selectedEmployeeId,
                                selectedStoreId = selectedStoreId,
                                onOpenLatestSnapshot = { date ->
                                    payoutFocusDate = date
                                    currentRoute = DnsDestination.Payouts.route
                                },
                            )
                            DnsDestination.Schedule -> ScheduleScreen(selectedEmployeeId)
                            DnsDestination.Payouts -> PayoutsScreen(
                                selectedEmployeeId = selectedEmployeeId,
                                requestedDate = payoutFocusDate,
                            )
                            DnsDestination.Settings -> SettingsScreen()
                        }
                    }
                }
            }
        }

        GlassNavigationBar(
            items = DnsDestinations.map { destination ->
                GlassNavItem(
                    id = destination.route,
                    label = destination.label,
                    iconRes = destination.iconRes,
                )
            },
            selectedId = currentRoute,
            onItemSelected = {
                payoutFocusDate = null
                currentRoute = it.id
            },
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        )
    }

    if (showPicker) {
        SelectionDialog(
            stores = stores,
            employees = employees,
            initialStoreId = selectedStoreId,
            initialEmployeeId = selectedEmployeeId,
            onConfirm = { storeId, employeeId ->
                selectedStoreId = storeId
                selectedEmployeeId = employeeId
                showPicker = false
                scope.launch { settingsStore.saveViewerEmployeeId(employeeId) }
            },
            onDismiss = { showPicker = false },
        )
    }

    if (showNotifications) {
        NotificationsDialog(
            events = notificationEvents,
            onClose = {
                showNotifications = false
                notificationStore.markAllRead()
            },
            onClear = { notificationStore.clear() },
            onUpdateClick = {
                showNotifications = false
                notificationStore.markAllRead()
                if (updateInfo != null && !updateBusy) updateDialogOpen = true
                else checkForUpdates()
            },
        )
    }

    if (updateDialogOpen) {
        AlertDialog(
            onDismissRequest = { if (!updateBusy) updateDialogOpen = false },
            title = {
                Text(if (updateInfo != null) "Доступно обновление" else "Обновление приложения")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (updateBusy && updateInfo == null) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                    updateInfo?.let { info ->
                        Text(
                            "Версия: ${info.title} (${info.tagName})",
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (info.notes.isNotBlank()) {
                            Text(
                                info.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (downloadProgress > 0 && updateBusy) {
                        LinearProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("$downloadProgress%")
                    }
                    if (updateStatus.isNotBlank()) {
                        Text(
                            updateStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
            confirmButton = {
                if (updateInfo != null) {
                    Button(
                        enabled = !updateBusy,
                        onClick = {
                            if (downloadedFile != null) openDownloadedInstaller()
                            else startDownload()
                        },
                    ) {
                        Text(if (downloadedFile != null) "Установить" else "Скачать и установить")
                    }
                } else {
                    TextButton(onClick = { updateDialogOpen = false }) { Text("Закрыть") }
                }
            },
            dismissButton = {
                if (updateInfo != null) {
                    TextButton(
                        enabled = !updateBusy,
                        onClick = { updateDialogOpen = false },
                    ) { Text("Позже") }
                }
            },
        )
    }
}
