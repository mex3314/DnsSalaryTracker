package com.dns.salarytracker

import com.dns.salarytracker.data.settings.cleanSheetUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class SheetUrlNormalizationTest {

    @Test
    fun `двойная схема в сохранённой ссылке очищается`() {
        val valid = "https://docs.google.com/spreadsheets/d/abc/edit?usp=drive_link"
        val broken = "https://docs.google.c$valid"
        assertEquals(valid, cleanSheetUrl(broken))
    }
}
