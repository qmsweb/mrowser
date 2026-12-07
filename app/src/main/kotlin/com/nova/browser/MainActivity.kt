package com.nova.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.nova.browser.adblock.AdBlocker
import com.nova.browser.catalog.Channel
import com.nova.browser.catalog.ChannelFetcher
import com.nova.browser.catalog.ChannelRepository
import com.nova.browser.catalog.ChannelStore
import com.nova.browser.catalog.ScheduleStore
import com.nova.browser.channels.ChannelActivity
import com.nova.browser.channels.ChannelsView
import com.nova.browser.catalog.CatalogFetcher
import com.nova.browser.catalog.CatalogRepository
import com.nova.browser.catalog.CatalogStore
import com.nova.browser.crash.CrashReport
import com.nova.browser.data.DefaultFavorites
import com.nova.browser.data.DocumentPicker
import com.nova.browser.data.Favorite
import com.nova.browser.data.FavoritesBackup
import com.nova.browser.data.FavoritesBackupFile
import com.nova.browser.data.HistoryEntry
import com.nova.browser.data.JsonFavoritesStore
import com.nova.browser.data.JsonHistoryStore
import com.nova.browser.data.JsonSettingsStore
import com.nova.browser.data.PageWatch
import com.nova.browser.data.SettingsStore
import com.nova.browser.data.WatchEntry
import com.nova.browser.data.WatchStore
import com.nova.browser.download.ChipText
import com.nova.browser.download.DownloadConfirmDialog
import com.nova.browser.download.DownloadFileName
import com.nova.browser.download.DownloadOfferGate
import com.nova.browser.download.DownloadRequest
import com.nova.browser.download.DownloadRunner
import com.nova.browser.download.DownloadSpec
import com.nova.browser.download.DownloadText
import com.nova.browser.download.Downloader
import com.nova.browser.download.DownloadsButton
import com.nova.browser.download.DownloadsController
import com.nova.browser.download.DownloadsSnapshot
import com.nova.browser.download.DownloadsView
import com.nova.browser.download.JsonDownloadsStore
import com.nova.browser.handoff.HandoffController
import com.nova.browser.home.DestructiveButton
import com.nova.browser.home.FavoriteDialog
import com.nova.browser.home.HistoryView
import com.nova.browser.home.HomeView
import com.nova.browser.home.OverlayFocus
import com.nova.browser.home.SettingsView
import com.nova.browser.home.WatchView
import com.nova.browser.player.PlayerActivity
import com.nova.browser.remote.RemoteLink
import com.nova.browser.remote.RemoteLinkDialog
import com.nova.browser.remote.RemoteLinkHost
import com.nova.browser.stream.EmbedMediaScanner
import com.nova.browser.stream.MediaBridge
import com.nova.browser.stream.MediaHttpProbe
import com.nova.browser.stream.MediaProbe
import com.nova.browser.stream.PlaybackRequest
import com.nova.browser.stream.SniffingWebViewClient
import com.nova.browser.stream.StreamKey
import com.nova.browser.stream.StreamSniffer
import com.nova.browser.update.ByteSize
import com.nova.browser.update.JsonUpdateStore
import com.nova.browser.update.ReleaseFetcher
import com.nova.browser.update.UpdateController
import com.nova.browser.update.UpdateDialog
import com.nova.browser.ui.DimDialog
import com.nova.browser.ui.DimOverlay
import com.nova.browser.web.BrowserWebChromeClient
import com.nova.browser.web.ChromeController
import com.nova.browser.web.CursorController
import com.nova.browser.web.CursorLayout
import com.nova.browser.web.DesktopUserAgent
import com.nova.browser.web.ErrorNavigation
import com.nova.browser.web.ExternalIntentLauncher
import com.nova.browser.web.IncomingUrl
import com.nova.browser.web.MainFrameUrl
import com.nova.browser.web.AutoRetry
import com.nova.browser.web.PageError
import com.nova.browser.web.PageErrorKind
import com.nova.browser.web.PageErrorView
import com.nova.browser.web.PageLoad
import com.nova.browser.web.PageLoadEvent
import com.nova.browser.web.PageLoadEvents
import com.nova.browser.web.PageLoadState
import com.nova.browser.web.PageMenu
import com.nova.browser.web.PageVideoJs
import com.nova.browser.web.PageZoom
import com.nova.browser.web.RegistrableDomain
import com.nova.browser.web.SiteSettings
import com.nova.browser.web.UrlDisplay
import com.nova.browser.web.UrlHost
import com.nova.browser.web.UrlNormalizer
import com.nova.browser.web.UserAgentSwitch

class MainActivity : Activity() {

    private lateinit var layout: CursorLayout
    private lateinit var webView: WebView
    private lateinit var urlInput: EditText
    private lateinit var chrome: ChromeController
    private lateinit var chromeClient: BrowserWebChromeClient
    private lateinit var sniffer: StreamSniffer
    private lateinit var adBlocker: AdBlocker
    private lateinit var playChip: TextView
    private lateinit var favoriteButton: ImageButton
    private lateinit var adBlockButton: View
    private lateinit var adBlockIcon: ImageView
    private lateinit var adBlockCount: TextView
    private lateinit var homeView: HomeView
    private lateinit var favorites: JsonFavoritesStore
    private lateinit var history: JsonHistoryStore
    private lateinit var historyView: HistoryView
    private lateinit var watchView: WatchView
    private lateinit var settings: JsonSettingsStore
    private lateinit var settingsView: SettingsView
    private lateinit var channelsView: ChannelsView
    private lateinit var sideRail: View
    private lateinit var pageErrorView: PageErrorView
    private lateinit var externalLinks: ExternalIntentLauncher
    private lateinit var updates: UpdateController
    private lateinit var updateIo: ExecutorService
    private lateinit var catalog: CatalogRepository
    private lateinit var catalogIo: ExecutorService
    private lateinit var downloads: DownloadsController
    private lateinit var downloadChip: View
    private lateinit var downloadChipLabel: TextView
    private lateinit var downloadChipTrailing: TextView
    private lateinit var downloadsView: DownloadsView
    private lateinit var downloadsButton: DownloadsButton
    private lateinit var pageMenu: PageMenu
    private lateinit var mediaBridge: MediaBridge

    // Extensionless-URL probing (MediaHttpProbe): one batch per page, off the UI thread.
    private val httpProbe = MediaHttpProbe()
    private val embedScanner = EmbedMediaScanner()
    private val probeSeen: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private var probeToken = 0

    /** The on-screen controls for the page's own player (pagePlayback / HTML5 fullscreen). */
    private lateinit var pageControls: LinearLayout
    private lateinit var pageToggleButton: Button
    private lateinit var pageBack10Button: Button
    private lateinit var pageExitButton: Button
    private lateinit var pageDimButton: Button
    private lateinit var pageDimOverlay: DimOverlay

    /** The page's own video is playing (per the JS poll), and the last value that poll reported. */
    private var pageVideoPlaying = false
    private var lastPageProgress: PageWatch.Progress? = null
    private var lastPageProgressUrl: String? = null
    /** Polling runs only while the browser is in front (onResume..onStop). */
    private var pageProbeActive = false

    /** A continue-watching row for a page video waiting for that page to load so it can seek. */
    private var pendingPageSeek: PageSeek? = null

    private data class PageSeek(val url: String, val positionMs: Long, val deadlineMs: Long)

    /** The last poll, so the chip can be redrawn when an overlay closes or the done line ends. */
    private var lastDownloads: DownloadsSnapshot? = null

    /** "Downloaded · name" or "Download failed · name", shown for [CHIP_DONE_MS] after one ends. */
    private var downloadDone: ChipText? = null
    private val downloadDoneEnd = Runnable {
        downloadDone = null
        refreshDownloadChip()
    }

    /** The download confirm on screen, if any: one at a time, so a page cannot stack prompts. */
    private var downloadConfirm: AlertDialog? = null

    /** The send-from-phone dialog, while it is on screen. */
    private var remoteDialog: Dialog? = null

    /** After a Cancel, the same page cannot bring the confirm back: see [DownloadOfferGate]. */
    private val downloadOffers = DownloadOfferGate()

    /** One outstanding storage-permission ask at a time; see ensureStoragePermission. */
    private var pendingStoragePermission: ((Boolean) -> Unit)? = null

    /** True when history was opened from the home overlay (BACK returns to home);
     *  false when opened from the chrome bar mid-browse (BACK returns to the page). */
    private var historyFromHome = false

    /** The same for the Downloads page: opened from home's pill, or from the bar or the chip. */
    private var downloadsFromHome = false

    /** The same for the continue-watching list: opened from home's pill or from the bar. */
    private var watchFromHome = false

    /** True while [showPageUrl] itself is writing the field, so the edit watcher can tell
     *  the page's URL apart from the user typing over it. */
    private var showingPageUrl = false

    /** Set when a page is opened from home; clears the back-stack on its first load. */
    private var clearHistoryOnLoad = false
    /** The player handed the stream back to the page: keep it, and keep the play chip/cursor out
     *  of the video until the user navigates again. */
    private var pagePlayback = false
    /** The stream this page's player was last launched for, so its own refresh is not a new channel. */
    private var lastHandoffKey: String? = null
    /** A stream announced before this time is ignored: the page's own player resumes for a moment. */
    private var suppressAutoOpenUntil = 0L
    private lateinit var handoff: HandoffController
    private lateinit var webClient: SniffingWebViewClient
    private val uiHandler = Handler(Looper.getMainLooper())
    private var channelsFromHome = true
    private lateinit var channelRepo: ChannelRepository
    private var channelsIo: ExecutorService? = null

    private val chipHideRunnable = Runnable { playChip.visibility = View.GONE }
    private val pageControlsHideRunnable = Runnable { hidePageControls() }

    /**
     * The one poll behind both the page-player progress and continue-watching. It also decides
     * whether the dim overlay may show, so a paused/closing video takes the dimming with it.
     */
    private val pageProbeTick = object : Runnable {
        override fun run() {
            if (!pageProbeActive || isDestroyed || webViewGone) return
            val url = webView.url
            if (!PageWatch.isPage(url) || homeView.visibility == View.VISIBLE) {
                pageVideoPlaying = false
                lastPageProgress = null
                applyPageDim()
                schedulePageProbe(PageWatch.IDLE_POLL_MS)
                return
            }
            val pageUrl = url ?: return
            val pageNavigation = navigation
            webView.evaluateJavascript(PageVideoJs.progress()) { result ->
                if (isDestroyed || webViewGone) return@evaluateJavascript
                if (pageNavigation != navigation) {
                    // A page change while the script was in flight: its answer belongs to the old
                    // document, and the probe simply starts again on the new one.
                    schedulePageProbe(PageWatch.IDLE_POLL_MS)
                    return@evaluateJavascript
                }
                val progress = PageWatch.parseEvaluated(result)
                pageVideoPlaying = progress?.playing == true
                if (progress != null) {
                    lastPageProgress = progress
                    lastPageProgressUrl = pageUrl
                    applyPageWatch(pageUrl, progress)
                } else {
                    // A page with no video (yet) is not a reason to forget a saved position.
                    lastPageProgress = null
                }
                applyPageDim()
                val pagePlayerActive = pageVideoPlaying || pagePlayback ||
                    (::chromeClient.isInitialized && chromeClient.isFullscreen)
                schedulePageProbe(if (pagePlayerActive) PageWatch.PLAYING_POLL_MS else PageWatch.IDLE_POLL_MS)
            }
        }
    }

    /** Retries [PageVideoJs.seekTo] until the replayed page has a video with metadata. */
    private val pageSeekTick = object : Runnable {
        override fun run() = seekPendingPage()
    }

    private lateinit var loadingLine: View
    private var loadState = PageLoadState()
    /** Ends a load that never reports an end (a download, a same-document navigation). */
    private val loadTimeout = Runnable { applyLoad(PageLoadEvent.TimedOut) }

    /** What the error screen is showing, for Try again and Go back. */
    private var errorKind: PageErrorKind? = null

    /** Silent retries of a failed main-frame load; see [AutoRetry]. Reset by a load that lands. */
    private var retryAttempts = 0
    private var retryUrl: String? = null
    private var errorUrl: String? = null
    /** The failed load never committed (a refused certificate); see [ErrorNavigation]. */
    private var errorNeverCommitted = false
    /** Latched when the screen is shown; see [ErrorNavigation.Facts.freshTab]. */
    private var errorFromFreshTab = false
    /** Times focus was taken back from the page for the screen now showing; see onCreate. */
    private var errorFocusReseats = 0

    /** The URL the last [PageLoadEvent.Started] began, so its own later `onPageStarted` (at
     *  commit, for a clicked link) continues the line instead of restarting it. */
    private var startedUrl: String? = null

