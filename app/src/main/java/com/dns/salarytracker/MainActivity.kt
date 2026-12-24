package com.dns.salarytracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.dns.salarytracker.data.settings.AppSettingsStore
import com.dns.salarytracker.data.worker.DailySyncWorker
import com.dns.salarytracker.ui.MainScreen
import com.dns.salarytracker.ui.theme.DnsSalaryTrackerTheme
import com.dns.salarytracker.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val store = remember { AppSettingsStore(context.applicationContext) }
            val settings by store.settingsFlow.collectAsState(initial = null)
            LaunchedEffect(settings) {
                settings?.let {
                    DailySyncWorker.schedule(
                        context.applicationContext,
                        it.backgroundRefresh,
                        it.refreshIntervalHours,
                    )
                }
            }
            settings?.let { current ->
                DnsSalaryTrackerTheme(
                    themeMode = runCatching { ThemeMode.valueOf(current.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM),
                    accentId = current.accentId,
                ) {
                    MainScreen()
                }
            }
        }
    }
}
