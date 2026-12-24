package com.dns.salarytracker

import com.dns.salarytracker.data.remote.StoreSalaryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты на синтетических данных без персональных ФИО и реальных выгрузок. */
class StoreSalaryParserTest {

    private fun rows(): List<List<String>> = listOf(
        listOf("Тестовый Магазин 23.12.2026 23:59:59 Сотрудник", "Оклад", "Фикс премия за Уровень", "Премия Общая", "Текущая ЗП", "Прогноз ЗП", "Премия за продажи"),
        listOf("Тестов Иван Иванович", "13120", "1000", "5000", "90276", "126571", "1200"),
        listOf("Автокасса", "1", "0", "0", "0", "0", "0"),
        listOf("Петрова Ольга Павловна", "0", "0", "0", "0", "30000", "0"),
        listOf("", "", "", "", "", ""),
    )

    @Test
    fun `дата берётся из заголовка`() {
        val parsed = StoreSalaryParser.parse(rows())
        assertTrue(parsed.isNotEmpty())
        assertEquals("2026-12-23", parsed.first().date)
    }

    @Test
    fun `суммы сотрудника разбираются корректно`() {
        val first = StoreSalaryParser.parse(rows()).first()
        assertEquals("Тестов Иван Иванович", first.employeeName)
        assertEquals(13120L, first.oklad)
        assertEquals(90276L, first.currentSalary)
        assertEquals(126571L, first.forecastSalary)
        assertTrue(first.totalBonus > 0L)
    }

    @Test
    fun `служебные строки и нулевые сотрудники отсекаются`() {
        val names = StoreSalaryParser.parse(rows()).map { it.employeeName }
        assertEquals(listOf("Тестов Иван Иванович"), names)
    }

    @Test
    fun `премии по категориям попадают в bonusDetails`() {
        val details = StoreSalaryParser.parse(rows()).first().bonusDetails
        assertNotNull(details)
        assertTrue(details!!.contains("продаж"))
    }

    @Test
    fun `лист без колонки Текущая ЗП даёт пустой результат`() {
        val rows = listOf(listOf("Категория", "Значение"), listOf("Товар", "123"))
        assertTrue(StoreSalaryParser.parse(rows).isEmpty())
    }
}
