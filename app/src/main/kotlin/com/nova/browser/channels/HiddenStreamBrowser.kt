package com.nova.browser.channels

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nova.browser.stream.MediaUrlClassifier
import com.nova.browser.stream.StreamCandidate
import com.nova.browser.stream.StreamCandidateSelector
import com.nova.browser.web.DesktopUserAgent

/** A stream the page named, with the request headers the page itself sent for it. */
data class PageStream(val url: String, val headers: Map<String, String>)

/**
 * Resolves a watch page into a stream URL by playing it in a WebView and watching what it requests.
 *
 * A page like `dailymotion.com/video/<id>` mints a signed manifest URL for the session that loads
 * it, and its CDN refuses the same URL from a colder client — a retry that carries the page's own
 * request headers is what makes the hand-off work. Loading the page and taking the manifest it asks
 * for reproduces the browser exactly: same cookies, same User-Agent, same request order.
 *
 * The view is attached **inside the caller's own window, under its picture**: a detached WebView is
 * a hidden document, and a player that sees `document.hidden` never starts, so no manifest is ever
 * requested. Attached-but-covered is visible to the page and invisible to the viewer. It is muted
 * from the first frame and torn down as soon as a stream is named.
 */
class HiddenStreamBrowser(private val context: Context) {

    private var webView: WebView? = null
    private var host: ViewGroup? = null
    private var finished = false

    /** Every URL the page has named so far: the best one is chosen, not the first one. */
    private val candidates = ArrayList<StreamCandidate>()
    private var seq = 0
    private var onResult: (PageStream?) -> Unit = {}
    private val handler = Handler(Looper.getMainLooper())

    private val muteTick = object : Runnable {
        override fun run() {
            webView?.evaluateJavascript(
                "(function(){document.querySelectorAll('video,audio').forEach(function(m){" +
                    "try{m.muted=true;m.volume=0}catch(e){}});})()",
                null
            )
            if (!finished) handler.postDelayed(this, MUTE_MS)
        }
    }

    private val timeout = Runnable { finish(null) }

    /** Reads the manifest out of whatever the page already loaded or embedded in itself. */
    private val scanTick = object : Runnable {
        override fun run() {
            webView?.evaluateJavascript(StreamHarvest.SCRIPT, null)
            if (!finished) handler.postDelayed(this, SCAN_MS)
        }
    }

    private class Bridge(private val owner: HiddenStreamBrowser) {
        @JavascriptInterface
        fun report(url: String) {
            owner.offer(url, emptyMap())
        }
    }

    /**
     * Loads [pageUrl] under everything else in [parent] and calls [onResult] once with a stream or
     * null. Main thread only.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun resolve(
        pageUrl: String,
        parent: ViewGroup,
        timeoutMs: Long = TIMEOUT_MS,
        onResult: (PageStream?) -> Unit
    ) {
        cancel()
        this.onResult = onResult
        finished = false
        synchronized(candidates) { candidates.clear() }
        seq = 0
        host = parent
        val view = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = DesktopUserAgent.CLEAN_CHROME
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val url = request?.url?.toString()
                    if (url != null) offer(url, request.requestHeaders.orEmpty())
                    return null
                }

                /** Never leave the channel: a promo overlay's `intent://` would open the Play Store. */
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }

                // A player that keeps its manifest out of the network (a JSON blob, a script
                // variable) names it to nobody; the page's own resources and HTML still do.
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    handler.postDelayed(scanTick, SCAN_MS)
                }
            }
            addJavascriptInterface(Bridge(this@HiddenStreamBrowser), BRIDGE)
        }
        parent.addView(
            view,
            0,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        webView = view
        view.loadUrl(pageUrl)
        handler.postDelayed(muteTick, MUTE_MS)
        handler.postDelayed(timeout, timeoutMs)
    }

    /**
     * A manifest is what the player wants; anything else is kept only as a last resort. Called
     * from the WebView's own network thread, so the teardown is posted back to the main one.
     */
    private fun offer(url: String, headers: Map<String, String>) {
        if (finished) return
        val kind = MediaUrlClassifier.classify(url)
        if (kind != MediaUrlClassifier.MediaKind.MANIFEST_HLS &&
            kind != MediaUrlClassifier.MediaKind.MANIFEST_DASH &&
            kind != MediaUrlClassifier.MediaKind.PROGRESSIVE
        ) {
            return
        }
        // The player asks for its ad manifest first, and that host is of no use to a native
        // player: taking it handed the player a URL that could only fail.
        if (MediaUrlClassifier.isAdHost(url)) return
        val candidate = StreamCandidate(url, kind, seq++, headers)
        synchronized(candidates) { candidates += candidate }
        if (kind == MediaUrlClassifier.MediaKind.MANIFEST_HLS) {
            handler.post { finish(candidate) }
        }
    }

    private fun finish(candidate: StreamCandidate?) {
        if (finished) return
        finished = true
        handler.removeCallbacks(muteTick)
        handler.removeCallbacks(scanTick)
        handler.removeCallbacks(timeout)
        val best = candidate
            ?: synchronized(candidates) { StreamCandidateSelector.selectBest(candidates) }
        val callback = onResult
        onResult = {}
        destroy()
        if (best == null) Log.w(TAG, "no stream named by the page")
        callback(best?.let { PageStream(it.url, it.headers) })
    }

    fun cancel() {
        finished = true
        handler.removeCallbacks(muteTick)
        handler.removeCallbacks(scanTick)
        handler.removeCallbacks(timeout)
        onResult = {}
        destroy()
    }

    private fun destroy() {
        val view = webView ?: return
        webView = null
        try {
            host?.removeView(view)
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "web view teardown: ${e.message}")
        }
        host = null
    }

    private companion object {
        const val TAG = "HiddenStreamBrowser"
        const val TIMEOUT_MS = 20_000L
        const val MUTE_MS = 400L
        const val SCAN_MS = 2_000L
        const val BRIDGE = "NovaStream"
    }
}
