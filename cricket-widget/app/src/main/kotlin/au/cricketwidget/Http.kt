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
