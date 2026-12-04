package com.nova.browser.channels

import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * One blocking read of a news feed, on a caller-supplied thread — the same shape as
 * [com.nova.browser.catalog.ChannelFetcher]: every failure is logged and swallowed, and the
 * caller keeps whatever headlines it already had.
 */
object NewsFetcher {

    private const val TAG = "NewsFetcher"
    private const val TIMEOUT_MS = 12_000
    private const val MAX_BODY_BYTES = 512 * 1024

    fun fetch(url: String): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            // Some feeds answer 403 to a client that does not read XML.
            setRequestProperty("User-Agent", "NOVA-Browser")
            setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "feed returned ${conn.responseCode}")
                null
            } else {
                val raw = readCapped(conn)
                if (conn.getHeaderField("Content-Encoding")?.contains("gzip", ignoreCase = true) == true) {
                    gunzip(raw)
                } else {
                    raw.toString(Charsets.UTF_8)
                }
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "feed fetch failed: $url", e)
        null
    }

    private fun readCapped(conn: HttpURLConnection): ByteArray {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8 * 1024)
            while (out.size() < MAX_BODY_BYTES) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, minOf(n, MAX_BODY_BYTES - out.size()))
            }
        }
        return out.toByteArray()
    }

    private fun gunzip(bytes: ByteArray): String? = runCatching {
        GZIPInputStream(bytes.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull()
}