    /** A main-frame 4xx/5xx waiting for its page to finish; see [scheduleEmptyPageCheck]. */
    private var httpErrorUrl: String? = null
    private var httpErrorStatus = 0
    private var httpErrorAction = PageError.HttpErrorAction.IGNORE
    private var emptyPageCheck: Runnable? = null

    /**
     * When a 5xx auto-retry was scheduled. Chromium reports that same response twice — as an HTTP
     * error and then as `ERR_HTTP_RESPONSE_CODE_FAILURE` — so the net-error half is ignored while
     * the retry is in flight; it expires rather than being cleared, because the two reports can
     * arrive in either order around `onPageStarted`.
     */
    private var httpRetryUntilMs = 0L

    /** Bumped by every navigation start, so a late empty-page answer for an old page is dropped. */
    private var navigation = 0

    /** The renderer died and the WebView was destroyed; nothing may touch it until [recreate]. */
    private var webViewGone = false

    /** The WebView's configured User-Agent, and the desktop one derived from it ([DesktopUserAgent]). */
    private lateinit var defaultUa: String
    private lateinit var desktopUa: String
    /** Which of the two the WebView is sending now. */
    private var uaDesktop = false
    /**
     * The guard against User-Agent reload loops. UI thread only (it is not thread-safe): it is
     * used from shouldOverrideUrlLoading, onPageStarted and the user's own actions, never from
     * shouldInterceptRequest. Reset only by a real user action — see [UserAgentSwitch].
     */
    private val uaSwitch = UserAgentSwitch()

