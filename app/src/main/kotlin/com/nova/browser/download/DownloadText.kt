package com.nova.browser.download

import com.nova.browser.R
import com.nova.browser.UiText
import com.nova.browser.home.RelativeTime
import com.nova.browser.update.ByteSize
import com.nova.browser.web.UrlHost

/** What the downloads chip shows: [label], then an optional dim [trailing] ("· 42%"). */
data class ChipText(val label: String, val trailing: String?)

/** Pure: the text of the download list and the chip, resolved through [UiText]. */
object DownloadText {

    private const val SEP = " · "

    /** Below 1 KB/s a speed is a stall, not a rate: it reads "0 KB/s" and its ETA is absurd. */
    const val MIN_SPEED = 1_024L
    private const val MAX_ETA_SECONDS = 99L * 3_600

    /**
     * "42% · 1.0 GB of 2.4 GB · 3.1 MB/s · about 8 min left". Nothing arrived yet is "Starting…".
     * A server that never announced a size, or sent more than it announced, gets no percent and
     * no time left; a speed below [MIN_SPEED] is left out, so no time is ever computed from it.
     */
    fun progress(soFar: Long, total: Long, speedBps: Long?): String {
        if (soFar <= 0) return UiText.get(R.string.download_starting)
        val sized = total > 0 && soFar <= total
        val speed = speedBps?.takeIf { it >= MIN_SPEED }
        val parts = ArrayList<String>(4)
        if (sized) {
            parts += "${DownloadList.percent(soFar, total)}%"
            parts += UiText.get(R.string.download_size_of, ByteSize.format(soFar), ByteSize.format(total))
        } else {
            parts += ByteSize.format(soFar)
        }
        if (speed != null) parts += UiText.get(R.string.download_speed, ByteSize.format(speed))
        if (sized && speed != null) timeLeft(total - soFar, speed)?.let { parts += it }
        return parts.joinToString(SEP)
    }

    fun timeLeft(remainingBytes: Long, speedBps: Long): String? {
        if (speedBps <= 0) return null
        val secs = ceilDiv(remainingBytes.coerceAtLeast(0L), speedBps)
        if (secs > MAX_ETA_SECONDS) return null
        if (secs < 60) return UiText.get(R.string.download_time_left_less_minute)
        val mins = ceilDiv(secs, 60)
        if (mins < 60) return UiText.get(R.string.download_time_left_minutes, mins)
        val hours = mins / 60
        val rest = mins % 60
        return if (rest == 0L) UiText.get(R.string.download_time_left_hours, hours)
        else UiText.get(R.string.download_time_left_hours_minutes, hours, rest)
    }

    private fun ceilDiv(a: Long, b: Long): Long = a / b + if (a % b != 0L) 1 else 0

    fun failure(reason: Int): String = when (reason) {
        1001 -> UiText.get(R.string.download_failure_save)
        1002 -> UiText.get(R.string.download_failure_refused)
        1004 -> UiText.get(R.string.download_failure_connection)
        1005 -> UiText.get(R.string.download_failure_redirects)
        1006 -> UiText.get(R.string.download_failure_no_space)
        1007 -> UiText.get(R.string.download_failure_no_storage)
        1008 -> UiText.get(R.string.download_failure_resume)
        1009 -> UiText.get(R.string.download_failure_exists)
        in 400..599 -> UiText.get(R.string.download_failure_server, reason)
        else -> UiText.get(R.string.download_failure_unknown)
    }

    fun detail(info: DownloadInfo, host: String?, speedBps: Long?, fileMissing: Boolean, nowMs: Long): String = when {
        fileMissing -> UiText.get(R.string.download_detail_file_removed)
        info.status == DownloadStatus.FAILED -> UiText.get(R.string.download_failed_detail, failure(info.reason))
        info.status == DownloadStatus.PAUSED -> when (info.reason) {
            2, 3 -> UiText.get(R.string.download_waiting_network)
            1 -> UiText.get(R.string.download_waiting_retry)
            else -> UiText.get(R.string.download_paused)
        }
        info.status == DownloadStatus.PENDING -> UiText.get(R.string.download_waiting_start)
        info.status == DownloadStatus.RUNNING -> progress(info.bytesSoFar, info.totalBytes, speedBps)
        else -> listOf(
            ByteSize.format(if (info.totalBytes > 0) info.totalBytes else info.bytesSoFar),
            host.orEmpty(),
            if (info.modifiedAt > 0) RelativeTime.format(nowMs - info.modifiedAt) else "",
        ).filter { it.isNotBlank() }.joinToString(SEP)
    }

    /** The page's host when it is a web page, else the file's; no leading "www.". */
    fun sourceHost(pageUrl: String?, downloadUrl: String): String? {
        val page = pageUrl?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
        val host = (page?.let { UrlHost.of(it) }) ?: UrlHost.of(downloadUrl)
        return host?.removePrefix("www.")?.ifEmpty { null }
    }

    fun chip(summary: DownloadSummary): ChipText? {
        if (summary.active <= 0) return null
        val label = if (summary.active == 1 && summary.name != null) summary.name
        else UiText.get(R.string.download_chip_count, summary.active)
        return ChipText(label, summary.percent?.let { "· $it%" })
    }

    fun chipDone(name: String): ChipText = ChipText(UiText.get(R.string.download_chip_done, name), null)

    fun chipFailed(name: String): ChipText = ChipText(UiText.get(R.string.download_chip_failed, name), null)

    /**
     * The chip's line for downloads that ended since the last poll, null when none did. A failure
     * wins over a success in the same poll — a finished file still gets the system's notification,
     * a failed one would otherwise go unseen — and within each, the download started last (ids only
     * grow) speaks.
     */
    fun chipEnded(finished: List<DownloadInfo>, failed: List<DownloadInfo>): ChipText? =
        failed.maxByOrNull { it.id }?.let { chipFailed(it.name) }
            ?: finished.maxByOrNull { it.id }?.let { chipDone(it.name) }
}
