package com.nova.browser.data

/** The continue-watching list: one entry per stream URL, newest first. */
interface WatchRepository {
    fun findAll(): List<WatchEntry>

    /** Adds or replaces the entry for its URL and moves it to the front. */
    fun record(entry: WatchEntry)

    fun remove(url: String)

    fun clear()
}
