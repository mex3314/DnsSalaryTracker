package com.dns.salarytracker

import com.dns.salarytracker.data.update.extractReleaseTagFromUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateTagParserTest {
    @Test
    fun `из финального адреса releases latest извлекается тег`() {
        assertEquals(
            "v9",
            extractReleaseTagFromUrl("https://github.com/mex3314/DnsSalaryTracker/releases/tag/v9"),
        )
        assertEquals(
            "v12",
            extractReleaseTagFromUrl("https://github.com/mex3314/DnsSalaryTracker/releases/tag/v12?foo=bar"),
        )
        assertNull(extractReleaseTagFromUrl("https://github.com/mex3314/DnsSalaryTracker/releases"))
    }
}
