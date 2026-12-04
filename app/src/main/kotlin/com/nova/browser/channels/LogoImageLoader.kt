package com.nova.browser.channels

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Fetches a channel logo's bytes (PNG or GIF) off the UI thread, cached on disk by URL, so a
 * channel reopened later paints its logo without the network.
 *
 * Bytes rather than a Bitmap because the player needs the untouched file to hand to `Movie`: a
 * decoded bitmap would be the GIF's first frame and nothing more.
 */
object LogoImageLoader {

    private const val TAG = "LogoImageLoader"
    private const val TIMEOUT_MS = 8_000
    private const val MAX_BYTES = 4 * 1024 * 1024
    private const val DIR = "logos"

    private val io = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    /** [onResult] always runs on the main thread; null when the file could not be read. */
    fun load(context: Context, url: String, onResult: (ByteArray?) -> Unit) {
        if (url.isBlank()) {
            onResult(null)
            return
        }
        val appContext = context.applicationContext
        io.execute {
            val bytes = readCache(appContext, url) ?: fetch(appContext, url)
            main.post { onResult(bytes) }
        }
    }

    private fun readCache(context: Context, url: String): ByteArray? {
        val file = cacheFile(context, url)
        if (!file.exists()) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    private fun fetch(context: Context, url: String): ByteArray? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NOVA-Browser")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "logo returned ${conn.responseCode}")
                null
            } else {
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) {
                    null
                } else {
                    cacheFile(context, url).also { file ->
                        runCatching {
                            file.parentFile?.mkdirs()
                            file.writeBytes(bytes)
                        }
                    }
                    bytes
                }
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "logo fetch failed", e)
        null
    }

    private fun cacheFile(context: Context, url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(File(context.cacheDir, DIR), name)
    }
}
