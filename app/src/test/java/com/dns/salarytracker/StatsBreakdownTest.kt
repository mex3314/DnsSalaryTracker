package com.dns.salarytracker

import com.dns.salarytracker.data.model.StatsBreakdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsBreakdownTest {
    @Test
    fun `считает дельту статистики с прошлым днем точно без погрешности double`() {
        val current = """[{"label":"Кол-во проданного товара","value":"539"},{"label":"Объем Выданного товара","value":"1,10"}]"""
        val previous = """[{"label":"Кол-во проданного товара","value":"500"},{"label":"Объём Выданного товара","value":"1,05"}]"""

        val res = StatsBreakdown.compare(current, previous, hasPreviousSnapshot = true)
        assertEquals("+39", res[0].deltaText)
        assertEquals(1, res[0].deltaSign)
        assertEquals("+0,05", res[1].deltaText)
        assertEquals(1, res[1].deltaSign)
        assertEquals("1,10", res[1].value)
    }

    @Test
    fun `без прошлого снимка дельта статистики не выдумывается`() {
        val res = StatsBreakdown.compare("""[{"label":"Кол-во","value":"12"}]""", null, hasPreviousSnapshot = false)
        assertNull(res.single().deltaText)
        assertNull(res.single().deltaSign)
    }

    @Test
    fun `отрицательная дельта форматируется с минусом и без рублей`() {
        val res = StatsBreakdown.compare(
            """[{"label":"Кол-во разгрузок","value":"2"}]""",
            """[{"label":"Кол-во разгрузок","value":"7"}]""",
            hasPreviousSnapshot = true,
        )
        assertEquals("−5", res.single().deltaText)
        assertEquals(-1, res.single().deltaSign)
    }
}
