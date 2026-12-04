package com.nova.browser.catalog

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor

/**
 * Cache-first channel lineup, the same shape as [CatalogRepository]: the last good
 * `channels.json` comes off disk at once, and the network refresh runs behind an hour's throttle.
 * A failed fetch keeps both the cache and the list. No Android types beyond the file store, so the
 * lineage is testable with a fake store, a fake fetch and a fake clock.
 */
class ChannelRepository(
    private val store: ChannelStore,
    private val fetch: () -> String?,
    private val io: Executor,
    private val main: (Runnable) -> Unit,
    private val now: () -> Long
) {

    private var cache: ChannelCatalog? = null
    private var loaded = false
    private var refreshing = false
    private var lastAttemptAt = 0L

    /** The last lineup, reading the disk cache once. Main thread only. */
    fun cached(): ChannelCatalog? {
        if (!loaded) {
            cache = store.read()
            loaded = true
        }
        return cache
    }

    /** [cached] at once, then again if a background refresh changed it. */
    fun load(onResult: (ChannelCatalog?) -> Unit) {
        onResult(cached())
        if (refreshing) return
        val diskLast = if (cache != null) store.lastRefreshAt() else 0L
        val last = maxOf(diskLast, lastAttemptAt)
        if (last > 0L && now() - last < REFRESH_INTERVAL_MS) return
        lastAttemptAt = now()
        refreshing = true
        io.execute {
            val fetched = runCatching { fetch()?.let(ChannelJson::parse) }.getOrNull()
            if (fetched != null) store.write(fetched)
            main(Runnable {
                if (fetched != null) {
                    cache = fetched
                    loaded = true
                }
                refreshing = false
                onResult(cache)
            })
        }
    }

    /**
     * A refresh the caller asked for, ignoring the throttle: the channel list can be edited while
     * a channel is on air, and the player wants the new schedule without cutting the broadcast.
     * A failed fetch keeps the cache and reports it, as everywhere else.
     */
    fun refreshNow(onResult: (ChannelCatalog?) -> Unit) {
        if (refreshing) return
        refreshing = true
        lastAttemptAt = now()
        io.execute {
            val fetched = runCatching { fetch()?.let(ChannelJson::parse) }.getOrNull()
            if (fetched != null) store.write(fetched)
            main(Runnable {
                if (fetched != null) {
                    cache = fetched
                    loaded = true
                }
                refreshing = false
                onResult(cache)
            })
        }
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 60L * 60L * 1000L
    }
}

/** The last good lineup at `filesDir/channels.json`; its mtime doubles as the last refresh. */
class ChannelStore(private val file: File) {

    fun read(): ChannelCatalog? {
        if (!file.exists()) return null
        return runCatching { ChannelJson.parse(file.readText()) }
            .onFailure { Log.w(TAG, "read failed", it) }
            .getOrNull()
    }

    /** The exact document the fetch returned, so the cache is byte-for-byte what GitHub serves. */
    fun write(text: String): Boolean = runCatching {
        file.writeText(text)
    }.onFailure {
        Log.w(TAG, "write failed", it)
    }.isSuccess

    fun write(catalog: ChannelCatalog): Boolean = write(ChannelJson.toJson(catalog))

    fun lastRefreshAt(): Long = if (file.exists()) file.lastModified() else 0L

    private companion object {
        private const val TAG = "ChannelStore"
    }
}

/** Downloads the lineup from the project's GitHub folder; blocking, called on the io executor. */
object ChannelFetcher {

    const val CHANNELS_URL =
        "https://raw.githubusercontent.com/qmsweb/mrowser/main/catalog/channels.json"

    private const val TAG = "ChannelFetcher"
    private const val TIMEOUT_MS = 10_000
    private const val MAX_BODY_BYTES = 256 * 1024

    fun fetch(): String? = try {
        val conn = (URL(CHANNELS_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NOVA-Browser")
            setRequestProperty("Accept", "application/json")
        }
        try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_OK -> readCapped(conn)
                else -> {
                    Log.w(TAG, "channels returned ${conn.responseCode}")
                    null
                }
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "fetch failed", e)
        null
    }

    private fun readCapped(conn: HttpURLConnection): String? {
        val declared = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
        if (declared > MAX_BODY_BYTES) return null
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8 * 1024)
            while (out.size() < MAX_BODY_BYTES) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, minOf(n, MAX_BODY_BYTES - out.size()))
            }
        }
        return out.toString("UTF-8")
    }
}
