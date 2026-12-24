package com.dns.salarytracker

import com.dns.salarytracker.data.model.BonusBreakdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BonusBreakdownTest {
    @Test
    fun `считает дельту категории и учитывает обнулившуюся премию`() {
        val current = """{"премия за план": 4500, "новая премия": 1200}"""
        val previous = """{"премия за план": 3000, "отмененная премия": 800}"""

        val entries = BonusBreakdown.compare(current, previous, hasPreviousSnapshot = true)
        val byLabel = entries.associateBy { it.label }

        assertEquals(4500L, byLabel.getValue("Премия за план").value)
        assertEquals(1500L, byLabel.getValue("Премия за план").delta)
        assertEquals(1200L, byLabel.getValue("Новая премия").delta)
        assertEquals(0L, byLabel.getValue("Отмененная премия").value)
        assertEquals(-800L, byLabel.getValue("Отмененная премия").delta)
    }

    @Test
    fun `без предыдущего снимка не выдумывает дельту`() {
        val entries = BonusBreakdown.compare("""{"бонус": 500}""", null, hasPreviousSnapshot = false)
        assertEquals(1, entries.size)
        assertEquals(500L, entries.single().value)
        assertNull(entries.single().delta)
    }
}
