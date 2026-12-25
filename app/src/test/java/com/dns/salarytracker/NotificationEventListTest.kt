package com.dns.salarytracker

import com.dns.salarytracker.data.notifications.NotificationEvent
import com.dns.salarytracker.data.notifications.NotificationEventList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEventListTest {
    private fun event(
        id: String,
        title: String = "Зарплата обновлена",
        body: String = "100 000 ₽",
        time: Long = 1_000_000L,
        read: Boolean = false,
        type: String = "salary",
    ) = NotificationEvent(id = id, type = type, title = title, body = body, timeMillis = time, read = read)

    @Test
    fun addsNewestFirstAndCountsUnread() {
        val list = NotificationEventList.add(emptyList(), event("1", body = "10 000 ₽", time = 1000L))
        val updated = NotificationEventList.add(list, event("2", body = "20 000 ₽", time = 2000L, read = true))
        assertEquals("2", updated.first().id)
        assertEquals(1, NotificationEventList.unreadCount(updated))
    }

    @Test
    fun deduplicatesSameEventInsideWindowButAllowsLater() {
        val first = NotificationEventList.add(emptyList(), event("1", time = 0L))
        val dup = NotificationEventList.add(first, event("2", time = 60_000L))
        assertEquals(1, dup.size)
        assertEquals("1", dup.first().id)

        val later = NotificationEventList.add(first, event("3", time = NotificationEventList.DEDUP_WINDOW_MS + 1000L))
        assertEquals(2, later.size)
    }

    @Test
    fun markAllReadAndLimitAreRespected() {
        var list = emptyList<NotificationEvent>()
        for (i in 0 until 120) {
            list = NotificationEventList.add(list, event("id_$i", body = "body_$i", time = i * 10_000L))
        }
        assertEquals(NotificationEventList.MAX_EVENTS, list.size)
        assertTrue(list.none { it.read })
        val read = NotificationEventList.markAllRead(list)
        assertEquals(0, NotificationEventList.unreadCount(read))
    }
}
