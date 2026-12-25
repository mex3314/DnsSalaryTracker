package com.dns.salarytracker.data.notifications

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class NotificationType(val key: String) {
    Salary("salary"),
    Sync("sync"),
    Update("update"),
    Error("error");

    companion object {
        fun fromKey(key: String): NotificationType =
            entries.firstOrNull { it.key == key } ?: Sync
    }
}

data class NotificationEvent(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val timeMillis: Long,
    val read: Boolean = false,
)

/** Чистая логика списка событий: лимит, дедупликация и прочтение (без Android API — покрывается JVM-тестами). */
object NotificationEventList {
    const val MAX_EVENTS: Int = 100
    const val DEDUP_WINDOW_MS: Long = 2 * 60 * 1000L
    const val UPDATE_DEDUP_WINDOW_MS: Long = 12 * 60 * 60 * 1000L

    fun add(
        current: List<NotificationEvent>,
        event: NotificationEvent,
        dedupWindowMs: Long = DEDUP_WINDOW_MS,
    ): List<NotificationEvent> {
        val filtered = current.filter { it.id != event.id }
        val duplicate = filtered.any { existing ->
            existing.type == event.type &&
                existing.title == event.title &&
                existing.body == event.body &&
                kotlin.math.abs(event.timeMillis - existing.timeMillis) <= dedupWindowMs
        }
        if (duplicate) return current
        return (listOf(event) + filtered).take(MAX_EVENTS)
    }

    fun markAllRead(current: List<NotificationEvent>): List<NotificationEvent> =
        current.map { if (it.read) it else it.copy(read = true) }

    fun unreadCount(current: List<NotificationEvent>): Int = current.count { !it.read }
}

internal object NotificationMoney {
    private val format = DecimalFormat("#,##0", DecimalFormatSymbols(Locale("ru", "RU")).apply {
        groupingSeparator = '\u00A0'
    })

    fun rub(value: Long): String = "${format.format(value)} ₽"

    fun signedRub(value: Long): String = when {
        value > 0 -> "+${rub(value)}"
        value < 0 -> "−${rub(-value)}"
        else -> "0 ₽"
    }
}
