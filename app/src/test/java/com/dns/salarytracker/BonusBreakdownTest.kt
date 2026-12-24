package com.dns.salarytracker

import com.dns.salarytracker.data.model.BonusBreakdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BonusBreakdownTest {
    @Test
    fun `считает дельту категории и учитывает обнулившуюся премию`() {
        val current = """{"премия за продажи личная": 4500, "премия за услуги": 1200}"""
        val previous = """{"премия за продажи личная": 3000, "премия за набор": 800}"""

        val entries = BonusBreakdown.compare(current, previous, hasPreviousSnapshot = true)
        val byLabel = entries.associateBy { it.label }

        assertEquals(4500L, byLabel.getValue("Премия за продажи личная").value)
        assertEquals(1500L, byLabel.getValue("Премия за продажи личная").delta)
        assertEquals(1200L, byLabel.getValue("Премия за услуги").delta)
        assertEquals(0L, byLabel.getValue("Премия за набор").value)
        assertEquals(-800L, byLabel.getValue("Премия за набор").delta)
    }

    @Test
    fun `старые записи переноса в 1С и статистики отсекаются даже из БД`() {
        val legacy = """
            {
              "премия за продажи личная": 23446,
              "премия для переноса в 1с": 35654,
              "доля продаж товаров": 0,
              "статистика кол-во проданного товара": 539,
              "кол-во разгрузок": 4
            }
        """.trimIndent()
        val parsed = BonusBreakdown.parse(legacy)
        assertEquals(mapOf("премия за продажи личная" to 23446L), parsed)
        assertFalse(BonusBreakdown.isRealBonusKey("Премия для переноса в 1С"))
    }

    @Test
    fun `без предыдущего снимка не выдумывает дельту`() {
        val entries = BonusBreakdown.compare("""{"премия за набор": 500}""", null, hasPreviousSnapshot = false)
        assertEquals(1, entries.size)
        assertEquals(500L, entries.single().value)
        assertNull(entries.single().delta)
    }
}
