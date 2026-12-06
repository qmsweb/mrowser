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
import com.nova.browser.web.DesktopUserAgent

/**
 * Resolves a watch page into a stream URL by playing it in a WebView and watching what it requests.
 *
 * A page like `dailymotion.com/video/<id>` mints a signed manifest URL for the session that loads
 * it, and its CDN refuses that URL from a colder client. Loading the page and taking the manifest
 * it asks for reproduces the browser exactly — the same cookies, the same User-Agent, the same
 * request order — which is the path the browser itself already plays.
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

    @Volatile
    private var fallback: String? = null
    private var onResult: (String?) -> Unit = {}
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
            owner.offer(url)
        }
    }

    /**
     * Loads [pageUrl] under everything else in [parent] and calls [onResult] once with a stream URL
     * or null. Main thread only.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun resolve(
        pageUrl: String,
        parent: ViewGroup,
        timeoutMs: Long = TIMEOUT_MS,
        onResult: (String?) -> Unit
    ) {
        cancel()
        this.onResult = onResult
        finished = false
        fallback = null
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
                    request?.url?.toString()?.let { offer(it) }
                    return null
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
    private fun offer(url: String) {
        if (finished) return
        when (MediaUrlClassifier.classify(url)) {
            MediaUrlClassifier.MediaKind.MANIFEST_HLS -> handler.post { finish(url) }
            MediaUrlClassifier.MediaKind.MANIFEST_DASH,
            MediaUrlClassifier.MediaKind.PROGRESSIVE -> if (fallback == null) fallback = url
            else -> Unit
        }
    }

    private fun finish(url: String?) {
        if (finished) return
        finished = true
        handler.removeCallbacks(muteTick)
        handler.removeCallbacks(scanTick)
        handler.removeCallbacks(timeout)
        val answer = url ?: fallback
        val callback = onResult
        onResult = {}
        destroy()
        if (answer == null) Log.w(TAG, "no stream named by the page")
        callback(answer)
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
