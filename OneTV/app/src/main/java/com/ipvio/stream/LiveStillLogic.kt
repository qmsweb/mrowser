package com.ipvio.stream

import java.security.MessageDigest

/**
 * T-105: still pictures of live channels (the last picture seen) for the home "Live TV" cards and the big preview.
 * Pure logic, no Android imports, covered by JVM tests. The pictures are small JPEG files in the app's cache folder
 * (Android may delete them; then the channel logo is shown, as before).
 */
object LiveStillLogic {
    /** Size of a still picture (16:9, enough for a card and as a placeholder in the big preview). */
    const val W = 320
    const val H = 180
    const val JPEG_QUALITY = 72

    /** First still this long after a channel starts playing, then every [CAPTURE_EVERY_MS]. */
    const val CAPTURE_FIRST_MS = 15_000L
    const val CAPTURE_EVERY_MS = 120_000L

    /** At most this many pictures are kept (about 15 KB each); the oldest go first. */
    const val MAX_FILES = 200

    /** Folder name in the cache folder. */
    const val DIR = "live_stills"

    /** File name of a channel's still: a hash of the channel id (ids contain addresses and signs not allowed in names). */
    fun fileName(itemId: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(itemId.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(d.size * 2 + 4)
        for (b in d) { val v = b.toInt() and 0xff; sb.append(HEX[v ushr 4]).append(HEX[v and 0x0f]) }
        return sb.append(".jpg").toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()

    /**
     * True when a picture is (almost) all black or all one color: a black frame while the stream buffers, a channel
     * switch, or a copy that failed. [pixels] are ARGB values (a sample is enough).
     */
    fun isBlank(pixels: IntArray): Boolean {
        if (pixels.isEmpty()) return true
        var sum = 0L
        var min = 255
        var max = 0
        for (p in pixels) {
            val l = (((p shr 16) and 0xff) * 3 + ((p shr 8) and 0xff) * 6 + (p and 0xff)) / 10
            sum += l
            if (l < min) min = l
            if (l > max) max = l
        }
        val avg = sum / pixels.size
        return avg < 12 || max - min < 10
    }

    /** Names of the files to delete so that at most [max] remain: the oldest by [modified] first. */
    fun toDelete(files: List<Pair<String, Long>>, max: Int = MAX_FILES): List<String> =
        if (files.size <= max) emptyList() else files.sortedBy { it.second }.take(files.size - max).map { it.first }
}
