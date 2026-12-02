package com.nova.browser.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import com.nova.browser.web.UrlHost
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Fetches a site's real favicon off the UI thread.
 *
 * Strategy: an explicit catalog `icon` URL when there is one, else `https://<host>/favicon.ico`
 * and then `https://<host>/apple-touch-icon.png`. Results are decoded to at most [MAX_ICON_PX]
 * and cached twice: an in-memory [LruCache] (2 MB) and `cacheDir/favicons/<host hash>.png`.
 * Failures are not cached, so a later home visit can try again; the letter tile stays up until
 * a bitmap actually arrives.
 */
object FaviconLoader {

    private const val TAG = "FaviconLoader"
    private const val TIMEOUT_MS = 6_000
    private const val MAX_BYTES = 512 * 1024
    private const val MAX_ICON_PX = 96
    private const val MEMORY_BYTES = 2 * 1024 * 1024
    private const val DISK_DIR = "favicons"

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val memory = object : LruCache<String, Bitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** Callbacks waiting on one host, so a favorite and a quick tile share one fetch. */
    private val pending = HashMap<String, MutableList<(Bitmap?) -> Unit>>()

    /**
     * [siteUrl] identifies the favicon (and the cache key); [iconUrl], when non-blank, is the
     * catalog's explicit icon and wins over the host's own files. [onResult] is always called
     * on the main thread, with null when nothing could be loaded.
     */
    fun load(
        context: Context,
        siteUrl: String,
        iconUrl: String?,
        onResult: (Bitmap?) -> Unit
    ) {
        val host = UrlHost.of(siteUrl) ?: iconUrl?.let(UrlHost::of)
        if (host == null) {
            deliver(onResult, null)
            return
        }

        // An explicit catalog icon is a different image from the host's own favicon, so it gets
        // its own cache entry; without one the key is exactly the host.
        val explicitIcon = iconUrl?.takeIf { it.isNotBlank() && isWebUrl(it) }
        val key = if (explicitIcon == null) host else "$host\u0000$explicitIcon"

        val cached = memory.get(key)
        if (cached != null) {
            deliver(onResult, cached)
            return
        }

        val alreadyPending = synchronized(pending) {
            val waiting = pending[key]
            if (waiting != null) {
                waiting += onResult
                true
            } else {
                pending[key] = mutableListOf(onResult)
                false
            }
        }
        if (alreadyPending) return

        val appContext = context.applicationContext
        io.execute {
            val bitmap = runCatching {
                readDisk(appContext, key) ?: download(appContext, key, host, explicitIcon)
            }.getOrNull()
            main.post { finish(key, bitmap) }
        }
    }

    private fun finish(key: String, bitmap: Bitmap?) {
        val waiting = synchronized(pending) { pending.remove(key) }.orEmpty()
        if (bitmap != null) memory.put(key, bitmap)
        waiting.forEach { it(bitmap) }
    }

    private fun download(context: Context, key: String, host: String, iconUrl: String?): Bitmap? {
        val urls = if (iconUrl != null) {
            listOf(iconUrl)
        } else {
            listOf("https://${authority(host)}/favicon.ico", "https://${authority(host)}/apple-touch-icon.png")
        }
        for (url in urls) {
            val bytes = fetchBytes(url) ?: continue
            val bitmap = decode(bytes) ?: continue
            writeDisk(context, key, bitmap)
            return bitmap
        }
        return null
    }

    private fun fetchBytes(url: String): ByteArray? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) NOVA-Browser")
        }
        try {
            val declared = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            if (conn.responseCode !in 200..299 || declared > MAX_BYTES) {
                null
            } else {
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(8 * 1024)
                    while (out.size() < MAX_BYTES) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, minOf(n, MAX_BYTES - out.size()))
                    }
                }
                out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "fetch failed: $url", e)
        null
    }

    /** Two-pass decode: sample while reading, then scale the leftover to the cap exactly. */
    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_ICON_PX) sample *= 2

        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val largest = max(decoded.width, decoded.height)
        if (largest <= MAX_ICON_PX) return decoded

        val scale = MAX_ICON_PX.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            max(1, (decoded.width * scale).roundToInt()),
            max(1, (decoded.height * scale).roundToInt()),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun readDisk(context: Context, key: String): Bitmap? {
        val file = diskFile(context, key)
        if (!file.exists()) return null
        val bitmap = BitmapFactory.decodeFile(file.absolutePath)
        if (bitmap == null) file.delete()
        return bitmap
    }

    private fun writeDisk(context: Context, key: String, bitmap: Bitmap) {
        val file = diskFile(context, key)
        runCatching {
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { Log.w(TAG, "cache write failed: ${file.name}", it) }
    }

    private fun diskFile(context: Context, key: String): File =
        File(File(context.cacheDir, DISK_DIR), hostHash(key) + ".png")

    /** SHA-256, first 16 bytes as hex: a stable, filesystem-safe name for a cache key. */
    private fun hostHash(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(32)
        for (i in 0 until 16) {
            val b = digest[i].toInt() and 0xff
            if (b < 0x10) out.append('0')
            out.append(b.toString(16))
        }
        return out.toString()
    }

    /** UrlHost strips IPv6 brackets; a URL needs them back. */
    private fun authority(host: String): String = if (host.contains(':')) "[$host]" else host

    private fun isWebUrl(url: String): Boolean {
        val scheme = url.substringBefore("://", "").lowercase()
        return (scheme == "http" || scheme == "https") &&
            url.substringAfter("://", "").isNotBlank()
    }

    private fun deliver(callback: (Bitmap?) -> Unit, bitmap: Bitmap?) {
        if (Looper.myLooper() == Looper.getMainLooper()) callback(bitmap) else main.post { callback(bitmap) }
    }
}
