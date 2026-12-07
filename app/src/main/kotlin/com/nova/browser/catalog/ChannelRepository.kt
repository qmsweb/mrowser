package com.nova.browser.catalog

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executor

/**
 * Cache-first channel data, the same shape as [CatalogRepository]: what is on disk is answered at
 * once, the network refresh runs behind it, and a failed fetch keeps both the cache and the list.
 *
 * Two documents: the lineup ([ChannelJson]) and, per channel, its own schedule ([ChannelScheduleJson]).
 * Schedules are cached by URL, so adding a channel costs one file and no rebuild.
 */
class ChannelRepository(
    private val store: ChannelStore,
    private val schedules: ScheduleStore,
    private val fetch: () -> String?,
    private val fetchUrl: (String) -> String?,
    private val io: Executor,
    private val main: (Runnable) -> Unit,
    private val now: () -> Long
) {

    private var cache: ChannelCatalog? = null
    private var loaded = false
    private var refreshing = false
    private var lastAttemptAt = 0L
    private var lastFetchFailed = false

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
        refreshNow(onResult)
    }

    /** When the lineup last came from the network (0 = never): the page shows it. */
    fun lastRefreshAt(): Long = store.lastRefreshAt()

    /** True when the most recent refresh could not fetch: the page says so instead of lying. */
    fun lastFetchFailed(): Boolean = lastFetchFailed

    /**
     * A refresh the caller asked for, ignoring the throttle: the lineup can be edited while a
     * channel is on air. A failed fetch keeps the cache and reports it, as everywhere else.
     */
    fun refreshNow(onResult: (ChannelCatalog?) -> Unit) {
        if (refreshing) {
            onResult(cache)
            return
        }
        refreshing = true
        lastAttemptAt = now()
        io.execute {
            val fetched = runCatching { fetch()?.let(ChannelJson::parse) }.getOrNull()
            lastFetchFailed = fetched == null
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
     * One channel's schedule: the disk copy first (so a channel opens instantly and works offline
     * after the first play), then the network when [force] or when there is no copy. [onResult]
     * runs on the main thread; null means "nothing playable could be loaded".
     */
    fun schedule(channel: Channel, force: Boolean, onResult: (ChannelSchedule?) -> Unit) {
        val url = channel.scheduleUrl
        io.execute {
            var schedule = if (force) null else schedules.read(url)
            if (schedule == null) {
                val text = runCatching { fetchUrl(url) }.getOrNull()
                if (text != null) {
                    schedule = ChannelScheduleJson.parse(text)
                    if (schedule != null) schedules.write(url, text)
                } else if (!force) {
                    schedule = schedules.read(url)
                }
            }
            val result = schedule
            main(Runnable { onResult(result) })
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

/** Per-channel schedules, one file per schedule URL in `cacheDir/schedules`. */
class ScheduleStore(private val dir: File) {

    fun read(url: String): ChannelSchedule? {
        val file = fileFor(url)
        if (!file.exists()) return null
        return runCatching { ChannelScheduleJson.parse(file.readText()) }
            .onFailure { Log.w(TAG, "read failed: $url", it) }
            .getOrNull()
    }

    fun write(url: String, text: String): Boolean = runCatching {
        dir.mkdirs()
        fileFor(url).writeText(text)
    }.onFailure {
        Log.w(TAG, "write failed: $url", it)
    }.isSuccess

    private fun fileFor(url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }

    private companion object {
        private const val TAG = "ScheduleStore"
    }
}

/** Downloads from the project's GitHub folder; blocking, called on the io executor. */
object ChannelFetcher {

    const val CHANNELS_URL =
        "https://raw.githubusercontent.com/qmsweb/mrowser/main/catalog/channels.json"

    /**
     * The q-drama play page wants a browser's own headers. It is fetched from a channel, not from
     * the WebView, and the site serves the server list only to a request that looks like a page
     * view. The Referer is the site's own home page, so no other site is named as the source.
     */
    const val SERVER_PAGE_REFERER = "https://hd.q-drama.com/"

    private const val TAG = "ChannelFetcher"
    private const val TIMEOUT_MS = 10_000
    private const val MAX_BODY_BYTES = 256 * 1024

    fun fetch(): String? = fetch(CHANNELS_URL)

    /** A channel's schedule, or anything else the lineup points at. */
    fun fetch(url: String): String? = fetch(
        url,
        TIMEOUT_MS,
        mapOf(
            "User-Agent" to "NOVA-Browser",
            "Accept" to "application/json"
        )
    )

    /**
     * One play/embed page, with a browser's User-Agent and the referer the host expects.
     * [timeoutMs] is short for an alternative server: the channel tries several in a row, and a
     * blocked host must cost one timeout rather than stall the broadcast.
     */
    fun fetchPage(
        url: String,
        referer: String = SERVER_PAGE_REFERER,
        timeoutMs: Int = TIMEOUT_MS
    ): String? = fetch(
        url,
        timeoutMs,
        mapOf(
            "User-Agent" to com.nova.browser.web.DesktopUserAgent.CLEAN_CHROME,
            "Referer" to referer,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )
    )

    /**
     * The player APIs that mint a signed URL (vidara) want a JSON POST. Same contract as [fetch]:
     * blocking, a capped body, and null on any failure — the channel treats that as "try the next
     * server", never as an error to show.
     */
    fun postJson(
        url: String,
        body: String,
        headers: Map<String, String>,
        timeoutMs: Int = TIMEOUT_MS
    ): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            when (conn.responseCode) {
                HttpURLConnection.HTTP_OK -> readCapped(conn)
                else -> {
                    Log.w(TAG, "post returned ${conn.responseCode} for $url")
                    null
                }
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "post failed: $url", e)
        null
    }

    /** The one HTTP call, blocking: headers, both timeouts, and a capped body. */
    private fun fetch(url: String, timeoutMs: Int, headers: Map<String, String>): String? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_OK -> readCapped(conn)
                else -> {
                    Log.w(TAG, "fetch returned ${conn.responseCode} for $url")
                    null
                }
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "fetch failed: $url", e)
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