    /** The WebView's page-load signals: the loading feedback and the error screen. */
    private val pageEvents = object : PageLoadEvents {
        override fun onStarting(url: String) {
            // Any new navigation ends the error screen and an empty-page check still pending.
            navigation++
            // The silent-retry budget belongs to one URL: moving elsewhere starts it over, while
            // the retries themselves (same URL) keep counting down and then show the error screen.
            if (url != retryUrl) {
                retryAttempts = 0
                retryUrl = null
            }
            cancelEmptyPageCheck()
            // onPageStarted can come at commit rather than at the start (Chromium does that for
            // some navigations), which is after onReceivedHttpError for that same response, so
            // only a different URL forgets the status. The page's finish consumes it either way.
            if (url != httpErrorUrl) {
                httpErrorUrl = null
                httpErrorStatus = 0
                httpErrorAction = PageError.HttpErrorAction.IGNORE
            }
            hidePageError()
            // about:blank (close tab, home) and other non-web URLs show no loading feedback here
            // (the app's own loads — openUrl, the bar's back/reload, Try again, Go back — apply
            // Started themselves and end through about:blank's finish all the same)
            if (isWebUrl(url)) {
                val again = MainFrameUrl.same(url, startedUrl)
                startedUrl = url
                applyLoad(if (again) PageLoadEvent.StartedAgain else PageLoadEvent.Started)
            }
        }

        override fun onCommitVisible(url: String) {
            applyLoad(PageLoadEvent.Committed)
            applyZoomFor(url)
            // The document exists here: a player script that runs before the load event (or a
            // CSP that only let the first injection through) is covered from this point on.
            injectMediaProbe()
        }

        override fun onMainFrameError(url: String, code: Int, description: String?) {
            // null: cancelled, not failed (our own ad cancel, a download, a scheme) — show nothing
            val kind = PageError.classify(code, description) ?: return
            // The net-error half of a 5xx whose retry is already scheduled (see
            // onMainFrameHttpError): the same response, reported twice.
            if (kind == PageErrorKind.SERVER && System.currentTimeMillis() < httpRetryUntilMs) return
            // A connection reset / empty response is the network, not the page: retry it silently
            // (see AutoRetry) instead of sending the user to Try again.
            if (AutoRetry.shouldRetry(kind, retryAttempts)) {
                val attempt = retryAttempts
                retryAttempts++
                retryUrl = url
                applyLoad(PageLoadEvent.StartedAgain)
                uiHandler.postDelayed({ autoRetryLoad(url) }, AutoRetry.delayMs(attempt))
                return
            }
            applyLoad(PageLoadEvent.Failed)
            showPageError(kind, url, PageError.codeLabel(description))
        }

        override fun onMainFrameSslError(url: String) {
            applyLoad(PageLoadEvent.Failed)
            // cancel() stops the load before it commits: the previous page stays current
            showPageError(
                PageErrorKind.NOT_SECURE, url, getString(R.string.page_error_code_certificate),
                neverCommitted = true
            )
        }

        override fun onMainFrameHttpError(url: String, status: Int, headers: Map<String, String>) {
            val action = PageError.httpErrorAction(status, headers)
            // A 5xx that came with no page at all is the origin (or its WAF) refusing this one
            // request: the site is up, and the same URL answers fine a moment later. Retry it
            // silently — two tries — instead of covering the page with "Server error". A 5xx that
            // did carry a body goes through the empty-page check as before.
            if (action == PageError.HttpErrorAction.SHOW &&
                AutoRetry.shouldRetryHttp(status, retryAttempts)
            ) {
                val attempt = retryAttempts
                retryAttempts++
                retryUrl = url
                httpRetryUntilMs = System.currentTimeMillis() + HTTP_RETRY_WINDOW_MS
                httpErrorUrl = null
                httpErrorStatus = 0
                httpErrorAction = PageError.HttpErrorAction.IGNORE
                applyLoad(PageLoadEvent.StartedAgain)
                uiHandler.postDelayed({ autoRetryLoad(url) }, AutoRetry.httpDelayMs(attempt))
                return
            }
            httpErrorUrl = url
            httpErrorStatus = status
            httpErrorAction = action
        }

        // The page the reload was for is still there, as it was: end the load as a finish (no
        // error screen) rather than leave the line and the ring up to the timeout.
        override fun onReloadNotResent() {
            applyLoad(PageLoadEvent.Finished)
        }

        /**
         * Keeps the app alive: the dead WebView is dropped (it must not be used again) and the
         * Activity is recreated with a fresh one, which shows Page crashed for [crashedUrl] and
         * loads nothing by itself — so a page that kills the renderer on load cannot loop.
         */
        override fun onRendererGone(crashed: Boolean): Boolean {
            crashedUrl = webView.url.orEmpty()
            rendererKilled = !crashed
            webViewGone = true
            if (::mediaBridge.isInitialized) mediaBridge.close()
            uiHandler.removeCallbacksAndMessages(null)
            emptyPageCheck = null
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
            recreate()
            return true
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val textResources = applicationContext.resources
        UiText.install { id, args ->
            if (args.isEmpty()) textResources.getString(id) else textResources.getString(id, *args)
        }
        setContentView(R.layout.activity_main)

        layout = findViewById(R.id.cursorLayout)
        webView = findViewById(R.id.webView)
        urlInput = findViewById(R.id.urlInput)
        playChip = findViewById(R.id.playChip)
        loadingLine = findViewById(R.id.loadingLine)
        downloadChip = findViewById(R.id.downloadChip)
        downloadChipLabel = findViewById(R.id.downloadChipLabel)
        downloadChipTrailing = findViewById(R.id.downloadChipTrailing)
        homeView = findViewById(R.id.homeView)
        historyView = findViewById(R.id.historyView)
        watchView = findViewById(R.id.watchView)
        settingsView = findViewById(R.id.settingsView)
        downloadsView = findViewById(R.id.downloadsView)
        channelsView = findViewById(R.id.channelsView)
        sideRail = findViewById(R.id.sideRail)
        pageErrorView = findViewById(R.id.pageErrorView)
        pageControls = findViewById(R.id.pageControls)
        pageToggleButton = findViewById(R.id.pageToggleButton)
        pageBack10Button = findViewById(R.id.pageBack10Button)
        pageExitButton = findViewById(R.id.pageExitButton)
        pageDimButton = findViewById(R.id.pageDimButton)
        pageDimOverlay = findViewById(R.id.pageDimOverlay)
        val bar = findViewById<View>(R.id.chromeBar)
        val backButton = findViewById<ImageButton>(R.id.backButton)
        val reloadButton = findViewById<ImageButton>(R.id.reloadButton)
        favoriteButton = findViewById(R.id.favoriteButton)
        adBlockButton = findViewById(R.id.adBlockButton)
        adBlockIcon = findViewById(R.id.adBlockIcon)
        adBlockCount = findViewById(R.id.adBlockCount)
        val homeButton = findViewById<ImageButton>(R.id.homeButton)
        val remoteButton = findViewById<ImageButton>(R.id.remoteButton)
        val historyButton = findViewById<ImageButton>(R.id.historyButton)
        val watchButton = findViewById<ImageButton>(R.id.watchButton)
        downloadsButton = findViewById(R.id.downloadsButton)
        val moreButton = findViewById<ImageButton>(R.id.moreButton)

        favorites = JsonFavoritesStore(File(filesDir, "favorites.json"))
        history = JsonHistoryStore(File(filesDir, "history.json"))
        settings = SettingsStore.of(this)
        seedDefaultFavorites()

        updateIo = Executors.newSingleThreadExecutor()
        updates = UpdateController(
            store = JsonUpdateStore(File(filesDir, "update.json")),
            installedVersion = installedVersion(),
            fetch = ReleaseFetcher::fetch,
            io = updateIo,
            main = { task -> runOnUiThread(task) },
            now = { System.currentTimeMillis() }
        )

        val channelExecutor = Executors.newSingleThreadExecutor()
        channelsIo = channelExecutor
        channelRepo = ChannelRepository(
            store = ChannelStore(File(filesDir, "channels.json")),
            schedules = ScheduleStore(File(cacheDir, "schedules")),
            fetch = ChannelFetcher::fetch,
            fetchUrl = ChannelFetcher::fetch,
            io = channelExecutor,
            main = { task -> runOnUiThread(task) },
            now = { System.currentTimeMillis() }
        )

        catalogIo = Executors.newSingleThreadExecutor()
        catalog = CatalogRepository(
            store = CatalogStore(File(filesDir, "catalog.json")),
            fetch = CatalogFetcher::fetch,
            io = catalogIo,
            main = { task -> runOnUiThread(task) },
            now = { System.currentTimeMillis() }
        )

        adBlocker = AdBlocker(
            blockAds = { settings.get().blockAds },
            blockPopups = { settings.get().blockPopups },
            allowedSites = { settings.get().adsAllowedOn },
            onCountChanged = { n -> showBlockedCount(n) }
        )
        adBlocker.load { resources.openRawResource(R.raw.blocklist) }
        // Extracted to its own method (rather than inlined here) so ART on API 23 (minSdk) does
        // not have to resolve ServiceWorkerController/ServiceWorkerClient while verifying
        // onCreate itself — those classes don't exist below API 24, and a method ART can't fully
        // resolve gets verified interpreted-with-checks instead of fast, which would otherwise
        // apply to the whole of onCreate.
        // Registered after the sniffer exists (below): a service worker's fetches must reach it
        // too, or a manifest a site loads through its worker is never seen.

        sniffer = StreamSniffer(
            userAgent = { webView.settings.userAgentString },
            onStreamAvailable = { key ->
                runOnUiThread {
                    showChip()
                    // Auto-open off: the chip is the way in, and only a user press may hand off.
                    if (!settings.get().autoOpenPlayer) return@runOnUiThread
                    // "Continue in page" keeps this page's own player in front; only a genuinely
                    // new stream (a channel switch) may open the player again, and not while the
                    // page's own variant/manifest refresh is still arriving.
                    if (pagePlayback && System.currentTimeMillis() >= suppressAutoOpenUntil && key != lastHandoffKey) {
                        pagePlayback = false
                    }
                    if (!pagePlayback) {
                        lastHandoffKey = sniffer.bestRequest()?.let { StreamKey.of(it.url) } ?: key
                        handoff.play()
                    }
                }
            },
            onCleared = { playChip.visibility = View.GONE },
            schedule = { delayMs, task -> uiHandler.postDelayed(task, delayMs) }
        )
        handoff = HandoffController(this, sniffer)
        // The script-detected path: the page's own fetch/XHR/video traffic reports here. Before
        // the first load, so a page that fetches its manifest immediately is still covered.
        mediaBridge = MediaBridge(sniffer)
        webView.addJavascriptInterface(mediaBridge, MediaProbe.BRIDGE)
        installDocumentStartProbe()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) registerServiceWorkerClient()

        // The QR page answers for as long as the app is open, not just while its dialog is: a
        // played link used to dismiss the dialog (onStop) and take the server down with it.
        RemoteLinkHost.start(
            onLink = { url ->
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) handleRemoteLink(url)
                }
            },
            favorites = { favorites.findAll().map { it.title to it.url } },
            assets = applicationContext.assets
        )

        externalLinks = ExternalIntentLauncher(
            context = this,
            onFallback = { url -> loadPage(url) },
            onNoApp = { Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show() }
        )

        webClient = SniffingWebViewClient(
            sniffer,
            adBlocker,
            onNavigate = { url ->
                updateUrlText(url)
                // A new document ends the page's own playback fallback; the next stream may be
                // this page's and should show its chip as usual.
                pagePlayback = false
                pageVideoPlaying = false
                lastPageProgress = null
                lastPageProgressUrl = null
                val waiting = pendingPageSeek
                if (waiting != null && !MainFrameUrl.same(url, waiting.url)) pendingPageSeek = null
                lastHandoffKey = null
                hidePageControls()
                applyPageDim()
                // onPageStarted: a new page may offer downloads again (a download never commits)
                downloadOffers.reset()
                pageMenu.onNavigate(url)
                switchUserAgentLate(url)
                // A probe batch belongs to the page that started it.
                probeToken++
                probeSeen.clear()
                if (::mediaBridge.isInitialized) mediaBridge.clearEmbeds()
                // Best effort: the new document may not exist yet. Commit and finish apply it again.
                applyZoomFor(url)
            },
            onLoaded = { url ->
                applyLoad(PageLoadEvent.Finished)
                applyZoomFor(url)
                refreshRail()
                if (isWebUrl(url)) {
                    injectMediaProbe()
                    // Sites that build their player a beat after the load event: the probe stays
                    // installed either way, this only covers a document that was replaced under it.
                    uiHandler.postDelayed({ injectMediaProbe() }, PROBE_LATE_DELAY_MS)
                    scheduleStreamProbe()
                    // A stream found while the chip was suppressed (the page's own player was in
                    // front) still deserves its chip once the page is back.
                    if (sniffer.hasStream()) showChip()
                }
                when (httpErrorAction) {
                    PageError.HttpErrorAction.IGNORE -> Unit
                    // no body: Chromium has put its own error page up, which no script can read
                    PageError.HttpErrorAction.SHOW -> if (pageErrorView.visibility != View.VISIBLE) {
                        showPageError(PageErrorKind.SERVER, url, getString(R.string.page_error_code_http, httpErrorStatus))
                    }
                    PageError.HttpErrorAction.CHECK_PAGE -> scheduleEmptyPageCheck(url, httpErrorStatus)
                }
                httpErrorUrl = null
                httpErrorStatus = 0
                httpErrorAction = PageError.HttpErrorAction.IGNORE
                recordHistory(url, webView.title)
                // Opening from home starts a fresh tab: drop any prior back-stack so
                // BACK at this page reaches root (close-tab) instead of walking old
                // pages / leftover about:blank entries from a previous tab.
                if (clearHistoryOnLoad) {
                    clearHistoryOnLoad = false
                    webView.clearHistory()
                }
                // The error page has committed (and a fresh tab's history is cleared) only now,
                // after the error was reported: bring Go back in line with what BACK will do.
                if (pageErrorView.visibility == View.VISIBLE) pageErrorView.setCanGoBack(canGoBackFromError())
                // A continue-watching page entry seeks only once its page has finished loading.
                maybeStartPendingPageSeek(url)
            },
            onExternalScheme = { url -> externalLinks.launch(url) },
            onNavigationBlocked = { Toast.makeText(this, R.string.navigation_blocked, Toast.LENGTH_SHORT).show() },
            pageEvents = pageEvents,
            userAgentGate = ::userAgentGate
        )
        webView.webViewClient = webClient
        chromeClient = BrowserWebChromeClient(
            activity = this,
            container = layout,
            onEnter = {
                pageMenu.dismiss(); chrome.dismiss(); playChip.visibility = View.GONE
                hidePageControls(); refreshDownloadChip(); refreshRail(); layout.invalidate()
                applyPageDim()
            },
            onExit = {
                hidePageControls(); refreshDownloadChip(); refreshRail(); layout.invalidate()
                applyPageDim()
            },
            onTitle = { url, title ->
                recordHistory(url, title)
                // The page's own name travels with the stream it hands off, so "continue
                // watching" can show a name rather than the page's address.
                sniffer.onPageTitle(url, title)
            },
            onPopupBlocked = { Toast.makeText(this, R.string.popup_blocked, Toast.LENGTH_SHORT).show() },
            isBlockedPopup = { url -> adBlocker.isBlockedPopup(url) },
            launchExternal = { url -> externalLinks.launch(url) },
            onProgress = { applyLoad(PageLoadEvent.Progress(it)) },
            beforeLoad = { url ->
                webClient.expectNavigation(url)
                // The relay loads the pop-up itself (no shouldOverrideUrlLoading): its agent now.
                applyUserAgent(wantsDesktop(url))
            }
        )
        webView.webChromeClient = chromeClient
        // A page only ever offers a file: nothing is saved until the user presses Download.
        webView.setDownloadListener { url, userAgent, disposition, mimeType, length ->
            onDownloadOffered(url, userAgent, disposition, mimeType, length)
        }
        downloads = DownloadsController(
            context = this,
            store = JsonDownloadsStore(File(filesDir, "downloads.json")),
            isPageOpen = { downloadsView.visibility == View.VISIBLE },
            onSnapshot = ::renderDownloads,
            handler = uiHandler
        )
        webView.settings.apply {
            // The stock WebView string marks itself as `; wv` on Android, which many
            // Cloudflare-fronted stream hosts refuse. Send a clean desktop Chrome UA instead;
            // the per-site desktop switch still derives its string from this one.
            userAgentString = DesktopUserAgent.CLEAN_CHROME
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // Route window.open / target="_blank" through onCreateWindow so it can be refused.
            // Left at the default false, the WebView silently loads the pop-up over the current
            // page instead, which is the behaviour being fixed.
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            loadWithOverviewMode = true
            useWideViewPort = true
            // Lock down file:// access (defaults to true on API 23-29): a malicious page
            // must not be able to read the app's private files via a file:// URL.
            allowFileAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            allowContentAccess = false
        }
        defaultUa = webView.settings.userAgentString
        desktopUa = DesktopUserAgent.from(defaultUa)
        uaDesktop = false

        chrome = ChromeController(bar, urlInput, webView)
        val cursor = CursorController(webView, { settings.get().cursorSpeed.multiplier }) { layout.invalidate() }
        layout.webView = webView
        layout.cursor = cursor
        layout.chrome = chrome
        layout.playChip = playChip
        layout.onChipClick = { playFromChip() }
        layout.downloadChip = downloadChip
        layout.onDownloadChipClick = { showDownloads(fromHome = false) }
        // The user's own click on the page may ask for a file again after a Cancel, and may switch
        // the User-Agent again (API 23 has no gesture flag to tell a click from a redirect).
        layout.onPageTap = {
            downloadOffers.reset()
            uaSwitch.onUserNavigation()
        }
        layout.onHistoryBack = { uaSwitch.onUserNavigation() }
        layout.onBack = { chromeClient.exitIfFullscreen() }
        layout.onExitPage = { confirmCloseTab() }
        // Refuse the reveal in fullscreen (the bar would sit under the video) and report
        // it, so the hold falls through to the normal BACK chain and exits fullscreen.
        layout.onLongBack = {
            if (chromeClient.isFullscreen) false
            else { chrome.requestReveal(atTop = true); true }
        }

        homeView.bind(
            repository = favorites,
            onOpen = { openUrl(it.url) },
            onSubmitUrl = { openUrl(it) },
            searchEngine = { settings.get().searchEngine },
            onEdit = { fav -> FavoriteDialog.show(this, favorites, fav) { url -> homeView.refresh(url) } },
            onHistory = { showHistory(fromHome = true) },
            onDownloads = { showDownloads(fromHome = true) },
            onUpdate = { release ->
                UpdateDialog.show(
                    this, release, ::ensureStoragePermission, ::openObtainium,
                    onEnqueued = { downloads.kick() }
                )
            },
            onQuickSite = { site -> openUrl(site.url) },
            onRemote = { showRemoteDialog() },
            onWatch = { showWatch(fromHome = true) }
        )
        // Straight from the cache, so the line is there on the first frame; then once more if
        // today's check turns something up. Once per process launch, not per home show.
        homeView.showUpdate(updates.cachedBanner())
        updates.checkIfDue { homeView.showUpdate(it) }
        historyView.bind(
            repository = history,
            onOpen = { openUrl(it) },
            onClear = { history.clear(); historyView.refresh() },
            onAddFavorite = { entry ->
                favorites.add(Favorite(entry.title, entry.url))
                Toast.makeText(this, R.string.add_favorite, Toast.LENGTH_SHORT).show()
            }
        )
        watchView.bind(
            repository = WatchStore.of(this),
            onPlay = { entry -> playWatchEntry(entry) },
            onRemove = { entry ->
                WatchStore.of(this).remove(entry.url)
                watchView.refresh()
            },
            onClear = {
                WatchStore.of(this).clear()
                watchView.refresh()
            },
            now = { System.currentTimeMillis() }
        )
        val downloadRunner = DownloadRunner(
            activity = this,
            downloads = downloads,
            play = handoff::play,
            // A retry asks with the agent its source page's site would get now (the file's own
            // URL when no page was recorded), not the current page's.
            userAgent = { url -> userAgentFor(url) },
            ensureStoragePermission = ::ensureStoragePermission
        )
        // Clear finished only hides rows, the files stay.
        downloadsView.bind(
            onPrimary = downloadRunner::primary,
            onOptions = downloadRunner::options,
            onClearFinished = { downloads.clearFinished() }
        )
        channelsView.bind { channel -> openChannel(channel) }
        val railHome = sideRail.findViewById<ImageButton>(R.id.railHomeButton)
        val railChannels = sideRail.findViewById<ImageButton>(R.id.railChannelsButton)
        val railSettings = sideRail.findViewById<ImageButton>(R.id.railSettingsButton)
        railHome.setOnClickListener { closeToHome() }
        railChannels.setOnClickListener { showChannels(fromHome = false) }
        railSettings.setOnClickListener { showSettings() }
        settingsView.bind(settings) { adBlocker.list }
        settingsView.bindFavorites(onExport = ::exportFavorites, onImport = ::importFavorites)
        settingsView.bindUpdate(installedVersion(), ::manualUpdateCheck)
        pageErrorView.bind(onRetry = ::retryFromError, onBack = ::backFromError, onHome = ::closeToHome)
        // Focus that drops onto the page while the error screen owns it (the WebView took it back
        // after a certificate error from home, on the TV) is put back at once, rather than
        // costing the user a swallowed keypress in dispatchKeyEvent's recovery.
        // Capped per screen, so a page that keeps grabbing focus cannot ping-pong with it.
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (webViewGone || zoneOf(newFocus) != OverlayFocus.Zone.PAGE) return@addOnGlobalFocusChangeListener
            if (!errorScreenOwnsFocus() || errorFocusReseats >= MAX_ERROR_FOCUS_RESEATS) return@addOnGlobalFocusChangeListener
            errorFocusReseats++
            pageErrorView.post { if (errorScreenOwnsFocus()) pageErrorView.restoreFocus() }
        }

        layout.post { cursor.center(webView.width, webView.height) }
        // The crash report waits for the layout, so its dialog is not started over a blank window.
        layout.post { maybeShowCrashReport() }

        backButton.setOnClickListener {
            if (webView.canGoBack()) {
                startLoad(null)
                goBackByUser()
            }
            chrome.onInteracted()
        }
        reloadButton.setOnClickListener {
            reloadPage()
            chrome.onInteracted()
        }
        homeButton.setOnClickListener { showHome() }
        remoteButton.setOnClickListener { showRemoteDialog() }
        historyButton.setOnClickListener { showHistory(fromHome = false) }
        watchButton.setOnClickListener { showWatch(fromHome = false) }
        downloadsButton.setOnClickListener { showDownloads(fromHome = false) }
        // Below the bar's right end; sources are read live from the sniffer, and both site
        // choices are read live and stored per registrable domain.
        pageMenu = PageMenu(
            anchor = bar,
            sourcesFor = { sniffer.allPlayable() },
            onSource = { request ->
                lastHandoffKey = StreamKey.of(request.url)
                handoff.playSelected(request)
            },
            desktopFor = { site ->
                val s = settings.get()
                SiteSettings.wantsDesktop(site, s.desktopByDefault, s.desktopOverride)
            },
            zoomFor = { site -> SiteSettings.zoomFor(settings.get().zoomBySite, site) },
            onDesktop = { site, desktop ->
                val s = settings.get()
                settings.update(s.copy(desktopOverride = SiteSettings.withDesktop(s.desktopOverride, site, desktop, s.desktopByDefault)))
                reloadForUserAgent()
            },
            onZoom = { site, percent ->
                val s = settings.get()
                settings.update(s.copy(zoomBySite = SiteSettings.withZoom(s.zoomBySite, site, percent)))
                // CSS zoom on the live page: no reload.
                applyZoom(percent)
            }
        )
        moreButton.setOnClickListener {
            val site = SiteSettings.site(webView.url)
            if (site == null) Toast.makeText(this, R.string.page_menu_no_page, Toast.LENGTH_SHORT).show()
            else pageMenu.show(site)
        }
        pageToggleButton.setOnClickListener {
            if (webViewGone || isDestroyed) return@setOnClickListener
            webView.evaluateJavascript(PageVideoJs.toggle()) { result ->
                if (!isDestroyed && !webViewGone) updatePageToggleLabel(pageVideoState(result))
            }
            showPageControls()
        }
        pageBack10Button.setOnClickListener {
            if (!webViewGone && !isDestroyed) {
                webView.evaluateJavascript(PageVideoJs.seekBy(-10), null)
            }
            showPageControls()
        }
        pageExitButton.setOnClickListener { exitPagePlayback() }
        pageDimButton.setOnClickListener {
            DimDialog.show(this, settings.get().dimPercent) { value ->
                settings.update(settings.get().copy(dimPercent = value))
                applyPageDim()
            }
            showPageControls()
        }
        favoriteButton.setOnClickListener {
            toggleCurrentFavorite()
            chrome.onInteracted()
        }
        adBlockButton.setOnClickListener {
            toggleAdsForSite()
            chrome.onInteracted()
        }
        // The field sits mid-bar now, so LEFT/RIGHT must leave it rather than walk the caret
        // through the whole URL first. Typing happens in the IME, which takes the D-pad itself.
        urlInput.setOnKeyListener { v, keyCode, event ->
            val direction = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
                else -> return@setOnKeyListener false
            }
            if (event.action == KeyEvent.ACTION_DOWN) v.focusSearch(direction)?.requestFocus()
            true
        }
        // The first edit turns the page's URL into the user's own text: plain, and no lock.
        urlInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable) {
                if (showingPageUrl) return
                s.getSpans(0, s.length, ForegroundColorSpan::class.java).forEach { s.removeSpan(it) }
                urlInput.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
            }
        })
        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                UrlNormalizer.resolve(urlInput.text.toString(), settings.get().searchEngine)?.let { openUrl(it) }
                true
            } else {
                false
            }
        }

        // Launched by another app's link (mrowser is a registered browser), or from the
        // launcher / TV home row. Only the former has a page to go to.
        val link = IncomingUrl.fromViewIntent(intent?.action, intent?.dataString)
        val crashed = crashedUrl
        val killed = rendererKilled
        crashedUrl = null
        rendererKilled = false
        when {
            // Recreated after the renderer died: say so and load nothing — not even the launch
            // link, which may be the very page that crashed — until the user picks Try again.
            crashed != null && isWebUrl(crashed) -> {
                hideAllOverlays() // home starts VISIBLE, and the screen would come up under it
                showPageError(PageErrorKind.CRASHED, crashed, "", rendererKilled = killed)
            }
            crashed != null -> showHome()
            link != null -> openUrl(link)
            else -> showHome()
        }
    }

    /** A link from another app while mrowser is already running. `singleTask` sends it here
     *  instead of stacking a second browser, so the running page just navigates. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        IncomingUrl.fromViewIntent(intent?.action, intent?.dataString)?.let { openUrl(it) }
    }

    /**
     * Shows the fatal exception [NovaApp] wrote to `last-crash.txt` since the last process died, so
     * it can be copied and sent. One prompt per process; closing keeps the file for later, deleting
     * removes it.
     */
    private fun maybeShowCrashReport() {
        if (crashReportPrompted || isFinishing || isDestroyed) return
        val file = File(filesDir, CrashReport.FILE_NAME)
        if (!file.isFile) return
        val report = runCatching { file.readText() }.getOrNull()
        if (report.isNullOrBlank()) return
        crashReportPrompted = true
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val text = TextView(this).apply {
            setText(report)
            setTextIsSelectable(true)
            setPadding(pad, pad / 2, pad, pad / 2)
            textSize = 13f
        }
        val scroll = ScrollView(this).apply {
            addView(text)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (320 * density).toInt()
            )
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.crash_report_title)
            .setView(scroll)
            .setPositiveButton(R.string.crash_report_copy) { _, _ ->
                val clipboard = getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(
                    ClipData.newPlainText(getString(R.string.crash_report_title), report)
                )
                Toast.makeText(this, R.string.crash_report_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.crash_report_delete) { _, _ -> file.delete() }
            .setNeutralButton(R.string.crash_report_close, null)
            .show()
    }

    /** Show exactly one overlay at a time: a second VISIBLE overlay steals window-global
     *  D-pad focus (focus search can't move past it), so every transition hides all five
     *  first, then the caller shows the one it wants (or none, for openUrl). The address bar
     *  goes too: left up under an overlay, its buttons sit in the same focus search — the
     *  capsule's right-hand cluster is level with home's History, watch and settings buttons, so
     *  RIGHT from home's address field jumped behind the overlay and got pulled back. */
    private fun hideAllOverlays() {
        pageMenu.dismiss()
        chrome.dismiss()
        hidePageControls()
        homeView.hide()
        historyView.hide()
        watchView.hide()
        downloadsView.hide()
        channelsView.hide()
        settingsView.hide()
        pageErrorView.hide()
        refreshDownloadChip()
        refreshRail()
        if (::settings.isInitialized) applyPageDim()
    }

    /** The error screen is up with no overlay over it: D-pad focus belongs on it ([OverlayFocus]). */
    private fun errorScreenOwnsFocus(): Boolean = OverlayFocus.recoveryTarget(
        settingsVisible = settingsView.visibility == View.VISIBLE,
        historyVisible = historyView.visibility == View.VISIBLE,
        watchVisible = watchView.visibility == View.VISIBLE,
        downloadsVisible = downloadsView.visibility == View.VISIBLE,
        channelsVisible = channelsView.visibility == View.VISIBLE,
        homeVisible = homeView.visibility == View.VISIBLE,
        errorVisible = pageErrorView.visibility == View.VISIBLE,
        focus = focusZone()
    ) == OverlayFocus.Zone.ERROR

    private fun overlayVisible(): Boolean = homeView.visibility == View.VISIBLE ||
        historyView.visibility == View.VISIBLE || watchView.visibility == View.VISIBLE ||
        downloadsView.visibility == View.VISIBLE || channelsView.visibility == View.VISIBLE ||
        settingsView.visibility == View.VISIBLE

    /**
     * The rail is the app's own chrome — home, channels, settings — so it is on screen in every
     * state, overlays included; it only steps aside for HTML5 fullscreen video, which needs the
     * whole panel.
     */
    private fun refreshRail() {
        val fullscreen = ::chromeClient.isInitialized && chromeClient.isFullscreen
        sideRail.visibility = if (fullscreen) View.GONE else View.VISIBLE
        // Fullscreen video gets the whole panel back; the rest of the time the page starts where
        // the rail ends, so nothing is drawn underneath it.
        val inset = if (fullscreen) 0 else resources.getDimensionPixelSize(R.dimen.side_rail_width)
        val params = layout.layoutParams as ViewGroup.MarginLayoutParams
        if (params.marginStart != inset) {
            params.marginStart = inset
            layout.layoutParams = params
        }
    }

    private fun isWebUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    /**
     * The error screen for [url]. Under an overlay (a load that failed while history was open
     * over the page) it comes up without taking focus; closing the overlay hands it over.
     * [neverCommitted]: the load was cancelled before it committed (a refused certificate), so
     * the page it was started from is still current — see [ErrorNavigation].
     */
    private fun showPageError(
        kind: PageErrorKind,
        url: String,
        code: String,
        neverCommitted: Boolean = false,
        rendererKilled: Boolean = false,
    ) {
        errorKind = kind
        errorUrl = url
        errorNeverCommitted = neverCommitted
        errorFromFreshTab = ErrorNavigation.isFreshTab(clearHistoryOnLoad, webView.url)
        errorFocusReseats = 0
        // The capsule lives in CursorLayout, under this screen, and would stay in focus search.
        // The page menu goes with it (a Desktop toggle's reload may fail behind it).
        pageMenu.dismiss()
        chrome.dismiss()
        pageErrorView.show(
            kind, url, code, canGoBackFromError(),
            mayTakeFocus = { !overlayVisible() },
            rendererKilled = rendererKilled
        )
        refreshDownloadChip()
        refreshRail()
        applyPageDim()
    }

    /** Re-issues a load [AutoRetry] decided to retry, unless the WebView went away meanwhile. */
    private fun autoRetryLoad(url: String) {
        if (isDestroyed || webViewGone || isFinishing) return
        if (retryUrl != url) return
        webClient.expectNavigation(url)
        webView.loadUrl(url)
    }

    private fun hidePageError() {
        if (pageErrorView.visibility != View.VISIBLE) return
        val hadFocus = pageErrorView.hasFocus()
        pageErrorView.hide()
        refreshDownloadChip()
        refreshRail()
        if (hadFocus) layout.requestFocus()
    }

    /** The WebView as it is now, for the pure [ErrorNavigation]. */
    private fun errorFacts(failedUrl: String) = ErrorNavigation.Facts(
        neverCommitted = errorNeverCommitted,
        freshTab = errorFromFreshTab,
        currentUrl = webView.url,
        failedUrl = failedUrl,
        canGoBack = webView.canGoBack()
    )

    /** Go back is offered only when it leads somewhere other than home; see [ErrorNavigation.back]. */
    private fun canGoBackFromError(): Boolean =
        errorUrl?.let { ErrorNavigation.showGoBack(errorFacts(it)) } ?: false

    /** Try again: a crash reloads into the fresh WebView; otherwise the failed URL again, by
     *  `reload()` only when it is the committed entry on screen ([ErrorNavigation.retry]). */
    private fun retryFromError() {
        val url = errorUrl ?: return
        if (errorKind == PageErrorKind.CRASHED) {
            openUrl(url)
            return
        }
        val retry = ErrorNavigation.retry(errorFacts(url))
        hidePageError()
        when (retry) {
            ErrorNavigation.Retry.RELOAD -> reloadPage(url)
            ErrorNavigation.Retry.LOAD_FAILED_URL -> loadPage(url)
        }
    }

    /** Go back (and BACK on the error screen): uncover the page a refused load left in place,
     *  else the previous page, or home with nowhere to go back to ([ErrorNavigation.back]). */
    private fun backFromError() {
        val url = errorUrl
        val back = if (url == null) ErrorNavigation.Back.HOME else ErrorNavigation.back(errorFacts(url))
        when (back) {
            ErrorNavigation.Back.UNCOVER -> {
                hidePageError()
                layout.requestFocus()
            }
            ErrorNavigation.Back.GO_BACK -> {
                hidePageError()
                startLoad(null)
                goBackByUser()
            }
            ErrorNavigation.Back.HOME -> closeToHome()
        }
    }

    /**
     * An HTTP error page is often the site's own, and that is left alone: only a page that shows
     * nothing gets the error screen. Checked a second after it finished, since an app shell
     * served with a 4xx status is still empty at the finish and fills in from script, and it
     * has to be empty at [PageError.EMPTY_CHECKS] checks a second apart (one showing only a CSS
     * spinner at the first check is not covered). Any new navigation, and onDestroy, cancels it.
     */
    private fun scheduleEmptyPageCheck(url: String, status: Int, pass: Int = 1) {
        cancelEmptyPageCheck()
        val nav = navigation
        val check = Runnable {
            emptyPageCheck = null
            if (webViewGone || pageErrorView.visibility == View.VISIBLE) return@Runnable
            webView.evaluateJavascript(PageError.EMPTY_PAGE_SCRIPT) { result ->
                if (isDestroyed || webViewGone || nav != navigation || pageErrorView.visibility == View.VISIBLE) {
                    return@evaluateJavascript
                }
                when (PageError.emptyVerdict(pass, result)) {
                    PageError.EmptyVerdict.NOT_EMPTY -> Unit
                    PageError.EmptyVerdict.CHECK_AGAIN -> scheduleEmptyPageCheck(url, status, pass + 1)
                    // A 5xx that rendered nothing at all: retry it silently while the budget
                    // allows (the edge is refusing this one request, not the site), and only then
                    // show Server error.
                    PageError.EmptyVerdict.EMPTY -> if (AutoRetry.shouldRetryHttp(status, retryAttempts)) {
                        val attempt = retryAttempts
                        retryAttempts++
                        retryUrl = url
                        httpRetryUntilMs = System.currentTimeMillis() + HTTP_RETRY_WINDOW_MS
                        applyLoad(PageLoadEvent.StartedAgain)
                        uiHandler.postDelayed({ autoRetryLoad(url) }, AutoRetry.httpDelayMs(attempt))
                    } else {
                        showPageError(PageErrorKind.SERVER, url, getString(R.string.page_error_code_http, status))
                    }
                }
            }
        }
        emptyPageCheck = check
        uiHandler.postDelayed(check, EMPTY_PAGE_CHECK_MS)
    }

    private fun cancelEmptyPageCheck() {
        emptyPageCheck?.let { uiHandler.removeCallbacks(it) }
        emptyPageCheck = null
    }

    private fun openUrl(url: String) {
        pagePlayback = false
        pageVideoPlaying = false
        lastHandoffKey = null
        layout.showCursor()
        hideAllOverlays()
        layout.requestFocus()
        clearHistoryOnLoad = true
        adBlocker.onUserNavigation()
        uaSwitch.onUserNavigation()
        // The user's own navigation to a file link is never held back by a decline on the last page.
        downloadOffers.reset()
        loadPage(url)
        chrome.onPageInteracted()
        showNavHintOnce()
        refreshRail()
    }

    /**
     * Every app-initiated `loadUrl` of a web page goes through here: the client is told which URL
     * is coming (so a refused certificate on it is the main frame's, whenever `onPageStarted`
     * arrives — see [SniffingWebViewClient.expectNavigation]) and the loading feedback starts.
     */
    private fun loadPage(url: String) {
        webClient.expectNavigation(url)
        // The agent is in place before the request: setting it never reloads, so no guard is
        // needed here.
        applyUserAgent(wantsDesktop(url))
        startLoad(url)
        webView.loadUrl(url)
    }

    /** Every app-initiated reload: as [loadPage], with the agent the page's site wants now. */
    private fun reloadPage(url: String? = webView.url) {
        pagePlayback = false
        pageVideoPlaying = false
        hidePageControls()
        layout.showCursor()
        if (url != null) webClient.expectNavigation(url)
        applyUserAgent(wantsDesktop(url))
        startLoad(url)
        webView.reload()
    }

    /** Desktop or mobile for [url]'s site, read live; a null or non-web URL gets the default. */
    private fun wantsDesktop(url: String?): Boolean {
        val s = settings.get()
        return SiteSettings.wantsDesktop(SiteSettings.site(url), s.desktopByDefault, s.desktopOverride)
    }

    private fun userAgentFor(url: String?): String = if (wantsDesktop(url)) desktopUa else defaultUa

    /** Switches the WebView's agent; it applies to requests from now on and reloads nothing. */
    private fun applyUserAgent(desktop: Boolean) {
        if (desktop == uaDesktop || webViewGone) return
        webView.settings.userAgentString = if (desktop) desktopUa else defaultUa
        uaDesktop = desktop
    }

    /**
     * shouldOverrideUrlLoading's say on a top-level navigation (a click, a script, a redirect):
     * when its site wants the other agent, cancel it and load it again with that agent — once
     * per site until the next user navigation ([UserAgentSwitch]), so a ping-pong cannot loop.
     */
    private fun userAgentGate(url: String, userGesture: Boolean): Boolean {
        if (userGesture) uaSwitch.onUserNavigation()
        val want = wantsDesktop(url)
        if (!uaSwitch.decide(SiteSettings.site(url), uaDesktop, want)) return false
        applyUserAgent(want)
        // Not from inside shouldOverrideUrlLoading itself; loadPage starts the loading line and
        // tells the client the URL, so a certificate error on it still shows the error screen.
        uiHandler.post { if (!webViewGone) loadPage(url) }
        return true
    }

    /**
     * The safety net, at onPageStarted: a load the gate never saw (back/forward, a POST, a
     * pop-up) went out with the wrong agent. Reload it with the right one, under the same guard.
     */
    private fun switchUserAgentLate(url: String) {
        val want = wantsDesktop(url)
        if (!uaSwitch.decide(SiteSettings.site(url), uaDesktop, want)) return
        applyUserAgent(want)
        uiHandler.post { if (!webViewGone) reloadPage(url) }
    }

    /**
     * The user's BACK (the bar's Back, the error screen's Go back; the page's BACK resets through
     * [CursorLayout.onHistoryBack]): a user navigation, so the guard starts over — else the
     * history entry it lands on keeps the agent of the page it left, the switch for its site
     * having been spent on the way forward. One reset per press keeps it bounded.
     */
    private fun goBackByUser() {
        uaSwitch.onUserNavigation()
        webView.goBack()
    }

    /** The page menu's Desktop site toggle: the user's own action, so the guard starts over. */
    private fun reloadForUserAgent() {
        uaSwitch.onUserNavigation()
        adBlocker.onUserNavigation()
        reloadPage()
    }

    /** CSS zoom on the root element ([PageZoom]): re-applied per page, never reloads. */
    private fun applyZoom(percent: Int) {
        if (webViewGone) return
        webView.evaluateJavascript(PageZoom.script(PageZoom.snap(percent)), null)
    }

    private fun applyZoomFor(url: String) {
        applyZoom(SiteSettings.zoomFor(settings.get().zoomBySite, SiteSettings.site(url)))
    }

    /** Starts the loading feedback for a load the app begins; [url] is where it goes, if known. */
    private fun startLoad(url: String?) {
        startedUrl = url
        applyLoad(PageLoadEvent.Started)
    }

    /**
     * Folds [event] into [loadState] (the pure [PageLoad.reduce]) and applies it: the top line
     * follows `progress` while loading and fills then fades when the load ends, the cursor
     * ring follows `cursorBusy`. The timeout is armed on every Started and whenever the state
     * turns from idle to loading (a Progress can open the line too), and dropped when loading
     * stops, so nothing stays on screen without one.
     */
    private fun applyLoad(event: PageLoadEvent) {
        val wasLoading = loadState.loading
        loadState = PageLoad.reduce(loadState, event)
        val s = loadState
        if (s.loading) {
            if (event is PageLoadEvent.Started || !wasLoading) {
                uiHandler.removeCallbacks(loadTimeout)
                uiHandler.postDelayed(loadTimeout, PageLoad.TIMEOUT_MS)
            }
            loadingLine.animate().cancel()
            loadingLine.pivotX = 0f
            loadingLine.scaleX = s.progress / 100f
            loadingLine.alpha = 1f
            loadingLine.visibility = View.VISIBLE
        } else {
            uiHandler.removeCallbacks(loadTimeout)
            // Only a line that is fully up starts its fade: one already fading keeps going (a
            // second end event, Failed then Finished, must not restart it).
            if (loadingLine.visibility == View.VISIBLE && loadingLine.alpha == 1f) {
                loadingLine.animate().scaleX(1f).alpha(0f).setDuration(LINE_FADE_MS).withEndAction {
                    // a new load may have begun while this one faded out
                    if (!loadState.loading) loadingLine.visibility = View.GONE
                }
            }
        }
        layout.busy = s.cursorBusy
    }

    /** One-time nudge: the chrome bar has no MENU key to summon it on most TV remotes. */
    private fun showNavHintOnce() {
        if (settings.get().navHintShown) return
        settings.update(settings.get().copy(navHintShown = true))
        Toast.makeText(this, R.string.nav_hint, Toast.LENGTH_LONG).show()
    }

    private fun showHome() {
        hideAllOverlays()
        homeView.show()
        loadCatalog()
        refreshDownloadChip()
        refreshRail()
    }

    /** Quick sites: cached list at once, then a background refresh at most once an hour. */
    private fun loadCatalog() {
        catalog.load { cached ->
            if (isFinishing || isDestroyed) return@load
            homeView.showQuickSites(cached?.sites.orEmpty())
        }
    }

    /** The channels overlay: the mock lineup, fetched from GitHub, cached on disk. */
    private fun showChannels(fromHome: Boolean = true) {
        channelsFromHome = fromHome
        hideAllOverlays()
        channelsView.show()
        channelRepo.load { list -> showLineup(list?.channels.orEmpty()) }
        // Opening this page is the user asking for the newest lineup: refresh past a short
        // throttle, so a newly published channel is not hidden for the rest of the hour.
        if (System.currentTimeMillis() - channelRepo.lastRefreshAt() > REFRESH_ON_OPEN_MS) {
            channelRepo.refreshNow { list -> showLineup(list?.channels.orEmpty()) }
        }
        refreshDownloadChip()
    }

    private fun showLineup(list: List<Channel>) {
        if (isFinishing || isDestroyed) return
        channelsView.render(list)
        channelsView.showStatus(lineupStatus(list.size))
    }

    /**
     * What the page says about its own list: how many channels and how old they are. A failed
     * refresh is named rather than hidden — a stale tile is otherwise indistinguishable from a
     * channel that was deleted.
     */
    private fun lineupStatus(count: Int): String {
        val at = channelRepo.lastRefreshAt()
        if (at <= 0L) return getString(R.string.channels_status_never, count)
        val time = android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(at))
        return if (channelRepo.lastFetchFailed()) {
            getString(R.string.channels_status_stale, count, time)
        } else {
            getString(R.string.channels_status_fresh, count, time)
        }
    }

    /** A tile was chosen: its own activity plays the channel by the wall clock. */
    private fun openChannel(channel: Channel) {
        startActivity(
            android.content.Intent(this, ChannelActivity::class.java)
                .putExtra(ChannelActivity.EXTRA_CHANNEL_ID, channel.id)
        )
    }

    private fun showSettings() {
        hideAllOverlays()
        settingsView.show()
        refreshDownloadChip()
    }

    /** The QR dialog: a phone sends a link to the TV over the LAN. */
    private fun showRemoteDialog() {
        remoteDialog?.dismiss()
        remoteDialog = RemoteLinkDialog.show(this)
    }

    /** A link from the phone: direct media opens in the player, anything else in the page. */
    private fun handleRemoteLink(raw: String) {
        val url = RemoteLink.clean(raw)
        if (url == null) {
            Toast.makeText(this, R.string.remote_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        when (RemoteLink.target(url)) {
            RemoteLink.Target.PLAYER -> {
                handoff.play(
                    PlaybackRequest(
                        url,
                        mapOf("User-Agent" to webView.settings.userAgentString),
                        emptyList(),
                        url
                    )
                )
                Toast.makeText(this, R.string.remote_playing, Toast.LENGTH_SHORT).show()
            }
            RemoteLink.Target.PAGE -> {
                openUrl(url)
                Toast.makeText(this, R.string.remote_opening, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showHistory(fromHome: Boolean) {
        historyFromHome = fromHome
        hideAllOverlays()
        historyView.show()
        refreshDownloadChip()
    }

    /** The continue-watching list; [fromHome] decides where BACK returns, as for History. */
    private fun showWatch(fromHome: Boolean) {
        watchFromHome = fromHome
        hideAllOverlays()
        watchView.show()
        refreshDownloadChip()
    }

    /**
     * Replay a saved stream exactly as the player opened it (headers, subtitles and all) at the
     * position it was left. The result comes back through [onActivityResult], which refreshes the
     * list so the row moves to its new position — or disappears once it is finished.
     */
    private fun playWatchEntry(entry: WatchEntry) {
        if (entry.page) {
            // The video lives inside that page: open it in the browser and seek once loaded.
            pendingPageSeek = PageSeek(
                url = entry.url,
                positionMs = entry.positionMs,
                deadlineMs = System.currentTimeMillis() + PageWatch.SEEK_TIMEOUT_MS
            )
            openUrl(entry.url)
            return
        }
        val intent = Intent(this, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_REQUEST, entry.requestJson)
            .putExtra(PlayerActivity.EXTRA_START_MS, entry.positionMs)
        startActivityForResult(intent, HandoffController.REQ_PLAYER)
    }

    /** The Downloads page; [fromHome] decides where BACK returns, as for History. */
    private fun showDownloads(fromHome: Boolean) {
        downloadsFromHome = fromHome
        hideAllOverlays()
        // The last poll first, so the page is never blank while a failed query keeps it.
        lastDownloads?.let { downloadsView.render(it.rows) }
        downloadsView.show()
        // Polls now, and every second while the page is open (isPageOpen).
        downloads.kick()
        refreshDownloadChip()
    }

    // --------------------------------------------------- page video: watch + dimming

    private fun schedulePageProbe(delayMs: Long) {
        uiHandler.removeCallbacks(pageProbeTick)
        uiHandler.postDelayed(pageProbeTick, delayMs)
    }

    /**
     * Records, refreshes or removes the page-video continue-watching row. A page URL is a valid
     * key: the native player's entries are keyed by the stream URL, so the two coexist.
     */
    private fun applyPageWatch(url: String, progress: PageWatch.Progress) {
        val watch = WatchStore.of(this)
        when {
            PageWatch.shouldRecord(progress, url) -> {
                val title = progress.title.ifBlank { webView.title.orEmpty() }.ifBlank { url }
                watch.record(PageWatch.entry(url, progress, title, System.currentTimeMillis()))
            }
            PageWatch.shouldRemove(progress, url) -> {
                // Only this page's own row: never erase a native-player entry that happens to
                // share the URL.
                val existing = watch.findAll().firstOrNull { it.url == url }
                if (existing?.page == true) watch.remove(url)
            }
        }
    }

    /** Writes the last poll before the browser leaves the screen (a handoff, Home, the launcher). */
    private fun flushPageWatch() {
        val progress = lastPageProgress ?: return
        val url = lastPageProgressUrl ?: return
        if (homeView.visibility == View.VISIBLE) return
        applyPageWatch(url, progress)
    }

    /**
     * The page's video is the only thing dimmed on this surface: the page controls, the paper
     * chips and the overlays must stay readable, and the level only applies while it plays.
     */
    private fun applyPageDim() {
        if (!::pageDimOverlay.isInitialized || !::settings.isInitialized) return
        val level = settings.get().dimPercent
        val fullscreen = ::chromeClient.isInitialized && chromeClient.isFullscreen
        val playing = pageVideoPlaying || pagePlayback || fullscreen
        val show = level > 0 && playing && !overlayVisible() && pageErrorView.visibility != View.VISIBLE
        pageDimOverlay.apply(if (show) level else 0)
    }

    private fun maybeStartPendingPageSeek(url: String) {
        val pending = pendingPageSeek ?: return
        if (!MainFrameUrl.same(url, pending.url)) return
        uiHandler.removeCallbacks(pageSeekTick)
        seekPendingPage()
    }

    /** One seek attempt: "ok" ends it, "wait"/"none" retries until the deadline. */
    private fun seekPendingPage() {
        val pending = pendingPageSeek ?: return
        if (isDestroyed || webViewGone || System.currentTimeMillis() > pending.deadlineMs ||
            !MainFrameUrl.same(webView.url, pending.url)
        ) {
            pendingPageSeek = null
            return
        }
        webView.evaluateJavascript(PageVideoJs.seekTo(pending.positionMs)) { result ->
            if (isDestroyed || webViewGone) {
                pendingPageSeek = null
                return@evaluateJavascript
            }
            if (pageVideoState(result) == "ok") {
                pendingPageSeek = null
                return@evaluateJavascript
            }
            uiHandler.removeCallbacks(pageSeekTick)
            uiHandler.postDelayed(pageSeekTick, PageWatch.SEEK_RETRY_MS)
        }
    }

    /** First launch only: write the shipped starter favorites. Guarded by a persisted
     *  flag rather than an is-empty check — a user who deletes them must not get them
     *  back. Existing installs have no flag in settings.json, so they seed once on upgrade.
     *  Added in reverse: FavoritesOps.add prepends, so seeding back-to-front leaves the
     *  grid in DefaultFavorites.ALL order. */
    private fun seedDefaultFavorites() {
        if (settings.get().seeded) return
        DefaultFavorites.ALL.asReversed().forEach { favorites.add(it) }
        settings.update(settings.get().copy(seeded = true))
    }

    /** Empty when it cannot be read, which VersionCompare treats as unknown — so, no banner. */
    private fun installedVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }

    /**
     * Storage is free from API 29; below it the user is asked once, and only because they tapped
     * Download. The dialog stays ignorant of request codes — it just gets a yes or a no.
     */
    private fun ensureStoragePermission(onResult: (Boolean) -> Unit) {
        if (Downloader.hasStoragePermission(this)) {
            onResult(true)
            return
        }
        pendingStoragePermission = onResult
        requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), REQ_STORAGE)
    }

    /** Issue #48: a fixed file in Downloads, no picker — see [FavoritesBackupFile]. */
    private fun exportFavorites() {
        ensureStoragePermission { granted ->
            if (!granted) {
                Toast.makeText(this, R.string.export_favorites_denied, Toast.LENGTH_LONG).show()
                return@ensureStoragePermission
            }
            val items = favorites.findAll()
            val path = FavoritesBackupFile.export(this, FavoritesBackup.toJson(items))
            val message = if (path != null) {
                getString(R.string.export_favorites_done, items.size, path)
            } else {
                getString(R.string.export_favorites_failed)
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    /** The system picker, opened in Downloads; the file comes back in [onActivityResult]. */
    @Suppress("DEPRECATION")
    private fun importFavorites() {
        val intent = FavoritesBackupFile.pickIntent()
        // Some TV boxes ship no DocumentsUI at all, and Android TV ones resolve the intent to a
        // framework stub instead — see DocumentPicker.
        if (!DocumentPicker.isUsable(intent.resolveActivity(packageManager)?.packageName)) {
            showNoPicker()
            return
        }
        try {
            startActivityForResult(intent, REQ_IMPORT_FAVORITES)
        } catch (e: ActivityNotFoundException) {
            showNoPicker()
        }
    }

    /**
     * The Settings row: check GitHub now, skipping the daily throttle. The user is told which of
     * the three answers it is — update available, already current, or GitHub unreachable — because
     * a silent nothing would look like a broken button.
     */
    private fun manualUpdateCheck() {
        Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show()
        updates.checkNow { release, checked ->
            if (isFinishing || isDestroyed) return@checkNow
            when {
                !checked -> Toast.makeText(this, R.string.update_check_failed, Toast.LENGTH_LONG).show()
                release == null -> Toast.makeText(
                    this, getString(R.string.update_none, installedVersion()), Toast.LENGTH_LONG
                ).show()
                else -> UpdateDialog.show(
                    this, release, ::ensureStoragePermission, ::openObtainium,
                    onEnqueued = { downloads.kick() }
                )
            }
        }
    }

    private fun showNoPicker() {
        AlertDialog.Builder(this)
            .setTitle(R.string.import_favorites_no_picker_title)
            .setMessage(getString(R.string.import_favorites_no_picker, FavoritesBackup.FILE_NAME))
            .setPositiveButton(R.string.close, null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == HandoffController.REQ_PLAYER) {
            // The player recorded (or cleared) this stream's position on the way out.
            watchView.refresh()
            // "Continue in page": nothing was cancelled in the browser — the page the WebView
            // paused is still there. Resume it (onResume does that) and keep the chip and cursor
            // off the video so the page's own player is unobstructed.
            if (data?.getBooleanExtra(PlayerActivity.EXTRA_RESUME_PAGE, false) == true) {
                pagePlayback = true
                applyPageDim()
                // The page's own player is about to resume; its variant/manifest refresh must not
                // be mistaken for a new channel and steal the screen back within a few seconds.
                suppressAutoOpenUntil = System.currentTimeMillis() + PAGE_PLAYBACK_SUPPRESS_MS
                hidePagePlaybackOverlays()
                // The site's player is now the only UI on screen: show the controls once, focused,
                // so the user discovers pause/seek/exit before the auto-hide.
                showPageControls(focusToggle = true)
                return
            }
            // The player failed before it ever played (a 403, a dead CDN) and the page is still
            // the page. Release the announced key so the same best stream may be announced
            // again; the cooldown in StreamSniffer still keeps retries from hammering it.
            if (resultCode == RESULT_CANCELED) {
                val key = lastHandoffKey
                val best = sniffer.bestRequest()?.url?.let { StreamKey.of(it) }
                if (key != null && best == key) sniffer.releaseAnnouncement(key)
            }
            return
        }
        if (requestCode != REQ_IMPORT_FAVORITES) return
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        importFrom(uri)
    }

    private fun hidePagePlaybackOverlays() {
        uiHandler.removeCallbacks(chipHideRunnable)
        playChip.visibility = View.GONE
        layout.hideCursor()
    }

    /**
     * The on-screen controls for the page's own player. Summoned by any D-pad/MENU press while
     * pagePlayback or HTML5 fullscreen is active, and after returning from the player with
     * "continue in page". They take focus only on demand ([focusToggle]): a D-pad press merely
     * reveals the bar so the cursor still reaches the site's own player, while hiding returns
     * focus to the page if the bar had it, so BACK keeps its normal chain.
     */
    private fun showPageControls(focusToggle: Boolean = false) {
        if (webViewGone || isDestroyed) return
        pageControls.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        pageControls.visibility = View.VISIBLE
        refreshPageControls()
        if (focusToggle) {
            pageToggleButton.requestFocus()
            // Before the first layout pass requestFocus can no-op; try again once it is posted.
            pageControls.post {
                if (pageControls.visibility == View.VISIBLE && !pageControls.hasFocus()) {
                    pageToggleButton.requestFocus()
                }
            }
        }
        uiHandler.removeCallbacks(pageControlsHideRunnable)
        uiHandler.postDelayed(pageControlsHideRunnable, PAGE_CONTROLS_TIMEOUT_MS)
    }

    private fun hidePageControls() {
        uiHandler.removeCallbacks(pageControlsHideRunnable)
        if (!::pageControls.isInitialized || pageControls.visibility != View.VISIBLE) return
        val hadFocus = pageControls.hasFocus()
        pageControls.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        pageControls.visibility = View.GONE
        // BACK must reach CursorLayout (fullscreen exit / history / close-tab), not a focus
        // target that has just disappeared.
        if (hadFocus && !webViewGone && !overlayVisible()) layout.requestFocus()
    }

    /** Keeps the toggle's label in step with the page's own player. */
    private fun refreshPageControls() {
        if (webViewGone || isDestroyed || !::pageToggleButton.isInitialized) return
        webView.evaluateJavascript(PageVideoJs.state()) { result ->
            if (isDestroyed || webViewGone) return@evaluateJavascript
            updatePageToggleLabel(pageVideoState(result))
        }
    }

    /** evaluateJavascript hands a string back JSON-quoted ("playing"). */
    private fun pageVideoState(result: String?): String? = result?.trim()?.trim('"')

    private fun updatePageToggleLabel(state: String?) {
        pageToggleButton.setText(
            if (state == "playing") R.string.page_control_pause else R.string.page_control_play
        )
    }

    /**
     * The on-screen Exit: leave HTML5 fullscreen if that is what is up, else drop the site's
     * player fallback and hand the normal browser back (cursor, chrome bar, page chips).
     */
    private fun exitPagePlayback() {
        if (chromeClient.isFullscreen) {
            chromeClient.exitIfFullscreen()
            hidePageControls()
            return
        }
        pagePlayback = false
        applyPageDim()
        refreshPageControls()
        hidePageControls()
        layout.showCursor()
        chrome.requestReveal(atTop = true)
        refreshDownloadChip()
    }

    /**
     * Read [uri] off the main thread — promptly, while the picker's grant is live — then merge.
     * Malformed, empty or unreadable all leave the favorites exactly as they were.
     */
    private fun importFrom(uri: Uri) {
        Thread {
            val text = FavoritesBackupFile.read(this, uri)
            runOnUiThread { if (!isDestroyed) onImportRead(text) }
        }.start()
    }

    private fun onImportRead(text: String?) {
        val parsed = text?.let { FavoritesBackup.parse(it) }
        if (parsed == null || parsed.favorites.isEmpty()) {
            val problem = when {
                text == null -> R.string.import_favorites_unreadable
                parsed == null -> R.string.import_favorites_invalid
                else -> R.string.import_favorites_empty
            }
            Toast.makeText(this, problem, Toast.LENGTH_LONG).show()
            return
        }
        val capped = FavoritesBackup.capNew(favorites.findAll(), parsed.favorites)
        val summary = FavoritesBackup.summarize(favorites.findAll(), capped.favorites)
        favorites.addAll(capped.favorites)
        homeView.refresh()
        val fromHtml = parsed.source == FavoritesBackup.Source.BOOKMARKS_HTML
        // One short line: Android 12+ cuts a text toast at two lines, so a capped import says
        // what was left out instead of the done message plus an appended sentence.
        val message = when {
            capped.leftOut > 0 -> getString(
                if (fromHtml) R.string.import_bookmarks_capped else R.string.import_favorites_capped,
                summary.added, capped.leftOut
            )
            parsed.skipped == 0 -> getString(
                if (fromHtml) R.string.import_bookmarks_done else R.string.import_favorites_done,
                summary.added, summary.alreadyPresent
            )
            else -> getString(
                if (fromHtml) R.string.import_bookmarks_done_skipped else R.string.import_favorites_done_skipped,
                summary.added, summary.alreadyPresent, parsed.skipped
            )
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    /** Obtainium is the one route that ends the update problem for good; the README says so too. */
    private fun openObtainium() {
        ExternalIntentLauncher(
            context = this,
            onFallback = { url -> openUrl(url) },
            // Without Obtainium installed this says what it is and where to get it, and stops
            // there. It deliberately does NOT offer to open Obtainium's release page here: the
            // user would still have to pick the right APK out of its assets, download it and
            // install it by hand, which is no easier than the update this dialog is offering.
            onNoApp = {
                AlertDialog.Builder(this)
                    .setTitle(R.string.obtainium_title)
                    .setMessage(getString(R.string.obtainium_message, OBTAINIUM_URL))
                    .setPositiveButton(R.string.close, null)
                    .show()
            }
        ).launch(OBTAINIUM_ADD_URL)
    }

    private fun recordHistory(url: String, title: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val label = title?.takeIf { it.isNotBlank() } ?: (Uri.parse(url).host ?: url)
        history.record(HistoryEntry(label, url, System.currentTimeMillis()))
    }

    private fun updateUrlText(url: String) {
        showPageUrl(url)
        updateFavoriteIcon()
        updateShieldIcon()
    }

    /**
     * The current page in the address pill: host white, the rest grey, and for https a lock
     * in place of the scheme. What the field holds still submits to the same page — see
     * [UrlDisplay]. Anything that is not an http(s) URL is shown as it is.
     */
    private fun showPageUrl(url: String) {
        val parts = UrlDisplay.of(url)
        val text = SpannableString(parts?.text ?: url)
        if (parts != null) {
            val dim = getColor(R.color.text_dim)
            val hostStart = parts.lead.length
            val hostEnd = hostStart + parts.host.length
            if (hostStart > 0) text.setSpan(ForegroundColorSpan(dim), 0, hostStart, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(getColor(R.color.on_surface)), hostStart, hostEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (hostEnd < text.length) text.setSpan(ForegroundColorSpan(dim), hostEnd, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        showingPageUrl = true
        urlInput.setText(text)
        showingPageUrl = false
        val lock = if (parts?.secure == true) R.drawable.ic_lock else 0
        urlInput.setCompoundDrawablesRelativeWithIntrinsicBounds(lock, 0, 0, 0)
    }

    /**
     * The page offered a file (`Content-Disposition: attachment`, or a type the WebView cannot
     * show). Runs on the UI thread. Nothing is saved until the user presses Download in the
     * confirm dialog — a page can never start a download by itself.
     */
    private fun onDownloadOffered(url: String, userAgent: String?, disposition: String?, mimeType: String?, length: Long) {
        // The click's load became a download, and no finish will come: end the ring now rather
        // than at the timeout. Only that load's: a download a script fires while some other page
        // is loading leaves that page's line alone. A redirect to the file is no miss — each hop
        // goes through shouldOverrideUrlLoading (API 24+), which moves startedUrl along; where one
        // does not, the ring ends at its timeout as before.
        if (MainFrameUrl.same(url, startedUrl)) {
            applyLoad(PageLoadEvent.Failed)
            // A navigation the gate re-issued with the other agent and that became a download
            // never commits, so the page that stays would keep that agent: give it its own back
            // (the listener's [userAgent], the one the file was asked with, goes with the file).
            // Only for this load — a script's download during another load leaves its agent be.
            applyUserAgent(wantsDesktop(webView.url))
        }
        // A video file sent as an attachment was also seen as a request; the player must not
        // open on it 1.5s later.
        sniffer.onDownload(url)
        if (!DownloadRequest.isSupported(url)) {
            Toast.makeText(this, R.string.download_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        if (downloadConfirm?.isShowing == true) return
        val ticket = when (val verdict = downloadOffers.offer()) {
            is DownloadOfferGate.Verdict.Offer -> verdict.ticket
            is DownloadOfferGate.Verdict.Blocked -> {
                if (verdict.notify) Toast.makeText(this, R.string.download_repeat_blocked, Toast.LENGTH_SHORT).show()
                return
            }
        }
        val cleanMime = DownloadFileName.cleanMime(mimeType)
        val name = DownloadFileName.sanitize(URLUtil.guessFileName(url, disposition, cleanMime))
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = cleanMime ?: ext.takeIf { it.isNotEmpty() }?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        val size = ByteSize.format(length).ifBlank { getString(R.string.download_unknown_size) }
        val host = UrlHost.of(url) ?: url
        // The page as it was when the file was offered: the Referer, and the row's source.
        val pageUrl = webView.url
        downloadConfirm = DownloadConfirmDialog.show(this, name, size, host, onDecline = { downloadOffers.declined(ticket) }) {
            ensureStoragePermission { granted ->
                if (!granted) {
                    Toast.makeText(this, R.string.download_storage_denied, Toast.LENGTH_LONG).show()
                    return@ensureStoragePermission
                }
                val headers = DownloadRequest.headers(CookieManager.getInstance().getCookie(url), userAgent, pageUrl, url)
                val id = downloads.start(DownloadSpec(url, name, mime, headers), pageUrl)
                if (id == null) Toast.makeText(this, R.string.download_failed_to_start, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** One poll's result: a download that just finished or failed says so for a moment, else the summary. */
    private fun renderDownloads(s: DownloadsSnapshot) {
        lastDownloads = s
        val active = s.summary.active > 0
        downloadsButton.setRing(active, s.summary.percent)
        homeView.showDownloadsActive(active)
        if (downloadsView.visibility == View.VISIBLE) downloadsView.render(s.rows)
        DownloadText.chipEnded(s.finished, s.failed)?.let {
            downloadDone = it
            uiHandler.removeCallbacks(downloadDoneEnd)
            uiHandler.postDelayed(downloadDoneEnd, CHIP_DONE_MS)
        }
        refreshDownloadChip()
    }

    /**
     * The download chip shows only over the page: not under an overlay or the error screen, and
     * not in HTML5 fullscreen, where it would sit on the video. The player is its own Activity.
     */
    private fun refreshDownloadChip() {
        val text = downloadDone ?: lastDownloads?.let { DownloadText.chip(it.summary) }
        val onPage = !overlayVisible() && pageErrorView.visibility != View.VISIBLE &&
            !(::chromeClient.isInitialized && chromeClient.isFullscreen)
        if (text == null || !onPage) {
            downloadChip.visibility = View.GONE
            return
        }
        downloadChipLabel.text = text.label
        downloadChipTrailing.text = text.trailing
        downloadChipTrailing.visibility = if (text.trailing == null) View.GONE else View.VISIBLE
        downloadChip.visibility = View.VISIBLE
    }

    private fun showChip() {
        if (pagePlayback) return
        playChip.visibility = View.VISIBLE
        uiHandler.removeCallbacks(chipHideRunnable)
        uiHandler.postDelayed(chipHideRunnable, CHIP_TIMEOUT_MS)
    }

    /**
     * The user pressed the play chip. Normally that is the handoff; with no candidate known
     * (the chip is stale, or the page built its player after the load event) inject the probe
     * once more and give it a moment to report before handing off.
     */
    private fun playFromChip() {
        val request = sniffer.bestRequest()
        if (request == null) {
            // The page feeds a MediaSource and nothing fetchable was found: the stream exists
            // only inside the page's own player, so say so instead of failing silently.
            if (sniffer.usesMse()) {
                Toast.makeText(this, R.string.stream_plays_in_page, Toast.LENGTH_LONG).show()
                return
            }
            injectMediaProbe()
            uiHandler.postDelayed({
                if (!isDestroyed && !webViewGone) handoff.play()
            }, PROBE_RETRY_DELAY_MS)
            return
        }
        lastHandoffKey = StreamKey.of(request.url)
        handoff.play()
    }

    /** Injects [MediaProbe] into the current document; its own guard makes a repeat a no-op. */
    private fun injectMediaProbe() {
        if (isDestroyed || webViewGone) return
        webView.evaluateJavascript(MediaProbe.script(), null)
    }

    /**
     * Install [MediaProbe] before any of the document's own scripts run, so a player that builds
     * itself during parsing (long before `onPageFinished`, and often before `onPageCommitVisible`)
     * is covered. `addDocumentStartJavaScript` also bypasses CSP, which `evaluateJavascript`
     * cannot; the injected copy keeps its own `__novaProbe` guard, so the late injections that
     * remain as a fallback for older WebViews are no-ops.
     */
    private fun installDocumentStartProbe() {
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
            WebViewCompat.addDocumentStartJavaScript(webView, MediaProbe.script(), setOf("*"))
        } catch (e: Throwable) {
            // A WebView provider without the feature: the load-time injections still run.
            Log.w(TAG, "document-start media probe unavailable", e)
        }
    }

    /**
     * Probes the page's extensionless URLs once it has finished and shown no stream of its own.
     * A modern CDN serves a manifest from `/hls/8f3c…?token=…` — no extension to classify and no
     * Content-Type on the request — so neither the network sniffer nor the page probe can name
     * it. Bounded to [MediaProbePolicy.MAX_PROBES] URLs per page, each probed once, off the UI
     * thread, and dropped if the page changed in the meantime.
     */
    private fun scheduleStreamProbe() {
        val token = ++probeToken
        if (!isWebUrl(webView.url.orEmpty())) return
        uiHandler.postDelayed({
            if (!probeAlive(token) || sniffer.hasStream()) return@postDelayed
            // Ask the live DOM what the page already knows: a player list in its JSON, a config
            // built after the last sweep, and the embed each unopened server sits behind.
            webView.evaluateJavascript(HARVEST_SCRIPT, null)
            uiHandler.postDelayed({ afterHarvest(token) }, HARVEST_GRACE_MS)
        }, STREAM_PROBE_DELAY_MS)
    }

    private fun afterHarvest(token: Int) {
        if (!probeAlive(token)) return
        if (sniffer.hasStream()) {
            showChip()
            return
        }
        // Nothing playable yet: read the player pages this one lists but never opened, then probe
        // whatever extensionless URLs the page requested. Both run off the UI thread.
        val embeds = if (::mediaBridge.isInitialized) mediaBridge.embedUrls() else emptyList()
        if (embeds.isNotEmpty()) scanEmbeds(embeds, token)
        val batch = sniffer.suspectRequests().filter { probeSeen.add(it.url) }
        if (batch.isNotEmpty()) probeBatch(batch, token)
    }

    private fun probeAlive(token: Int): Boolean = !isDestroyed && !webViewGone && token == probeToken

    /**
     * Fetches the page's embed pages and keeps whatever streams they name. This is what makes a
     * site with several servers work without touching one: each server's `iframe` is a URL, and
     * its HTML carries the stream the player would have requested had the user clicked it.
     */
    private fun scanEmbeds(embeds: List<String>, token: Int) {
        val pool = Executors.newSingleThreadExecutor()
        pool.execute {
            val found = try {
                embedScanner.scan(embeds) { url -> sniffer.embedHeaders(url) }
            } catch (e: Exception) {
                Log.d(TAG, "embed scan failed", e)
                emptyList()
            }
            if (found.isEmpty()) return@execute
            uiHandler.post {
                if (!probeAlive(token)) return@post
                found.forEach { sniffer.onEmbedStream(it.url, it.kind, it.referer) }
                showChip()
            }
        }
        pool.shutdown()
    }

    private fun probeBatch(batch: List<PlaybackRequest>, token: Int) {
        val pool = Executors.newFixedThreadPool(minOf(batch.size, PROBE_THREADS))
        batch.forEach { request ->
            pool.execute {
                val kind = try {
                    httpProbe.probe(request.url, request.headers)
                } catch (e: Exception) {
                    Log.d(TAG, "probe of ${request.url} failed", e)
                    null
                } ?: return@execute
                uiHandler.post {
                    if (isDestroyed || token != probeToken) return@post
                    // A hit joins the candidates exactly like a sniffed request, so it gets the
                    // chip (and the automatic handoff, when that setting is on).
                    sniffer.onProbed(request.url, kind)
                    showChip()
                }
            }
        }
        pool.shutdown()
    }

    private fun isFavorite(url: String): Boolean = favorites.findAll().any { it.url == url }

    /** Star button: add the current page if absent, remove it if already saved. */
    private fun toggleCurrentFavorite() {
        val url = webView.url ?: return
        if (isFavorite(url)) {
            favorites.remove(url)
            Toast.makeText(this, R.string.remove_favorite, Toast.LENGTH_SHORT).show()
        } else {
            val title = webView.title?.takeIf { it.isNotBlank() } ?: (Uri.parse(url).host ?: url)
            favorites.add(Favorite(title, url))
            Toast.makeText(this, R.string.add_favorite, Toast.LENGTH_SHORT).show()
        }
        updateFavoriteIcon()
        homeView.refresh()
    }

    /** A saved page gets the filled star in accent (on the focus disc too); otherwise the
     *  outline star in the bar's usual light/dark-on-focus tint. */
    private fun updateFavoriteIcon() {
        val saved = webView.url?.let { isFavorite(it) } ?: false
        favoriteButton.setImageResource(if (saved) R.drawable.ic_star_filled else R.drawable.ic_star)
        favoriteButton.imageTintList =
            if (saved) ColorStateList.valueOf(getColor(R.color.accent)) else getColorStateList(R.color.bar_icon_tint)
    }

    /** Shield button: allow ads on the current site if blocked, block them if allowed. Reloads. */
    private fun toggleAdsForSite() {
        val host = webView.url?.let { UrlHost.of(it) } ?: return
        val site = RegistrableDomain.of(host)
        val s = settings.get()
        val wasAllowed = site in s.adsAllowedOn
        settings.update(s.copy(adsAllowedOn = if (wasAllowed) s.adsAllowedOn - site else s.adsAllowedOn + site))
        Toast.makeText(
            this,
            if (wasAllowed) R.string.ads_blocked_here else R.string.ads_allowed_here,
            Toast.LENGTH_SHORT
        ).show()
        updateShieldIcon()
        webView.reload()
    }

    /** Tint the shield accent (red) when ads are allowed on the current site; otherwise the
     *  bar's usual light/dark-on-focus tint. */
    private fun updateShieldIcon() {
        val allowed = adBlocker.isAllowlisted(webView.url?.let { UrlHost.of(it) })
        adBlockIcon.imageTintList =
            if (allowed) ColorStateList.valueOf(getColor(R.color.accent)) else getColorStateList(R.color.bar_icon_tint)
    }

    /** The shield's badge: this page's blocked count, hidden at zero. */
    private fun showBlockedCount(n: Int) {
        adBlockCount.text = n.toString()
        adBlockCount.visibility = if (n == 0) View.GONE else View.VISIBLE
        adBlockButton.contentDescription = if (n == 0) {
            getString(R.string.ad_block_button)
        } else {
            getString(R.string.ad_block_button_count, n)
        }
    }

    override fun onStop() {
        flushPageWatch()
        pageProbeActive = false
        pageVideoPlaying = false
        uiHandler.removeCallbacks(pageProbeTick)
        uiHandler.removeCallbacks(pageSeekTick)
        super.onStop()
        hidePageControls()
        // The dialog goes with the Activity, but RemoteLinkHost's server stays up: the phone's
        // page must keep working while the player is in front.
        if (remoteDialog?.isShowing == true) remoteDialog?.dismiss()
        remoteDialog = null
    }

    override fun onPause() {
        super.onPause()
        if (::webView.isInitialized && !webViewGone) webView.onPause()
        if (::downloads.isInitialized) downloads.stop()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized && !webViewGone) webView.onResume()
        if (pagePlayback) {
            // Returning from the player's "continue in page": let the WebView resume and keep
            // the play chip and cursor overlay out of the page's own video.
            hidePagePlaybackOverlays()
        } else if (::sniffer.isInitialized && sniffer.hasStream() && !overlayVisible()) {
            showChip()
        }
        if (::downloads.isInitialized) downloads.kick()
        pageProbeActive = true
        schedulePageProbe(PageWatch.IDLE_POLL_MS)
        applyPageDim()
        // Returning to the app on Home is another home visit; the repository still throttles.
        if (::catalog.isInitialized && ::homeView.isInitialized && homeView.visibility == View.VISIBLE) {
            loadCatalog()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_STORAGE) return
        val callback = pendingStoragePermission
        pendingStoragePermission = null
        callback?.invoke(
            grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        // ServiceWorkerController is process-scoped, not Activity-scoped: its client keeps this
        // Activity reachable (client -> adBlocker -> onCountChanged -> adBlockButton -> this)
        // after finish(), along with the WebView and the ~740 KB BlockList. Clearing it here
        // also stops a recreated Activity's service-worker fetches from being filtered by this
        // now-stale AdBlocker (stale pageHost, stale settings cache).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) unregisterServiceWorkerClient()
        updateIo.shutdownNow()
        catalogIo.shutdownNow()
        channelsIo?.shutdownNow()
        channelsIo = null
        uiHandler.removeCallbacks(loadTimeout)
        uiHandler.removeCallbacks(pageControlsHideRunnable)
        uiHandler.removeCallbacks(pageProbeTick)
        uiHandler.removeCallbacks(pageSeekTick)
        pendingPageSeek = null
        cancelEmptyPageCheck()
        loadingLine.animate().cancel()
        if (::mediaBridge.isInitialized) mediaBridge.close()
        if (::downloads.isInitialized) downloads.stop()
        uiHandler.removeCallbacks(downloadDoneEnd)
        if (::pageMenu.isInitialized) pageMenu.dismiss()
        downloadConfirm?.dismiss()
        downloadConfirm = null
        // Leaving for good (not the recreate() after a dead renderer, which is a configuration
        // change): a crash screen still pending must not greet the next cold launch.
        if (isFinishing && !isChangingConfigurations) {
            crashedUrl = null
            rendererKilled = false
            // The app is leaving for good: the QR page stops answering here, not at onStop
            // (which also fires when the player comes to the front).
            RemoteLinkHost.stop()
        }
    }

    /** Service-worker fetches bypass WebViewClient.shouldInterceptRequest entirely, so they need
     *  their own intercept hook — for the blocklist and for the sniffer. Kept out of onCreate —
     *  see the call site there. */
    private fun registerServiceWorkerClient() {
        ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                // A manifest or media file a site fetches from its worker was invisible to the
                // sniffer: no WebView request is made for it. Sniff it before blocking, so an ad
                // filter decision cannot hide a real stream (the sniffer drops listed hosts itself).
                request.url?.toString()?.let { url ->
                    sniffer.onRequest(url, request.requestHeaders.orEmpty(), false)
                }
                return adBlocker.interceptServiceWorker(request)
            }
        })
    }

    /** Counterpart to [registerServiceWorkerClient]; see [onDestroy]. */
    private fun unregisterServiceWorkerClient() {
        ServiceWorkerController.getInstance().setServiceWorkerClient(null)
    }

    /** Keys handled by the page-player controls: media keys toggle, D-pad/MENU summons them. */
    private fun handlePagePlaybackKey(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    if (!webViewGone && !isDestroyed) {
                        webView.evaluateJavascript(PageVideoJs.toggle()) { result ->
                            if (!isDestroyed && !webViewGone) updatePageToggleLabel(pageVideoState(result))
                        }
                    }
                    showPageControls()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER -> {
                if (event.action == KeyEvent.ACTION_DOWN) showPageControls()
                return false
            }
            KeyEvent.KEYCODE_MENU -> {
                if (event.action == KeyEvent.ACTION_DOWN) showPageControls(focusToggle = true)
                return false
            }
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_DOWN) hidePageControls()
                return false
            }
        }
        return false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Recovery: focus can be lost outright (intermittent on the overlays), or land
        // in the wrong subtree — destroying the focused view sends the window's fallback
        // to the root's first focusable, CursorLayout, which sits *behind* a visible
        // overlay and turns the D-pad into the hidden cursor. Either way the user is
        // stuck, so re-seat focus where it belongs and swallow this one press.
        if (webViewGone) return true // the renderer died and recreate() is under way: drive nothing
        val pagePlayerActive = pagePlayback || (::chromeClient.isInitialized && chromeClient.isFullscreen)
        if (pagePlayerActive && handlePagePlaybackKey(event)) return true
        if (event.action == KeyEvent.ACTION_DOWN) {
            val target = OverlayFocus.recoveryTarget(
                settingsVisible = settingsView.visibility == View.VISIBLE,
                historyVisible = historyView.visibility == View.VISIBLE,
                watchVisible = watchView.visibility == View.VISIBLE,
                downloadsVisible = downloadsView.visibility == View.VISIBLE,
                channelsVisible = channelsView.visibility == View.VISIBLE,
                homeVisible = homeView.visibility == View.VISIBLE,
                errorVisible = pageErrorView.visibility == View.VISIBLE,
                focus = focusZone()
            )
            val recovered = when (target) {
                OverlayFocus.Zone.SETTINGS -> settingsView.restoreFocus()
                OverlayFocus.Zone.HISTORY -> historyView.restoreFocus()
                OverlayFocus.Zone.WATCH -> watchView.restoreFocus()
                OverlayFocus.Zone.DOWNLOADS -> downloadsView.restoreFocus()
                OverlayFocus.Zone.CHANNELS -> channelsView.restoreFocus()
                OverlayFocus.Zone.RAIL -> sideRail.findViewById<View>(R.id.railHomeButton).requestFocus()
                OverlayFocus.Zone.HOME -> homeView.restoreFocus()
                OverlayFocus.Zone.ERROR -> pageErrorView.restoreFocus()
                OverlayFocus.Zone.PAGE -> layout.requestFocus()
                else -> false
            }
            if (recovered) return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Which of the seven subtrees currently holds D-pad focus, for [OverlayFocus]. */
    private fun focusZone(): OverlayFocus.Zone = zoneOf(currentFocus)

    private fun zoneOf(view: View?): OverlayFocus.Zone {
        var v: View? = view
        while (v != null) {
            if (::pageControls.isInitialized && v === pageControls) return OverlayFocus.Zone.PAGE
            when (v) {
                settingsView -> return OverlayFocus.Zone.SETTINGS
                historyView -> return OverlayFocus.Zone.HISTORY
                watchView -> return OverlayFocus.Zone.WATCH
                downloadsView -> return OverlayFocus.Zone.DOWNLOADS
                channelsView -> return OverlayFocus.Zone.CHANNELS
                sideRail -> return OverlayFocus.Zone.RAIL
                homeView -> return OverlayFocus.Zone.HOME
                pageErrorView -> return OverlayFocus.Zone.ERROR
                layout -> return OverlayFocus.Zone.PAGE
            }
            v = v.parent as? View
        }
        return OverlayFocus.Zone.NONE
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            settingsView.visibility == View.VISIBLE -> {
                settingsView.hide()
                showHome()
            }
            historyView.visibility == View.VISIBLE -> {
                historyView.hide()
                refreshDownloadChip()
                // Return to wherever history was opened from. Back on the page, a load that failed
                // meanwhile has put the error screen up, and that takes the D-pad.
                if (historyFromHome) showHome()
                else if (!pageErrorView.restoreFocus()) layout.requestFocus()
            }
            watchView.visibility == View.VISIBLE -> {
                watchView.hide()
                refreshDownloadChip()
                // Back to where it was opened from, as for History.
                if (watchFromHome) showHome()
                else if (!pageErrorView.restoreFocus()) layout.requestFocus()
            }
            downloadsView.visibility == View.VISIBLE -> {
                downloadsView.hide()
                refreshDownloadChip()
                // Back to where it was opened from, as for History.
                if (downloadsFromHome) showHome()
                else if (!pageErrorView.restoreFocus()) layout.requestFocus()
            }
            channelsView.visibility == View.VISIBLE -> {
                channelsView.hide()
                refreshDownloadChip()
                if (channelsFromHome) showHome() else layout.requestFocus()
            }
            homeView.visibility == View.VISIBLE -> confirmExit()
            pageErrorView.visibility == View.VISIBLE -> backFromError()
            else -> confirmCloseTab()
        }
    }

    /** BACK at the first page in history: confirm before closing the page to home. */
    private fun confirmCloseTab() {
        AlertDialog.Builder(this)
            .setTitle(R.string.close_tab_title)
            .setMessage(R.string.close_tab_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.close_tab) { _, _ -> closeToHome() }
            .show()
    }

    /** Close the page (blank it, so nothing keeps playing behind) and go home. */
    private fun closeToHome() {
        webView.loadUrl("about:blank")
        showHome()
    }

    /** BACK on the home overlay is the app's root: confirm before exiting to the launcher. */
    private fun confirmExit() {
        AlertDialog.Builder(this)
            .setTitle(R.string.exit_title)
            .setMessage(R.string.exit_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.exit) { _, _ -> finish() }
            .show()
            .also { DestructiveButton.apply(it, AlertDialog.BUTTON_POSITIVE) }
    }

    companion object {
        private const val TAG = "MainActivity"
        private const val CHIP_TIMEOUT_MS = 45_000L

        /** Opening the channels page refreshes the lineup unless it was refreshed this recently. */
        private const val REFRESH_ON_OPEN_MS = 5 * 60 * 1000L
        private const val PROBE_LATE_DELAY_MS = 2_500L
        private const val STREAM_PROBE_DELAY_MS = 3_000L
        private const val HARVEST_GRACE_MS = 800L
        private const val HARVEST_SCRIPT = "window.__novaHarvest&&window.__novaHarvest()"
        private const val PROBE_THREADS = 3
        /** How long the net-error half of a retried 5xx stays quiet. */
        private const val HTTP_RETRY_WINDOW_MS = 6_000L
        private const val CHIP_DONE_MS = 5_000L
        private const val PAGE_PLAYBACK_SUPPRESS_MS = 6_000L
        private const val PAGE_CONTROLS_TIMEOUT_MS = 7_000L
        private const val PROBE_RETRY_DELAY_MS = 600L
        private const val LINE_FADE_MS = 200L
        private const val EMPTY_PAGE_CHECK_MS = 1_000L
        private const val MAX_ERROR_FOCUS_RESEATS = 3
        private const val REQ_STORAGE = 101
        private const val REQ_IMPORT_FAVORITES = 102
        private const val OBTAINIUM_ADD_URL = "obtainium://add/https://github.com/m-salehi-v/mrowser"
        private const val OBTAINIUM_URL = "https://github.com/ImranR98/Obtainium"

        /**
         * Set when the renderer died and [recreate] is under way: the page that was showing
         * (empty when none was), for the new instance to show Page crashed for. Static because
         * the recreated Activity is a new object; read once and cleared in onCreate.
         */
        private var crashedUrl: String? = null

        /** With [crashedUrl]: the system killed the renderer to free memory, it did not crash. */
        private var rendererKilled = false

        /** One crash-report prompt per process, even if this Activity is recreated afterwards. */
        private var crashReportPrompted = false
    }
}
