package com.dns.salarytracker

import com.dns.salarytracker.data.remote.SheetsUrls
import org.junit.Assert.assertEquals
import org.junit.Test

class SheetGidParserTest {
    @Test
    fun `извлекает gid листов включая названия в кавычках из экранированного HTML`() {
        val plain = """
            [21350203,"[15,0,"1875562576",[{"1":[[0,0,"Ростов ТК Военвед"],[{"1":6}]]}]"]
            [21350203,"[16,0,"99887766",[{"1":[[0,0,"Магазин ТЦ "Сиверс""],[{"1":6}]]}]"]
        """.trimIndent()
        val escaped = plain.replace("\"", "\\\"")
        val map = SheetsUrls.parseSheetGidPairs(escaped)
        assertEquals("1875562576", map["Ростов ТК Военвед"])
        assertEquals("99887766", map["Магазин ТЦ \"Сиверс\""])
    }
}
