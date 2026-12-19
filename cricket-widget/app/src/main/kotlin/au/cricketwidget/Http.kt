package au.cricketwidget

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Http {
    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json, image/*")
            setRequestProperty("User-Agent", "CricketWidget/0.1")
        }

    /** An ordinary web page (the rankings source serves HTML and rejects non-browser agents). */
    fun page(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("Accept", "text/html")
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        }
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for $url")
            return c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
        } finally { c.disconnect() }
    }

    /** HttpURLConnection transparently negotiates gzip, which keeps polling responses small. */
    fun get(url: String): String = bytes(url).toString(Charsets.UTF_8)

    fun bytes(url: String): ByteArray {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode} for $url")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
