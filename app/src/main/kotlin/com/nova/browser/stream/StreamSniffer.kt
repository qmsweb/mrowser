package com.nova.browser.stream

import android.webkit.CookieManager
import com.nova.browser.web.MainFrameUrl
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Collects media candidates for the current page (safe to call off the UI thread)
 * and assembles a PlaybackRequest. Pure selection lives in MediaUrlClassifier /
 * StreamCandidateSelector.
 */
class StreamSniffer(
    private val userAgent: () -> String,
    private val onStreamAvailable: (String) -> Unit,
    private val onCleared: () -> Unit,
    private val schedule: (Long, () -> Unit) -> Unit
) {
    private val candidates = CopyOnWriteArrayList<StreamCandidate>()
    private val seq = AtomicInteger(0)

    @Volatile private var pageUrl: String = ""

    // The page's own title (WebChromeClient.onReceivedTitle), blank until the page reports one.
    @Volatile private var pageTitle: String = ""

    // The page feeds a MediaSource: its video exists only in memory, so no handoff can happen.
    // Kept per page so the UI can say why instead of showing a silent "no stream".
    @Volatile private var mse = false

    /**
     * Extensionless URLs the page requested that the classifier had no opinion on — the raw
     * material for [MediaHttpProbe], bounded by [MediaProbePolicy.MAX_SUSPECTS]. Cleared per page.
     */
    private val suspects = CopyOnWriteArrayList<StreamCandidate>()

    // onRequest runs on WebView worker threads, so announcing is gated per stream key rather than
    // per page: one HLS session requests a master playlist and then each variant's media playlist,
    // and only the first of those should open the player. (newSetFromMap rather than
    // ConcurrentHashMap.newKeySet, which needs API 24 and minSdk is 23.)
    private val announced: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    // The last announce, so a master/media pair or duplicate variants inside one HLS session
    // cannot each open the player; a real channel switch comes later and passes.
    private val lastAnnounceAt = AtomicLong(0L)

    // Bumped per page so a progressive file's pending announce, scheduled on the page that
    // saw it, cannot fire into the next one.
    private val page = AtomicInteger(0)


    /**
     * A file the top-level navigation asked for, held back until that navigation commits. A link
     * to a file is requested before anyone knows whether it is a page the WebView will show or an
     * attachment the download listener gets — and the listener can report a different URL
     * (a redirect to a signed CDN link) or fire after the grace window. So it becomes a
     * candidate only when the WebView commits it as its page ([onPageStarted] for that URL).
     */
    @Volatile private var mainFrameFile: StreamCandidate? = null

    fun onPageStarted(url: String) {
        pageUrl = url
        pageTitle = ""
        mse = false
        candidates.clear()
        suspects.clear()
        announced.clear()
        lastAnnounceAt.set(0L)
        page.incrementAndGet()
        onCleared()
        val held = mainFrameFile
        mainFrameFile = null
        if (held != null && MainFrameUrl.same(held.url, url)) collect(held)
    }

    /**
     * The title the page reported for itself. Kept for the stream handed off from it, so the
     * "continue watching" row can show a page name instead of the page's address. Ignored when
     * it belongs to a page that is no longer current (a late report from the previous page).
     */
    fun onPageTitle(url: String, title: String?) {
        if (url.isEmpty() || !MainFrameUrl.same(url, pageUrl)) return
        pageTitle = title?.trim().orEmpty()
    }

    /**
     * A URL a page script found ([MediaProbe]/[MediaBridge]): a `video` element's source, a
     * fetched manifest, an XHR. The MIME type is checked first (an extensionless HLS/DASH
     * endpoint often only says so in its Content-Type), then the URL. It then joins the same
     * [collect] path as a sniffed request, so the progressive grace window and the announce gate
     * still apply.
     */
    fun onHint(url: String, mime: String?) {
        if (url.isEmpty()) return
        val kind = MediaMimeType.kindOf(mime, url) ?: MediaUrlClassifier.classify(url)
        if (kind == MediaUrlClassifier.MediaKind.MSE) {
            mse = true
            return
        }
        if (kind !in COLLECTED) return
        collect(StreamCandidate(url, kind, seq.incrementAndGet()))
    }

    /**
     * The page plays through a `MediaSource` (hls.js, dash.js, an encrypted blob embed) and no
     * playable URL has been seen. The player cannot take such a stream: the page has to keep it.
     */
    fun usesMse(): Boolean = mse

    /**
     * @param headers what the WebView reported sending for this request (Referer, Origin, …).
     * @param isForMainFrame a top-level navigation: a progressive file waits for its commit.
     * @param method the request's HTTP method; an extensionless GET may be worth probing.
     */
    fun onRequest(
        url: String,
        headers: Map<String, String> = emptyMap(),
        isForMainFrame: Boolean = false,
        method: String? = "GET"
    ) {
        val kind = MediaUrlClassifier.classify(url)
        if (kind == MediaUrlClassifier.MediaKind.OTHER) {
            // Only a bounded, de-duplicated set: MediaHttpProbe asks the CDN later, once the page
            // has finished and shown no stream of its own.
            if (suspects.none { it.url == url } &&
                suspects.size < MediaProbePolicy.MAX_SUSPECTS &&
                MediaProbePolicy.isSuspect(url, method)
            ) {
                suspects.add(StreamCandidate(url, kind, seq.incrementAndGet(), headers))
            }
            return
        }
        if (kind !in COLLECTED) return
        val candidate = StreamCandidate(url, kind, seq.incrementAndGet(), headers)
        if (isForMainFrame && kind == MediaUrlClassifier.MediaKind.PROGRESSIVE) {
            mainFrameFile = candidate
            return
        }
        collect(candidate)
    }

    private fun collect(candidate: StreamCandidate) {
        val kind = candidate.kind
        candidates.add(candidate)
        when (kind) {
            MediaUrlClassifier.MediaKind.MANIFEST_HLS,
            MediaUrlClassifier.MediaKind.MANIFEST_DASH -> announce()
            // A bare .mp4 is the weakest signal there is — a page that also serves a manifest
            // may request a preview/poster clip first. Give the manifest a window to arrive and
            // take the handoff (announce() fires once per stream, so the manifest simply wins).
            MediaUrlClassifier.MediaKind.PROGRESSIVE -> {
                val seenOn = page.get()
                schedule(PROGRESSIVE_GRACE_MS) { if (page.get() == seenOn) announce() }
            }
            else -> Unit
        }
    }

    /**
     * The page offered [url] as a download (`Content-Disposition: attachment`), so the user gets
     * the confirm dialog instead. A video file sent that way was also seen as a request, and its
     * pending grace-window announce would open the player 1.5s later; dropping its candidates
     * makes that announce find nothing (or only the page's other streams).
     */
    fun onDownload(url: String) {
        if (mainFrameFile?.url == url) mainFrameFile = null
        // The member removeAll(Collection) runs under the list's lock, so a worker thread's
        // concurrent onRequest cannot be lost; Kotlin's removeAll { } rewrites by index, and
        // removeIf needs API 24.
        candidates.removeAll(candidates.filter { it.url == url }.toSet())
    }

    /**
     * Announces the best current stream once, passing its [StreamKey]. The cooldown keeps one HLS
     * session's master + media playlist pair (and duplicate variants) from opening the player
     * more than once, while a real channel switch arrives later and passes.
     */
    private fun announce() {
        val best = StreamCandidateSelector.selectBest(candidates) ?: return
        val key = StreamKey.of(best.url)
        if (key in announced) return
        val now = System.currentTimeMillis()
        // Claim the announce slot atomically: two worker threads seeing different manifests of
        // one session must not both pass the cooldown and open a player each.
        while (true) {
            val last = lastAnnounceAt.get()
            if (now - last < ANNOUNCE_COOLDOWN_MS) return
            if (lastAnnounceAt.compareAndSet(last, now)) break
        }
        if (!announced.add(key)) return
        onStreamAvailable(key)
    }

    /**
     * The player could not play [key] (a 403, a dead CDN) and handed control back without the
     * page's own player taking over. Releasing the key lets a later announce for the same stream
     * try again — otherwise the first failure burned it for the rest of the page. The announce
     * cooldown still applies, so the retry cannot hammer a broken URL.
     */
    fun releaseAnnouncement(key: String) {
        announced.remove(key)
    }

    fun hasStream(): Boolean = candidates.any { it.kind in PLAYABLE }

    fun bestRequest(): PlaybackRequest? {
        val best = StreamCandidateSelector.selectBest(candidates) ?: return null
        return requestFor(best)
    }

    /**
     * Every distinct playable stream the page offered, for the page menu's manual source picker.
     * Manifests come first (HLS, then DASH), progressive files last, and newest first inside each
     * kind. [requestFor] keeps each entry's own headers and the Cookie scoped to its own host.
     *
     * Main thread only, like the picker that reads it; the candidate list itself is thread-safe.
     */
    fun allPlayable(): List<PlaybackRequest> {
        val seen = HashSet<String>()
        return candidates
            .filter { it.kind in PLAYABLE }
            .sortedWith(compareBy<StreamCandidate> { tier(it.kind) }.thenByDescending { it.seq })
            .filter { seen.add(it.url) }
            .map { requestFor(it) }
    }

    /**
     * The page's other playable streams, best tier first, for the player's "other source" action.
     * [excludeUrl] is the stream already handed off; every entry keeps its own headers and the
     * Cookie scoped to its own host.
     */
    fun alternatives(excludeUrl: String): List<PlaybackRequest> {
        val seen = HashSet<String>()
        seen.add(excludeUrl)
        return candidates
            .filter { it.kind in PLAYABLE && !MediaUrlClassifier.isAdHost(it.url) }
            .sortedWith(compareBy<StreamCandidate>({ tier(it.kind) }, { it.seq }))
            .filter { seen.add(it.url) }
            .map { requestFor(it) }
    }

    /**
     * The extensionless URLs worth probing, best first (no headers).
     */
    fun suspectUrls(): List<String> =
        MediaProbePolicy.pick(suspects.sortedBy { it.seq }.map { it.url })

    /**
     * The extensionless URLs worth probing, best first, carrying the headers they were seen with
     * (and the page's Cookie, via [requestFor]).
     */
    fun suspectRequests(): List<PlaybackRequest> {
        val byUrl = suspects.associateBy { it.url }
        return suspectUrls().mapNotNull { url -> byUrl[url]?.let { requestFor(it) } }
    }

    /**
     * A probe worked out what an extensionless URL is. It joins the candidates as if the network
     * had announced it, keeping the headers it was requested with.
     */
    fun onProbed(url: String, kind: MediaUrlClassifier.MediaKind) {
        if (kind !in PLAYABLE) return
        val headers = suspects.firstOrNull { it.url == url }?.headers.orEmpty()
        collect(StreamCandidate(url, kind, seq.incrementAndGet(), headers))
    }

    /**
     * A stream found behind an embed page the app fetched itself ([EmbedMediaScanner]). That page
     * is the correct Referer — a CDN behind an embedded player gates on the iframe's origin, not
     * on the top-level page's, and [PlaybackHeaders] derives the Origin from it.
     */
    fun onEmbedStream(url: String, kind: MediaUrlClassifier.MediaKind, embedUrl: String) {
        if (kind !in PLAYABLE) return
        if (MediaUrlClassifier.isAdHost(url)) return
        val headers = if (embedUrl.isEmpty()) emptyMap() else mapOf("Referer" to embedUrl)
        collect(StreamCandidate(url, kind, seq.incrementAndGet(), headers))
    }

    /**
     * The headers the app itself fetches an embed page with: the page as Referer, the browser's
     * agent, and only this host's cookies.
     */
    fun embedHeaders(embedUrl: String): Map<String, String> {
        val cookie = CookieManager.getInstance().getCookie(embedUrl)
        return PlaybackHeaders.build(embedUrl, pageUrl, userAgent(), emptyMap())
            .let { if (!cookie.isNullOrEmpty()) it + ("Cookie" to cookie) else it }
    }

    private fun requestFor(candidate: StreamCandidate): PlaybackRequest {
        val cookie = CookieManager.getInstance().getCookie(candidate.url)
        val headers = PlaybackHeaders.build(candidate.url, pageUrl, userAgent(), candidate.headers)
            .let { if (!cookie.isNullOrEmpty()) it + ("Cookie" to cookie) else it }
        val subtitles = SubtitlePlan.build(StreamCandidateSelector.selectSubtitles(candidates))
        return PlaybackRequest(candidate.url, headers, subtitles, pageUrl, pageTitle)
    }

    private fun tier(kind: MediaUrlClassifier.MediaKind): Int = when (kind) {
        MediaUrlClassifier.MediaKind.MANIFEST_HLS -> 0
        MediaUrlClassifier.MediaKind.MANIFEST_DASH -> 1
        else -> 2
    }

    companion object {
        const val PROGRESSIVE_GRACE_MS = 1500L
        const val ANNOUNCE_COOLDOWN_MS = 1200L


        private val PLAYABLE = setOf(
            MediaUrlClassifier.MediaKind.MANIFEST_HLS,
            MediaUrlClassifier.MediaKind.MANIFEST_DASH,
            MediaUrlClassifier.MediaKind.PROGRESSIVE
        )

        private val COLLECTED = PLAYABLE + MediaUrlClassifier.MediaKind.SUBTITLE
    }
}
