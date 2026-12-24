package com.dns.salarytracker

import com.dns.salarytracker.data.remote.FallbackDns
import org.junit.Assert.assertEquals
import org.junit.Test

class FallbackDnsTest {
    @Test
    fun `из ответа DoH берутся только IPv4 A-записи без резолва CNAME`() {
        val json = """
            {
              "Status": 0,
              "Answer": [
                {"name": "example.com", "type": 5, "TTL": 60, "data": "example-cname.example.net"},
                {"name": "example-cname.example.net", "type": 1, "TTL": 60, "data": "140.82.121.6"},
                {"name": "example-cname.example.net", "type": 28, "TTL": 60, "data": "2606:4700::1111"}
              ]
            }
        """.trimIndent()

        val addresses = FallbackDns.parseIpv4Answers(json)
        assertEquals(listOf("140.82.121.6"), addresses.map { it.hostAddress })
    }

    @Test
    fun `пустой или битый список ответов обрабатывается без падения`() {
        assertEquals(emptyList<String>(), FallbackDns.parseIpv4Answers("""{"Status":3}""").map { it.hostAddress })
    }
}
