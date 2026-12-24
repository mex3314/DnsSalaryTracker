package com.dns.salarytracker

import com.dns.salarytracker.data.update.parseReleaseVersionCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateVersionTest {
    @Test
    fun `версия релиза разбирается из тега vN`() {
        assertEquals(2, parseReleaseVersionCode("v2"))
        assertEquals(15, parseReleaseVersionCode("V15"))
        assertNull(parseReleaseVersionCode("latest"))
    }
}
