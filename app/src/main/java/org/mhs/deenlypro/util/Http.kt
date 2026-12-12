package org.mhs.deenlypro.util

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    const val UMMAH = "https://ummahapi.com"
    const val ALADHAN = "https://api.aladhan.com"

    fun get(url: String, timeoutMs: Int = 12_000): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Deenly/1.0 (Android)")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IOException("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    fun getJson(url: String, timeoutMs: Int = 12_000): JSONObject = JSONObject(get(url, timeoutMs))
}
