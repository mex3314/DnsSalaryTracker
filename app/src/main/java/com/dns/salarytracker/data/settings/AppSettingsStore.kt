package com.dns.salarytracker.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dns_settings")

internal fun cleanSheetUrl(raw: String): String {
    val value = raw.trim()
    val secondScheme = value.indexOf("https://", startIndex = 8)
    return if (secondScheme > 0) value.substring(secondScheme) else value
}

data class AppSettings(
    val salaryUrl: String = "",
    val salaryEmployeeId: Long? = null,
    val scheduleUrl: String = "",
    val scheduleEmployeeId: Long? = null,
    val viewerEmployeeId: Long? = null,
    val themeMode: String = "SYSTEM",
    val accentId: String = "orange",
    val offlineCachedData: Boolean = true,
    val backgroundRefresh: Boolean = true,
    val refreshIntervalHours: Int = 12,
    val notifyNewData: Boolean = true,
    /** Пустые по умолчанию: в сборке нет ни ссылок Apps Script, ни токенов. */
    val appsScriptUrl: String = "",
    val appsScriptToken: String = "",
)

class AppSettingsStore(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            salaryUrl = cleanSheetUrl(prefs[Keys.SALARY_URL].orEmpty()),
            salaryEmployeeId = prefs[Keys.SALARY_EMPLOYEE_ID],
            scheduleUrl = prefs[Keys.SCHEDULE_URL].orEmpty(),
            scheduleEmployeeId = prefs[Keys.SCHEDULE_EMPLOYEE_ID],
            viewerEmployeeId = prefs[Keys.VIEWER_EMPLOYEE_ID],
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            accentId = prefs[Keys.ACCENT_ID] ?: "orange",
            offlineCachedData = prefs[Keys.OFFLINE_CACHED_DATA] ?: true,
            backgroundRefresh = prefs[Keys.BACKGROUND_REFRESH] ?: true,
            refreshIntervalHours = prefs[Keys.REFRESH_INTERVAL_HOURS] ?: 12,
            notifyNewData = prefs[Keys.NOTIFY_NEW_DATA] ?: true,
            appsScriptUrl = prefs[Keys.APPS_SCRIPT_URL].orEmpty(),
            appsScriptToken = prefs[Keys.APPS_SCRIPT_TOKEN].orEmpty(),
        )
    }

    private object Keys {
        val SALARY_URL = stringPreferencesKey("salary_url")
        val SALARY_EMPLOYEE_ID = longPreferencesKey("salary_employee_id")
        val SCHEDULE_URL = stringPreferencesKey("schedule_url")
        val SCHEDULE_EMPLOYEE_ID = longPreferencesKey("schedule_employee_id")
        val VIEWER_EMPLOYEE_ID = longPreferencesKey("viewer_employee_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_ID = stringPreferencesKey("accent_id")
        val OFFLINE_CACHED_DATA = booleanPreferencesKey("offline_cached_data")
        val BACKGROUND_REFRESH = booleanPreferencesKey("background_refresh")
        val REFRESH_INTERVAL_HOURS = intPreferencesKey("refresh_interval_hours")
        val NOTIFY_NEW_DATA = booleanPreferencesKey("notify_new_data")
        val APPS_SCRIPT_URL = stringPreferencesKey("apps_script_url")
        val APPS_SCRIPT_TOKEN = stringPreferencesKey("apps_script_token")
    }

    suspend fun read(): AppSettings = settingsFlow.first()

    suspend fun saveSalaryBinding(url: String, employeeId: Long?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SALARY_URL] = cleanSheetUrl(url)
            if (employeeId != null) prefs[Keys.SALARY_EMPLOYEE_ID] = employeeId
            else prefs.remove(Keys.SALARY_EMPLOYEE_ID)
        }
    }

    suspend fun saveScheduleBinding(url: String, employeeId: Long?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SCHEDULE_URL] = url.trim()
            if (employeeId != null) prefs[Keys.SCHEDULE_EMPLOYEE_ID] = employeeId
            else prefs.remove(Keys.SCHEDULE_EMPLOYEE_ID)
        }
    }

    suspend fun saveViewerEmployeeId(employeeId: Long?) {
        context.dataStore.edit { prefs ->
            if (employeeId != null) prefs[Keys.VIEWER_EMPLOYEE_ID] = employeeId
            else prefs.remove(Keys.VIEWER_EMPLOYEE_ID)
        }
    }

    suspend fun saveAppearance(themeMode: String, accentId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode
            prefs[Keys.ACCENT_ID] = accentId
        }
    }

    suspend fun saveSyncPreferences(
        offlineCachedData: Boolean,
        backgroundRefresh: Boolean,
        refreshIntervalHours: Int,
        notifyNewData: Boolean,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.OFFLINE_CACHED_DATA] = offlineCachedData
            prefs[Keys.BACKGROUND_REFRESH] = backgroundRefresh
            prefs[Keys.REFRESH_INTERVAL_HOURS] = refreshIntervalHours
            prefs[Keys.NOTIFY_NEW_DATA] = notifyNewData
        }
    }

    suspend fun saveAppsScript(url: String, token: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APPS_SCRIPT_URL] = url.trim()
            prefs[Keys.APPS_SCRIPT_TOKEN] = token.trim()
        }
    }
}
