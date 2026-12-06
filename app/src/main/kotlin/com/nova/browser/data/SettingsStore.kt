package com.nova.browser.data

import android.content.Context
import java.io.File

/**
 * The one process-wide settings store.
 *
 * The browser and the native player both read and write `dimPercent`; separate [JsonSettingsStore]
 * instances over the same file would keep stale in-memory snapshots, so a level set in the player
 * would not reach the page until the next launch.
 */
object SettingsStore {

    @Volatile
    private var instance: JsonSettingsStore? = null

    fun of(context: Context): JsonSettingsStore {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val created = JsonSettingsStore(File(context.applicationContext.filesDir, "settings.json"))
            instance = created
            return created
        }
    }
}
