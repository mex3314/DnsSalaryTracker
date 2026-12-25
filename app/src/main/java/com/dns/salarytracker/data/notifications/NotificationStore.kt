package com.dns.salarytracker.data.notifications

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Локальный журнал событий приложения (колокольчик в верхней плашке).
 * Хранится в SharedPreferences отдельно от Room — миграция базы данных не нужна.
 * Работает всегда, даже если системное разрешение на push-уведомления выключено.
 */
class NotificationStore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _events = MutableStateFlow(loadFromDisk())
    val events: StateFlow<List<NotificationEvent>> = _events.asStateFlow()

    fun add(
        type: NotificationType,
        title: String,
        body: String,
        timeMillis: Long = System.currentTimeMillis(),
    ) {
        val event = NotificationEvent(
            id = UUID.randomUUID().toString(),
            type = type.key,
            title = title.trim(),
            body = body.trim(),
            timeMillis = timeMillis,
            read = false,
        )
        synchronized(lock) {
            val window = if (type == NotificationType.Update) {
                NotificationEventList.UPDATE_DEDUP_WINDOW_MS
            } else {
                NotificationEventList.DEDUP_WINDOW_MS
            }
            val next = NotificationEventList.add(_events.value, event, window)
            if (next != _events.value) {
                saveToDisk(next)
                _events.value = next
            }
        }
    }

    fun markAllRead() {
        synchronized(lock) {
            val next = NotificationEventList.markAllRead(_events.value)
            if (next != _events.value) {
                saveToDisk(next)
                _events.value = next
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            if (_events.value.isNotEmpty()) {
                prefs.edit().remove(KEY_EVENTS).apply()
                _events.value = emptyList()
            }
        }
    }

    private fun loadFromDisk(): List<NotificationEvent> {
        val raw = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<NotificationEvent>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    NotificationEvent(
                        id = o.optString("id"),
                        type = o.optString("type", NotificationType.Sync.key),
                        title = o.optString("title"),
                        body = o.optString("body"),
                        timeMillis = o.optLong("timeMillis", 0L),
                        read = o.optBoolean("read", false),
                    ),
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun saveToDisk(list: List<NotificationEvent>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("type", e.type)
                        .put("title", e.title)
                        .put("body", e.body)
                        .put("timeMillis", e.timeMillis)
                        .put("read", e.read),
                )
            }
            prefs.edit().putString(KEY_EVENTS, arr.toString()).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "dns_notification_events"
        private const val KEY_EVENTS = "events"

        @Volatile
        private var instance: NotificationStore? = null

        fun get(context: Context): NotificationStore =
            instance ?: synchronized(this) {
                instance ?: NotificationStore(context.applicationContext).also { instance = it }
            }
    }
}
