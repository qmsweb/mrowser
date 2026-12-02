package com.nova.browser.catalog

import android.util.Log
import java.io.File

/**
 * Cache for the remote catalog: the last good document at `filesDir/catalog.json`.
 *
 * The file's modification time doubles as the last successful refresh, which is what the
 * repository throttles on. A failed fetch never touches it, so the cached list stays.
 */
class CatalogStore(private val file: File) {

    /** The cached document, or null when there is none (or it is unreadable). */
    fun read(): Catalog? {
        if (!file.exists()) return null
        return runCatching { CatalogJson.parse(file.readText()) }
            .onFailure { Log.w(TAG, "read failed: ${file.name}", it) }
            .getOrNull()
    }

    /** Writes synchronously; callers run this on their background executor. False on failure. */
    fun write(catalog: Catalog): Boolean = runCatching {
        file.writeText(CatalogJson.toJson(catalog))
    }.onFailure {
        Log.w(TAG, "write failed: ${file.name}", it)
    }.isSuccess

    /** Epoch millis of the last successful write, or 0 when nothing is cached yet. */
    fun lastRefreshAt(): Long = if (file.exists()) file.lastModified() else 0L

    private companion object {
        private const val TAG = "CatalogStore"
    }
}
