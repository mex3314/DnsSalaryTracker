package com.dns.salarytracker.data.remote

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Сначала обычный DNS системы (не дольше 3 секунд). Если он не находит хост — DNS-over-HTTPS.
 * Помогает при сбоях DNS у оператора или в Wi-Fi сети и не блокирует проверку обновлений.
 */
internal class FallbackDns : Dns {
    private val systemDnsExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "fallback-system-dns").apply { isDaemon = true }
    }

    private val dohClient = OkHttpClient.Builder()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = when (hostname) {
                "cloudflare-dns.com" -> listOf(InetAddress.getByName("104.16.248.249"))
                "dns.google" -> listOf(InetAddress.getByName("8.8.8.8"))
                else -> Dns.SYSTEM.lookup(hostname)
            }
        })
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    override fun lookup(hostname: String): List<InetAddress> {
        val viaSystem = runCatching { systemLookupWithTimeout(hostname) }.getOrDefault(emptyList())
        if (viaSystem.isNotEmpty()) return viaSystem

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

    private fun systemLookupWithTimeout(hostname: String): List<InetAddress> {
        val future = systemDnsExecutor.submit<List<InetAddress>> { Dns.SYSTEM.lookup(hostname) }
        return try {
            future.get(3, TimeUnit.SECONDS)
        } catch (error: Exception) {
            future.cancel(true)
            throw UnknownHostException("Системный DNS не ответил вовремя для $hostname")
        }
    }

    private fun resolveJson(url: String): List<InetAddress> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .header("User-Agent", "DNS Salary Tracker")
            .build()
        dohClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            return parseIpv4Answers(response.body?.string().orEmpty())
        }
    }

    companion object {
        /** Только A-записи (type=1): CNAME и прочие строки нельзя передавать в системный DNS. */
        internal fun parseIpv4Answers(body: String): List<InetAddress> {
            val answers = JSONObject(body).optJSONArray("Answer") ?: return emptyList()
            val ipv4Regex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
            val result = mutableListOf<InetAddress>()
            for (index in 0 until answers.length()) {
                val item = answers.getJSONObject(index)
                if (item.optInt("type") != 1) continue
                val data = item.optString("data").trim()
                if (!ipv4Regex.matches(data)) continue
                runCatching { InetAddress.getByName(data) }.onSuccess { result.add(it) }
            }
            return result
        }
    }
}
