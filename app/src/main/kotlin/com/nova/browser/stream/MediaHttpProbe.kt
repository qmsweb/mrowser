package com.nova.browser.stream

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/** One answer from the network for a probed URL. */
data class ProbeResponse(
    val status: Int,
    val contentType: String?,
    val bytes: ByteArray?
)

/** The network half of [MediaHttpProbe], injectable so the probe is testable without a network. */
fun interface ProbeTransport {
    fun request(url: String, method: String, headers: Map<String, String>): ProbeResponse?
}

/**
 * Asks the CDN what an extensionless URL actually is. HEAD first (cheap), then a small Range GET
 * when HEAD is refused or answers without a Content-Type — many CDNs answer 405 to HEAD, and some
 * send `application/octet-stream` with the format only in the first bytes.
 *
 * Only ever pointed at a handful of suspects per page ([MediaProbePolicy]), never at ads or
 * segments, and it replays only the headers the stream itself was captured with.
 */
class MediaHttpProbe(
    private val transport: ProbeTransport = UrlConnectionTransport()
) {

    /** The media kind [url] turned out to be, or null when the probe gave no usable answer. */
    fun probe(url: String, headers: Map<String, String>): MediaUrlClassifier.MediaKind? {
        val head = transport.request(url, "HEAD", headers)
        val answer = if (head == null || head.status !in 200..299 || head.contentType == null) {
            transport.request(url, "GET", headers + ("Range" to RANGE_HEADER))
        } else {
            head
        }
        if (answer == null || answer.status !in 200..399) return null
        val kind = MediaProbePolicy.kindOf(answer.contentType, url, answer.bytes) ?: return null
        // Only a kind that can be handed to the player is worth reporting; a segment answer
        // means the URL was a piece of a stream whose manifest is elsewhere.
        return kind.takeIf { it in PLAYABLE }
    }

    companion object {
        const val RANGE_HEADER = "bytes=0-511"
        const val BYTES_TO_SNIFF = 512

        private val PLAYABLE = setOf(
            MediaUrlClassifier.MediaKind.MANIFEST_HLS,
            MediaUrlClassifier.MediaKind.MANIFEST_DASH,
            MediaUrlClassifier.MediaKind.PROGRESSIVE
        )
    }
}

private const val TAG = "MediaHttpProbe"

/** Plain [HttpURLConnection]: no dependency, and the same headers the player would send. */
class UrlConnectionTransport(
    private val connectTimeoutMs: Int = 6_000,
    private val readTimeoutMs: Int = 6_000
) : ProbeTransport {

    override fun request(url: String, method: String, headers: Map<String, String>): ProbeResponse? =
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "*/*")
            headers.forEach { (k, v) ->
                if (!k.equals("Host", ignoreCase = true)) connection.setRequestProperty(k, v)
            }
            val status = connection.responseCode
            val type = connection.contentType?.substringBefore(';')?.trim()
            // Only a GET that succeeded has a body worth sniffing; a 206's first bytes are the
            // start of the representation, which is exactly what a magic number needs.
            val bytes = if (method.equals("GET", ignoreCase = true) && status in 200..299) {
                readUpTo(connection, MediaHttpProbe.BYTES_TO_SNIFF)
            } else {
                null
            }
            connection.disconnect()
            ProbeResponse(status, type, bytes)
        } catch (e: Exception) {
            Log.d(TAG, "probe of $url failed", e)
            null
        }

    private fun readUpTo(connection: HttpURLConnection, max: Int): ByteArray? = try {
        connection.inputStream.use { input ->
            val buffer = ByteArray(max)
            var read = 0
            while (read < max) {
                val n = input.read(buffer, read, max - read)
                if (n < 0) break
                read += n
            }
            if (read == 0) null else buffer.copyOf(read)
        }
    } catch (e: Exception) {
        null
    }
}
