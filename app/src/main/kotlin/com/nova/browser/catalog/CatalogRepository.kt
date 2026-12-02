package com.nova.browser.catalog

import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor

/**
 * Cache-first quick-site catalog.
 *
 * A home visit asks for the list and gets it from disk at once. The network refresh runs on
 * [io] behind a one-hour throttle, and a failed fetch leaves both the disk cache and the last
 * list untouched. The repository takes no Android types: the fetch, both thread hops and the
 * clock are injected, the same shape as [com.nova.browser.update.UpdateController]. The blocking
 * HTTP fetcher below is the Android-side piece the Activity wires in.
 */
class CatalogRepository(
    private val store: CatalogStore,
    private val fetch: () -> String?,
    private val io: Executor,
    private val main: (Runnable) -> Unit,
    private val now: () -> Long
) {

    private var cache: Catalog? = null
    private var loaded = false
    private var refreshing = false
    /** Last attempt in this process, so a failed fetch does not retry on every home visit. */
    private var lastAttemptAt = 0L

    /** The last list, reading the disk cache once. Main thread only. */
    fun cached(): Catalog? {
        if (!loaded) {
            cache = store.read()
            loaded = true
        }
        return cache
    }

    /**
     * Reports [cached] immediately, then again if a background refresh changed it. At most one
     * refresh per [REFRESH_INTERVAL_MS]; a throttled call reports only the cached list.
     */
    fun load(onResult: (Catalog?) -> Unit) {
        onResult(cached())
        if (refreshing) return
        // A file that did not parse is not a cache, so its age must not throttle the retry.
        val diskLast = if (cache != null) store.lastRefreshAt() else 0L
        val last = maxOf(diskLast, lastAttemptAt)
        if (last > 0L && now() - last < REFRESH_INTERVAL_MS) return
        lastAttemptAt = now()
        refreshing = true
        io.execute {
            // A throwing fetch is a failed fetch, never a reason to lose the cache.
            val fetched = runCatching { fetch()?.let(CatalogJson::parse) }.getOrNull()
            if (fetched != null) store.write(fetched)
            // Cache state is only touched on the main thread, where load() is called.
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

/**
 * Downloads the catalog JSON from the project's GitHub folder. Blocking, one call on the
 * repository's background executor; every failure is logged and swallowed.
 */
object CatalogFetcher {

    const val CATALOG_URL =
        "https://raw.githubusercontent.com/qmsweb/mrowser/main/catalog/sites.json"

    private const val TAG = "CatalogFetcher"
    private const val TIMEOUT_MS = 10_000
    private const val MAX_BODY_BYTES = 256 * 1024

    fun fetch(): String? = try {
        val conn = (URL(CATALOG_URL).openConnection() as HttpURLConnection).apply {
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
                    Log.w(TAG, "catalog returned ${conn.responseCode}")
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

    /** A catalog that outgrows this is not the document we expect. */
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
