package com.ipvio.stream

/**
 * T-100: what the inline reload status in Settings shows. Pure logic, no Android imports, covered by JVM tests.
 * The same numbers as the full loading screen ([PlaylistLoadingOverlay]): bytes read, size reported by the server.
 */
object ReloadStatusLogic {
    /** How long "Done" stays visible after a reload finished without an error. */
    const val DONE_SHOWN_MS = 5_000L

    /** Share downloaded (0..1), or null when the server did not report a size (then a moving streak is shown). */
    fun fraction(total: Long, read: Long, done: Boolean): Float? = when {
        done -> 1f
        total > 0 -> (read.toFloat() / total).coerceIn(0f, 0.99f)
        else -> null
    }

    /** "Done" appears only when a load seen on this page ended ([wasLoading] → not loading) and no error is shown. */
    fun showDone(wasLoading: Boolean, loading: Boolean, error: String?): Boolean = wasLoading && !loading && error == null
}
