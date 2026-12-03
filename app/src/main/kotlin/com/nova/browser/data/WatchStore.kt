package com.nova.browser.data

import android.content.Context
import java.io.File

/**
 * The one process-wide continue-watching store.
 *
 * PlayerActivity writes it and MainActivity's list reads it, so both must get the same instance:
 * a second [JsonWatchStore] over the same file would serve a stale snapshot until the process
 * restarted, making a just-watched stream invisible in the list.
 */
object WatchStore {

    @Volatile
    private var instance: WatchRepository? = null

    fun of(context: Context): WatchRepository {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val created = JsonWatchStore(File(context.applicationContext.filesDir, "watch.json"))
            instance = created
            return created
        }
    }
}
