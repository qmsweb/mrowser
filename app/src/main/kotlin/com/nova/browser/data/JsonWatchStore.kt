package com.nova.browser.data

import android.util.Log
import java.io.File
import java.util.concurrent.Executors

/**
 * [WatchRepository] backed by a JSON file; pure (de)serialization delegated to [WatchJson].
 *
 * The player records a position on every stop and the list screen reads it from the UI thread, so
 * the in-memory snapshot is volatile and replaced atomically. Writes are serialized on a
 * single-thread executor, which preserves order; a failed write is logged rather than thrown at
 * the player (a box with a full or read-only data partition must not break playback).
 */
class JsonWatchStore(private val file: File) : WatchRepository {

    @Volatile
    private var current: List<WatchEntry> =
        runCatching { if (file.exists()) WatchJson.fromJson(file.readText()) else emptyList() }
            .getOrDefault(emptyList())

    private val io = Executors.newSingleThreadExecutor()

    override fun findAll(): List<WatchEntry> = current

    override fun record(entry: WatchEntry) {
        // Replacing in place before the prepend keeps the list at one entry per URL; taking the
        // prefix afterwards enforces the cap without ever mutating a snapshot somebody is reading.
        current = (listOf(entry) + current.filterNot { it.url == entry.url }).take(CAP)
        persist()
    }

    override fun remove(url: String) {
        val next = current.filterNot { it.url == url }
        if (next.size == current.size) return
        current = next
        persist()
    }

    override fun clear() {
        if (current.isEmpty()) return
        current = emptyList()
        persist()
    }

    /** Serialize the immutable snapshot on the caller, then write off the UI thread. */
    private fun persist() {
        val snapshot = WatchJson.toJson(current)
        io.execute {
            runCatching { file.writeText(snapshot) }
                .onFailure { Log.w(TAG, "persist failed: ${file.name}", it) }
        }
    }

    private companion object {
        /** Enough to cover a series without turning the list into a second History page. */
        private const val CAP = 40
        private const val TAG = "JsonWatchStore"
    }
}
