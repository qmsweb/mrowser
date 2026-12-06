package com.nova.browser.channels

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nova.browser.stream.MediaUrlClassifier
import com.nova.browser.web.DesktopUserAgent

/**
 * Resolves a watch page into a stream URL by playing it in an offscreen WebView and watching what
 * it requests.
 *
 * A page like `dailymotion.com/video/<id>` mints a signed manifest URL for the session that loads
 * it, and its CDN refuses the same URL from a colder client. Loading the page's embed and taking
 * the manifest it asks for reproduces the browser exactly — the same cookies, the same
 * User-Agent, the same request order — which is the path the browser itself already plays.
 *
 * The WebView is never attached (its size is set directly), it is muted the moment it starts, and
 * it is torn down as soon as a stream is named or the clock runs out.
 */
class HiddenStreamBrowser(private val context: Context) {

    private var webView: WebView? = null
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

    /** Starts the page; [onResult] is called once with a stream URL, or null. Main thread. */
    @SuppressLint("SetJavaScriptEnabled")
    fun resolve(pageUrl: String, timeoutMs: Long = TIMEOUT_MS, onResult: (String?) -> Unit) {
        cancel()
        this.onResult = onResult
        finished = false
        fallback = null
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
            }
            // Laid out but never attached: the page must believe it is on a screen to start.
            measure(
                View.MeasureSpec.makeMeasureSpec(SCREEN_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(SCREEN_H, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, SCREEN_W, SCREEN_H)
        }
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
        handler.removeCallbacks(timeout)
        onResult = {}
        destroy()
    }

    private fun destroy() {
        val view = webView ?: return
        webView = null
        try {
            (view.parent as? ViewGroup)?.removeView(view)
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "web view teardown: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "HiddenStreamBrowser"
        const val TIMEOUT_MS = 25_000L
        const val MUTE_MS = 400L
        const val SCREEN_W = 1280
        const val SCREEN_H = 720
    }
}
