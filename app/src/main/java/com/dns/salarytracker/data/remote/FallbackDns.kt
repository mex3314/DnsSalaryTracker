package com.dns.salarytracker.data.remote

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Сначала обычный DNS системы. Если он не находит хост — безопасный DNS-over-HTTPS.
 * Помогает при сбоях DNS у оператора или в Wi-Fi сети.
 */
internal class FallbackDns : Dns {
    private val dohClient = OkHttpClient.Builder()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = when (hostname) {
                "cloudflare-dns.com" -> listOf(InetAddress.getByName("104.16.248.249"))
                "dns.google" -> listOf(InetAddress.getByName("8.8.8.8"))
                else -> Dns.SYSTEM.lookup(hostname)
            }
        })
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun lookup(hostname: String): List<InetAddress> {
        runCatching { return Dns.SYSTEM.lookup(hostname) }
        val viaCloudflare = runCatching {
            resolveJson("https://cloudflare-dns.com/dns-query?name=$hostname&type=A")
        }.getOrDefault(emptyList())
        if (viaCloudflare.isNotEmpty()) return viaCloudflare

        val viaGoogle = runCatching {
            resolveJson("https://dns.google/resolve?name=$hostname&type=A")
        }.getOrDefault(emptyList())
        if (viaGoogle.isNotEmpty()) return viaGoogle

        throw UnknownHostException("Не удалось определить адрес для $hostname")
    }

    private fun resolveJson(url: String): List<InetAddress> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .header("User-Agent", "DNS Salary Tracker")
            .build()
        dohClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val answers = JSONObject(response.body?.string().orEmpty()).optJSONArray("Answer")
                ?: return emptyList()
            val result = mutableListOf<InetAddress>()
            for (index in 0 until answers.length()) {
                val data = answers.getJSONObject(index).optString("data")
                runCatching {
                    // IP-адрес уже получен от DoH — повторный поиск домена не нужен.
                    InetAddress.getByName(data)
                }.onSuccess { result.add(it) }
            }
            return result
        }
    }
}
