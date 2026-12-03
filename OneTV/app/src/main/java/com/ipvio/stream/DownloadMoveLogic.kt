package com.ipvio.stream

/**
 * T-084: rules for moving the downloads to another storage place (pure, no Android imports, see CLAUDE.md section 17).
 * The messages are German keys (see DictT083), shown through Text.
 */
object DownloadMoveLogic {
    /** Free space that must remain on the new place after the copy (a floor, not an estimate). */
    const val MARGIN = 100L * 1024 * 1024

    const val MSG_PLAYING = "Zum Verschieben zuerst die Wiedergabe beenden."
    const val MSG_ACTIVE = "Zum Verschieben zuerst laufende Downloads pausieren oder abwarten."
    const val MSG_ROOM = "Nicht genug freier Platz am neuen Ort."
    const val MSG_FAILED = "Verschieben fehlgeschlagen. Die Downloads bleiben am alten Ort."

    /** Why the move cannot start now, or null when it can. */
    fun reason(playing: Boolean, activeDownloads: Int): String? = when {
        playing -> MSG_PLAYING
        activeDownloads > 0 -> MSG_ACTIVE
        else -> null
    }

    /** True when [freeBytes] on the new place leaves [MARGIN] after the [bytes] of the downloads are copied. */
    fun hasRoom(bytes: Long, freeBytes: Long): Boolean = freeBytes >= bytes + MARGIN
}
