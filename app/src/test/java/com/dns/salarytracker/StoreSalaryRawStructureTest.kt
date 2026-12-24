package com.dns.salarytracker

import com.dns.salarytracker.data.model.EmployeeRole
import com.dns.salarytracker.data.model.StatsBreakdown
import com.dns.salarytracker.data.remote.StoreSalaryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreSalaryRawStructureTest {

    private fun rawStoreRows(): List<List<String>> {
        val header = MutableList(50) { "" }
        header[0] = "Сотрудник"; header[1] = "Роль"; header[4] = "Оклад"
        header[5] = "Фикс премия за Уровень"; header[6] = "Премия Общая"
        header[7] = "Текущая ЗП"; header[8] = "Прогноз ЗП"
        header[9] = "Премия за продажи Личная"; header[10] = "Премия за Выдачу Личная"
        header[14] = "Премия за Разгрузку"; header[23] = "Доля Продаж товаров"
        header[17] = "?2"
        header[24] = "Кол-во проданного товара"; header[25] = "Объем Выданного товара"
        header[38] = "Премия для переноса в 1С"
        header[43] = "Премия за продажу" // правая детальная таблица — не в общих премиях

        val groupRow = MutableList(50) { "" }
        groupRow[0] = "23.12.2026 23:59:59"; groupRow[24] = "Статистика"

        fun row(name: String, role: String, oklad: String, current: String, sale: String): List<String> {
            val r = MutableList(50) { "" }
            r[0] = name; r[1] = role; r[4] = oklad; r[5] = "3000"; r[6] = "4000"
            r[7] = current; r[8] = "78000"; r[9] = sale; r[10] = "2500"; r[14] = "600"
            r[23] = "0%"; r[24] = "539"; r[25] = "1,10"; r[38] = "35654"
            return r
        }

        return listOf(
            listOf("Тестовый магазин", "Классика") + List(38) { "" },
            groupRow,
            header,
            row("Иванов Иван Иванович", "УСМ", "12 192", "55 456", "23 446"),
            row("Петров Пётр Петрович", "СВМ", "10 867", "69 125", "8 722"),
            List(50) { "" }, // пустая строка не должна обрывать блок, если разделитель позже
            row("Сидоров Сидор Сидорович", "СВМ", "10 000", "50 000", "5 000"),
            listOf("▼▼▼ Премия ниже попадает в общую ▼▼▼", "▼"),
            row("Автокасса", "ТСО/КСО", "0", "0", "17 000"),
        )
    }

    @Test
    fun `разделяет роли, денежные премии и неденежную статистику`() {
        val parsed = StoreSalaryParser.parse(rawStoreRows())
        assertEquals(3, parsed.size)
        assertEquals(listOf("УСМ", "СВМ", "СВМ"), parsed.map { it.role })

        val first = parsed.first()
        assertEquals("2026-12-23", first.date)
        assertEquals(55456L, first.currentSalary)
        assertEquals(EmployeeRole.subtitle("УСМ"), "УСМ — универсальный сотрудник магазина")
        assertEquals(EmployeeRole.subtitle("СВМ"), "СВМ — сотрудник выдачи магазина")

        assertTrue(first.bonusDetails!!.contains("Премия за продажи Личная"))
        assertFalse(first.bonusDetails!!.contains("переноса"))
        assertFalse(first.bonusDetails!!.contains("Доля"))
        assertFalse(first.bonusDetails!!.contains("Премия за продажу\""))
        assertEquals(EmployeeRole.subtitle("УСМ (Стажёр)"), "УСМ — универсальный сотрудник магазина (стажёр)")

        val stats = StatsBreakdown.parse(first.statsDetails)
        assertEquals(listOf("Кол-во проданного товара", "Объем Выданного товара"), stats.map { it.label })
        assertEquals("1,10", stats[1].value)
        assertFalse(first.bonusDetails!!.contains("Кол-во"))
    }

    @Test
    fun `однострочная шапка gviz со склейкой Статистика тоже разбирается чисто`() {
        val rows = listOf(
            listOf("Тест 23.12.2026 23:59:59 Сотрудник", "Оклад", "Фикс премия за Уровень", "▼▼▼▼▼ Премия Общая", "Текущая ЗП", "Прогноз ЗП", "Премия за услуги", "Статистика Кол-во разгрузок"),
            listOf("Тестов Тест Тестович", "12000", "3000", "4000", "60000", "80000", "1500", "7"),
        )
        val parsed = StoreSalaryParser.parse(rows)
        assertEquals(1, parsed.size)
        assertEquals("2026-12-23", parsed.first().date)
        assertEquals("7", StatsBreakdown.parse(parsed.first().statsDetails).single().value)
        assertTrue(parsed.first().bonusDetails!!.contains("премия за услуги") || parsed.first().bonusDetails!!.contains("Премия за услуги"))
    }
}
