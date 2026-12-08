package com.nova.browser.channels

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.graphics.BitmapFactory
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import com.nova.browser.catalog.LogoAnchor
import com.nova.browser.catalog.LogoPlacement
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.nova.browser.R
import com.nova.browser.catalog.Channel
import com.nova.browser.catalog.ChannelFetcher
import com.nova.browser.catalog.ChannelCatalog
import com.nova.browser.catalog.ChannelLive
import com.nova.browser.catalog.ChannelRepository
import com.nova.browser.catalog.ChannelSchedule
import com.nova.browser.catalog.ChannelSlot
import com.nova.browser.catalog.ChannelStore
import com.nova.browser.catalog.ProgramCards
import com.nova.browser.catalog.VideoFill
import com.nova.browser.catalog.ScheduleStore
import com.nova.browser.catalog.sameConfig
import com.nova.browser.stream.DailymotionLink
import com.nova.browser.stream.LiiiLink
import com.nova.browser.stream.ServerPageLink
import com.nova.browser.stream.VidaraLink
import com.nova.browser.ui.DimOverlay
import com.nova.browser.web.DesktopUserAgent
import java.io.File
import java.util.Calendar
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * A simulated broadcast of one channel.
 *
 * The lineup (name, logo, clips and their start times) comes from `channels.json` on GitHub, and
 * the position in it is the wall clock — the same second of the day finds every device on the same
 * frame, and there is nothing to seek. Each tick checks whether the schedule has moved on to
 * another clip and swaps the media item at the clip's own offset, so a programme change happens
 * on its own. A clip shorter than its slot simply repeats until the next one starts.
 *
 * The picture carries the channel's logo pinned top-right and a 12-hour clock bottom-left, and the
 * player is deliberately controller-less: no seek bar, no scrubbing, and the seek keys are eaten.
 */
@OptIn(UnstableApi::class)
class ChannelActivity : Activity() {

    private var player: ExoPlayer? = null
    private var repository: ChannelRepository? = null
    private var io: ExecutorService? = null
    private var channel: Channel? = null

    private lateinit var playerView: PlayerView
    private lateinit var clock: TextView
    private lateinit var episodeChip: TextView
    private lateinit var newsTicker: NewsTickerView
    private lateinit var panel: ChannelOverlayPanel
    private lateinit var logo: AnimatedLogoView
    private lateinit var status: View
    private lateinit var statusText: TextView
    private lateinit var statusLine: TextView
    private lateinit var logoHint: TextView
    private lateinit var retryButton: Button
    private lateinit var dimOverlay: DimOverlay

    /** The channel whose broadcast this is, and the logo distance the viewer set by hand. */
    private var channelId: String = ""
    private var savedLogoRight: Int? = null
    private var logoRightBeforeEdit: Int? = null
    private var editingLogo: Boolean = false

    /** The channel file's logo placement, and the picture's own size once the decoder reports it. */
    private var logoConfig: com.nova.browser.catalog.ChannelLogo? = null
    private var videoSize: VideoSize? = null

    /** The player's own picture box (`exo_content_frame`): sized to the video, not to the screen. */
    private var contentFrame: android.view.ViewGroup? = null

    /** The channel's current programmes, replaced whenever its own file changes. */
    private var slots: List<ChannelSlot> = emptyList()

    /** The viewer's look for the ticker and the clock, and the headlines to show in them. */
    private var overlaySettings = OverlaySettings()
    private var newsItems: List<String> = emptyList()
    private var feedItems: List<String> = emptyList()
    private var feedUrl: String? = null
    /** The exact card list last handed to the ticker, so a schedule tick only redraws on change. */
    private var shownCards: List<String> = emptyList()

    /** The slot on air, so a schedule change is noticed once; and its URL, so a retry is a retry. */
    private var onAirIndex = -1

    /** Read from the io executor while it walks a server list, so a changed slot stops the walk. */
    @Volatile
    private var onAirUrl: String? = null

    /** Set on stop/destroy so a fetch already in flight cannot start a page after the channel left. */
    @Volatile
    private var stopped = false

    /** Manifests already resolved for a slot's page URL, and the one being resolved right now. */
    private val resolved = HashMap<String, String>()
    private var resolving: String? = null
    /** The next slot being prepared early, so the boundary does not re-mint its stream. */
    @Volatile
    private var prefetchUrl: String? = null
    /** The player page already re-read once after a refused manifest, so a loop cannot form. */
    private var reResolved: String? = null

    /** The URL the player was last handed, so a failure can name the host it could not reach. */
    private var playingUrl: String? = null

    /** Headers the page itself sent for the stream it named, replayed on the player's requests. */
    private val headersByUrl = HashMap<String, Map<String, String>>()
    private var streamHeaders: Map<String, String> = emptyMap()

    /**
     * Slots whose manifest came from the metadata endpoint — the cheap path, tried first. When one
     * of them fails to play, the whole channel switches to the browser path: a page that mints its
     * own session URL is not going to answer the same way twice.
     */
    private val fromMetadata = HashSet<String>()
    private var browserOnly = false
    private var browser: HiddenStreamBrowser? = null

    /**
     * Last resort: the page is played **as the page**, in a WebView over the player. The browser
     * already plays these episodes; when the CDN refuses every URL a native player can fetch, this
     * is what a channel can honestly fall back to.
     */
    private var pageMode = false
    private var pagePlayer: android.webkit.WebView? = null

    /** A one-line diagnostic HUD over the page player: what stage, and why nothing plays yet. */
    private var hud: TextView? = null
    private var lastFailure: String = ""

    private val handler = Handler(Looper.getMainLooper())
    // "3:53م": English digits, no seconds, and the Arabic half-day marker right against them.
    private val halfDayPm = "م"
    private val halfDayAm = "ص"

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            syncSchedule()
            handler.postDelayed(this, TICK_MS)
        }
    }

    /** Re-reads the channel file while it is on air, so an edit lands without a restart. */
    private val scheduleRefresher = object : Runnable {
        override fun run() {
            refreshSchedule()
            handler.postDelayed(this, SCHEDULE_CHECK_MS)
        }
    }

    /** Pulls the news feed again, so the ticker does not sit on the headlines of the morning. */
    private val newsRefresher = object : Runnable {
        override fun run() {
            fetchNews()
            handler.postDelayed(this, NEWS_REFRESH_MS)
        }
    }

    /** Rebuilds the programme cards every minute, redrawing only when the cards actually changed. */
    private val cardsRefresher = object : Runnable {
        override fun run() {
            val current = channel
            if (current?.ticker?.scheduleCards == true && tickerItemsFor(current) != shownCards) {
                applyOverlays()
            }
            handler.postDelayed(this, CARDS_REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.channel_activity)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        playerView = findViewById(R.id.channelPlayerView)
        clock = findViewById(R.id.channelClock)
        episodeChip = findViewById(R.id.channelEpisode)
        newsTicker = findViewById(R.id.channelTicker)
        // An asset face needs code: the layouts carry no fontFamily for these, and Thmanyah Sans
        // is what the channel player's text is drawn in.
        clock.typeface = Thmanyah.typeface(this, Thmanyah.WEIGHT_MEDIUM)
        episodeChip.typeface = Thmanyah.typeface(this, Thmanyah.WEIGHT_MEDIUM)
        overlaySettings = OverlayPrefs.load(this)
        panel = ChannelOverlayPanel(this)
        findViewById<FrameLayout>(R.id.channelRoot)?.addView(
            panel,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        panel.bind(
            onChanged = { updated ->
                overlaySettings = updated
                OverlayPrefs.save(this, updated)
                applyOverlays()
            },
            onEditLogo = {
                panel.close()
                openLogoEditor()
            },
            onClose = { panel.close() }
        )
        logo = findViewById(R.id.channelLogo)
        status = findViewById(R.id.channelStatus)
        statusText = findViewById(R.id.channelStatusText)
        statusText.typeface = Thmanyah.typeface(this, Thmanyah.WEIGHT_MEDIUM)
        statusLine = findViewById(R.id.channelStatusLine)
        statusLine.typeface = Thmanyah.typeface(this, Thmanyah.WEIGHT_MEDIUM)
        logoHint = findViewById(R.id.channelLogoHint)
        retryButton = findViewById(R.id.channelRetryButton)
        dimOverlay = findViewById(R.id.dimOverlay)
        dimOverlay.apply(overlaySettings.dimPercent)
        retryButton.setOnClickListener { channel?.let(::startChannel) }
        // Rotation, a resolution switch or a first layout: the picture rect changed with it. The
        // logo may also have been waiting on the root until this frame had a size.
        contentFrame = playerView.findViewById(androidx.media3.ui.R.id.exo_content_frame)
        playerView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeLogo() }

        val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID)
        if (channelId.isNullOrBlank()) {
            showStatus(getString(R.string.channel_missing))
            return
        }
        this.channelId = channelId
        savedLogoRight = logoPrefs().getInt(logoKey(channelId), -1).takeIf { it >= 0 }
        val executor = Executors.newSingleThreadExecutor()
        io = executor
        val repo = ChannelRepository(
            store = ChannelStore(File(filesDir, "channels.json")),
            schedules = ScheduleStore(File(cacheDir, "schedules")),
            fetch = ChannelFetcher::fetch,
            fetchUrl = ChannelFetcher::fetch,
            io = executor,
            main = { task -> runOnUiThread(task) },
            now = { System.currentTimeMillis() }
        )
        repository = repo
        showStatus(getString(R.string.channel_loading))
        // The disk cache opens the channel at once. A fresh lineup is asked for separately, so a
        // catalog edit (a replaced cover, a moved logo) lands on this opening rather than waiting
        // for load()'s refresh throttle — and without restarting the picture.
        val cached = repo.cached()?.channels?.firstOrNull { it.id == channelId }
        if (cached != null) {
            startChannel(cached)
            repo.refreshNow { fresh ->
                if (isFinishing || isDestroyed) return@refreshNow
                // A failed fetch answers with the same cache; the cached look stays untouched.
                if (repo.lastFetchFailed()) return@refreshNow
                val updated = fresh?.channels?.firstOrNull { it.id == channelId }
                    ?: return@refreshNow
                reapplyConfig(updated)
            }
        } else {
            // Nothing cached: ask the repository, whose own refresh will answer with the network.
            repo.load { catalog ->
                if (isFinishing || isDestroyed) return@load
                val found = catalog?.channels?.firstOrNull { it.id == channelId }
                if (found == null) {
                    showStatus(getString(R.string.channel_unavailable))
                } else if (channel == null) {
                    startChannel(found)
                } else {
                    reapplyConfig(found)
                }
            }
        }
    }

    /**
     * Applies a fresh lineup entry to the channel already on air. Only fields the viewer can see
     * are touched, and the media item is never replaced, so an artwork edit lands without a cut.
     */
    private fun reapplyConfig(updated: Channel) {
        val before = channel ?: return
        if (sameConfig(before, updated)) return
        if (updated.logo != before.logo) applyLogo(updated.logo)
        if (updated.fill != before.fill) applyFill(updated.fill)
        channel = updated
        if (updated.showClock != before.showClock || updated.episode != before.episode) {
            applyOverlays()
            if (updated.episode != before.episode) updateEpisode(slots.getOrNull(onAirIndex))
        }
    }

    private fun startChannel(found: Channel) {
        channel = found
        onAirIndex = -1
        onAirUrl = null
        applyLogo(found.logo)
        applyFill(found.fill)
        feedUrl = found.ticker?.feed
        newsItems = found.ticker?.items.orEmpty()
        feedItems = emptyList()
        applyOverlays()
        showStatus(getString(R.string.channel_loading))
        // The lineup carries no programmes: this channel's own file does.
        repository?.schedule(found, force = false) { schedule ->
            if (isFinishing || isDestroyed) return@schedule
            if (schedule == null) {
                showStatus(getString(R.string.channel_unavailable), retry = true)
                return@schedule
            }
            slots = schedule.slots
            if (player == null) {
                player = buildPlayer()
                playerView.player = player
            }
            status.visibility = View.GONE
            updateClock()
            syncSchedule(force = true)
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
    }

    /**
     * The logo's placement comes from the channel file (anchor + margins + width, all in dp); its
     * content is the animated GIF when the channel has one, else the still image. A GIF that fails
     * to decode falls back to the still, so a broken file costs the animation and not the brand.
     *
     * The offsets are measured from the picture, not from the screen: a 4:3 episode on a 16:9
     * panel is pillarboxed, and a logo pinned to the screen would sit in the black bar beside the
     * frame instead of inside the broadcast. [layoutLogo] recomputes the frame whenever the video
     * size or the view changes.
     */
    private fun applyLogo(config: com.nova.browser.catalog.ChannelLogo?) {
        logoConfig = config
        if (config == null) {
            logo.visibility = View.GONE
            return
        }
        attachLogo(config)
        layoutLogo()

        val animated = config.animatedUrl
        val source = animated ?: config.url
        if (source.isBlank()) {
            logo.visibility = View.GONE
            return
        }
        logo.visibility = View.VISIBLE
        LogoImageLoader.load(this, source) { bytes ->
            if (isFinishing || isDestroyed) return@load
            if (bytes != null) {
                val isGif = source.endsWith(".gif", ignoreCase = true)
                if (isGif) {
                    logo.setMovie(bytes)
                    return@load
                }
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null) {
                    logo.setBitmap(bitmap)
                    return@load
                }
            }
            // The animated file did not arrive or did not decode: fall back to the still logo.
            if (animated != null && config.url.isNotBlank()) {
                LogoImageLoader.load(this, config.url) { still ->
                    val bitmap = still?.let {
                        android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)
                    }
                    if (bitmap != null) logo.setBitmap(bitmap) else logo.visibility = View.GONE
                }
            } else {
                logo.visibility = View.GONE
            }
        }
    }

    /**
     * Where the logo lives. Inside the picture (the default) its margins are measured from the
     * broadcast's own rectangle, so a pillarboxed channel keeps its bug in the picture. Pinned to
     * the screen, the margins are measured from the TV's edges and the fill mode cannot move it.
     *
     * Until the picture box exists there is no rectangle to be "inside" of, so an in-picture logo
     * waits on the root: that is what puts it on screen while the channel is still loading. It
     * moves into the frame later, once that frame has a measured size.
     */
    private fun attachLogo(config: com.nova.browser.catalog.ChannelLogo) {
        val root = findViewById<android.view.ViewGroup>(R.id.channelRoot) ?: return
        val frame = contentFrame
        val frameReady = frame != null && frame.width > 0 && frame.height > 0
        val target: android.view.ViewGroup = if (config.onScreen || !frameReady) root else frame!!
        if (logo.parent === target) return
        (logo.parent as? android.view.ViewGroup)?.removeView(logo)
        // The root's dim overlay is the last child; a screen-pinned logo must stay under it.
        if (target === root) {
            val index = if (::dimOverlay.isInitialized) {
                target.indexOfChild(dimOverlay).coerceAtLeast(0)
            } else {
                target.childCount
            }
            target.addView(logo, index, FrameLayout.LayoutParams(0, 0))
        } else {
            target.addView(logo, FrameLayout.LayoutParams(0, 0))
        }
    }

    /** Re-seats the logo for the current picture box (if any) and lays it out again. */
    private fun placeLogo() {
        val config = logoConfig ?: return
        attachLogo(config)
        layoutLogo()
    }

    /** The distance showing on screen: what the viewer saved, else what the channel file says. */
    private fun currentLogoRight(): Int =
        savedLogoRight ?: logoConfig?.right ?: LogoPlacement.DEFAULT_MARGIN_DP

    /**
     * Pins the logo inside the picture. The video may not fill the panel — a 4:3 episode on a 16:9
     * screen leaves a black bar on each side — so the margins are applied to the video's own rect,
     * computed the way media3's "fit" resize mode lays it out.
     */
    private fun layoutLogo() {
        val config = logoConfig ?: return
        // Before the first layout the parent has no width, and the frame would be an empty rect at
        // the origin — which once pinned the logo to the left edge and looked like a right/left
        // mix-up. Wait for a measured host instead of guessing.
        val host = logo.parent as? View ?: return
        if (host.width <= 0 || host.height <= 0) {
            if (isFinishing || isDestroyed) return
            host.post { layoutLogo() }
            return
        }
        val placed = savedLogoRight?.let { config.copy(right = it) } ?: config
        val resolved = LogoPlacement.resolve(placed, resources.displayMetrics.density)
        val params = logo.layoutParams as? FrameLayout.LayoutParams
            ?: FrameLayout.LayoutParams(0, 0)
        params.gravity = when (resolved.anchor) {
            LogoAnchor.TOP_RIGHT -> Gravity.TOP or Gravity.RIGHT
            LogoAnchor.TOP_LEFT -> Gravity.TOP or Gravity.LEFT
            LogoAnchor.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.RIGHT
            LogoAnchor.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.LEFT
        }
        params.width = resolved.widthPx
        params.height = resolved.widthPx
        if (logo.parent is FrameLayout) {
            // The parent is either the picture box or the root, and in both the gravity anchors to
            // that parent's own right edge — so the same margins mean "from the picture" or
            // "from the screen" without any arithmetic here.
            params.setMargins(resolved.leftPx, resolved.topPx, resolved.rightPx, resolved.bottomPx)
        } else {
            // No content frame (an older media3): fall back to arithmetic on the measured view.
            val spot = LogoPlacement.spot(
                anchor = resolved.anchor,
                frame = videoFrame(),
                sizePx = resolved.widthPx,
                leftPx = resolved.leftPx,
                topPx = resolved.topPx,
                rightPx = resolved.rightPx,
                bottomPx = resolved.bottomPx
            )
            params.gravity = Gravity.TOP or Gravity.LEFT
            params.setMargins(spot.x, spot.y, 0, 0)
        }
        logo.layoutParams = params
        logo.requestLayout()
    }

    /** Where the picture actually sits in the player view, for the "fit" resize mode. */
    private fun videoFrame(): LogoPlacement.Frame {
        val size = videoSize
        return LogoPlacement.videoFrame(
            playerView.width.toFloat(),
            playerView.height.toFloat(),
            size?.width ?: 0,
            size?.height ?: 0,
            size?.pixelWidthHeightRatio ?: 1f
        )
    }

    private fun buildPlayer(): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(DesktopUserAgent.CLEAN_CHROME)
            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        val base = DefaultDataSource.Factory(this, http)
        // Dailymotion's CDN refuses a request shaped like a hotlink: its own player's origin and
        // referer ride along on every manifest and segment, and on nothing else.
        val tagged = ResolvingDataSource.Factory(base) { spec ->
            when {
                DailymotionLink.isCdnHost(spec.uri.toString()) ->
                    spec.withRequestHeaders(DailymotionLink.requestHeaders() + streamHeaders)
                // A manifest taken from a player page carries the headers that page sends; on
                // every other host there is nothing to add.
                streamHeaders.isNotEmpty() -> spec.withRequestHeaders(streamHeaders)
                else -> spec
            }
        }
        val source = DefaultMediaSourceFactory(tagged)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(source)
            .build()
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // A manifest that died mid-episode is re-resolved by the retry, not replayed.
                resolved.clear()
                val slot = onAirUrl
                if (slot != null && fromMetadata.remove(slot)) {
                    // The metadata URL was refused: from here the page itself names the stream.
                    browserOnly = true
                    syncSchedule(force = true)
                    return
                }
                // Even the page's own stream URL was refused (a 403 or a malformed manifest):
                // stop handing URLs around and let the page play it, as the browser does.
                val current = slots.firstOrNull { it.url == slot }
                // A player page mints its token per load, and the q-drama server list rotates its
                // signs the same way: a refused manifest is re-read once before the page is
                // handed the whole job.
                val reReadable = current != null &&
                    (LiiiLink.isPlayerPage(current.url) || ServerPageLink.isServerPage(current.url))
                if (current != null && reReadable && reResolved != current.url) {
                    reResolved = current.url
                    playSlot(current, 0L)
                    return
                }
                val videoId = current?.let { DailymotionLink.videoId(it.url) }
                if (current != null) {
                    pageMode = true
                    playInPage(current, 0L)
                    return
                }
                val host = playingUrl?.let { android.net.Uri.parse(it).host }.orEmpty()
                lastFailure = "خطأ المشغّل: ${error.errorCode} · $host"
                showStatus(getString(R.string.channel_error_code, error.errorCode, host), retry = true)
            }

            // A clip shorter than its slot runs out mid-programme: a real channel would still be
            // on air, so the same programme restarts at the position the clock gives it.
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) syncSchedule(force = true)
            }

            // The picture's aspect ratio decides where its edges are, and the logo is pinned to
            // those edges: a new episode at a different ratio moves the bars, not the brand.
            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
                placeLogo()
            }

            // Belt and braces: by the first frame the view is measured and the picture's rect is
            // final, so this is the call that cannot run too early.
            override fun onRenderedFirstFrame() {
                placeLogo()
            }
        })
        return exo
    }

    /** Puts the clip the clock says is on air on screen, at its own live offset. */
    private fun syncSchedule(force: Boolean = false) {
        if (player == null) return
        if (slots.isEmpty()) {
            updateEpisode(null)
            return
        }
        val second = secondOfDay()
        val onAir = ChannelLive.playing(slots, second / 60, second % 60) ?: run {
            updateEpisode(null)
            return
        }
        val slot = onAir.slot
        val next = ChannelLive.nextSlot(slots, second)
        // Only the on-air and next streams can be used again: a map that grew with every passed
        // programme would keep every signed URL of the day in memory for nothing.
        pruneResolved(slot, next?.slot)
        updateEpisode(slot)
        // A refresh that kept the same clip on air must not restart it, even when the schedule
        // moved that clip to another slot or edited its neighbours.
        if (!force && ChannelLive.keepsPlaying(onAirUrl, onAir)) {
            onAirIndex = onAir.index
            prefetchIfDue(next)
            return
        }
        onAirIndex = onAir.index
        onAirUrl = slot.url
        playSlot(slot, onAir.offsetSeconds)
        prefetchIfDue(next)
    }

    /**
     * Keeps only the streams still usable: the one on air and the next one being prepared. Every
     * other entry is a signed URL for a programme the clock has passed.
     */
    private fun pruneResolved(onAir: ChannelSlot, next: ChannelSlot?) {
        val keep = HashSet<String>(4)
        keep += onAir.url
        if (next != null) keep += next.url
        resolved.keys.retainAll(keep)
        fromMetadata.retainAll(keep)
        if (headersByUrl.isNotEmpty()) {
            headersByUrl.keys.retainAll(resolved.values.toHashSet())
        }
        // A prefetch the schedule has moved away from must stop being "wanted" on the next lap of
        // its walk, so a background thread cannot keep working for a slot the clock has passed.
        val prefetch = prefetchUrl
        if (prefetch != null && prefetch != onAir.url && prefetch != next?.url) {
            prefetchUrl = null
        }
    }

    /**
     * Starts preparing the next programme once its boundary is [PREFETCH_SECONDS] away, through the
     * same page-walk the channel already uses. The result lands in [resolved] exactly as a normal
     * resolution does, so the boundary can switch without a single network round trip.
     */
    private fun prefetchIfDue(next: ChannelLive.Next?) {
        if (next == null || pageMode || stopped) return
        if (next.startsInSeconds > PREFETCH_SECONDS) return
        // One resolution at a time; the ticker asks again a second later.
        if (resolving != null) return
        val slot = next.slot
        if (resolved.containsKey(slot.url)) return
        val videoId = DailymotionLink.videoId(slot.url)
        val serverPage = ServerPageLink.isServerPage(slot.url)
        // A direct media URL needs no resolution: playSlot starts it with no network work.
        if (videoId == null && !LiiiLink.isPlayerPage(slot.url) && !serverPage) return
        // The browser path needs the overlay WebView, which only the on-air slot may drive.
        if (videoId != null && browserOnly) return
        prefetchUrl = slot.url
        when {
            videoId != null -> resolveMetadata(slot, videoId, 0L)
            serverPage -> resolveServerPage(slot, 0L)
            else -> resolvePlayerPage(slot, 0L)
        }
    }

    /** True while [slot] is still the programme on air or the one being prepared for the boundary. */
    private fun wanted(slot: ChannelSlot): Boolean =
        !stopped && !isFinishing && !isDestroyed &&
            (onAirUrl == slot.url || prefetchUrl == slot.url)

    private fun clearPrefetch(slot: ChannelSlot) {
        if (prefetchUrl == slot.url) prefetchUrl = null
    }

    /** True when a picture is already up, so a programme change must not cover it with a card. */
    private fun pictureOnScreen(): Boolean {
        val exo = player ?: return false
        return !pageMode && exo.currentMediaItem != null && exo.playerError == null &&
            status.visibility != View.VISIBLE
    }

    /** Shows the on-air slot's own title, but only for a channel that asked for the chip. */
    private fun updateEpisode(slot: ChannelSlot?) {
        val text = EpisodeChip.text(channel?.episode == true, slot?.title)
        if (text == null) {
            episodeChip.visibility = View.GONE
            return
        }
        episodeChip.text = text
        episodeChip.visibility = View.VISIBLE
    }

    /**
     * Puts [slot] on screen at [offsetSeconds]. A direct media URL goes to the player as it is; a
     * Dailymotion watch page carries no stream of its own, so its manifest is fetched first (the
     * signed URL expires, so it cannot live in the channel file) and the position is re-read from
     * the clock once it arrives. Resolved manifests are kept per slot: the next round of the
     * schedule reuses one instead of asking again.
     */
    private fun playSlot(slot: ChannelSlot, offsetSeconds: Long) {
        if (player == null) return
        val videoId = DailymotionLink.videoId(slot.url)
        val serverPage = ServerPageLink.isServerPage(slot.url)
        if (videoId == null && !LiiiLink.isPlayerPage(slot.url) && !serverPage) {
            start(slot.url, offsetSeconds)
            return
        }
        if (pageMode) {
            playInPage(slot, offsetSeconds)
            return
        }
        resolved[slot.url]?.let { start(it, offsetSeconds); return }
        if (resolving == slot.url) {
            // A prefetch is already minting this programme: keep the old picture and wait for it.
            if (pictureOnScreen()) {
                showStatusLine(getString(R.string.channel_switching))
            } else {
                hideStatusLine()
                showStatus(getString(R.string.channel_loading))
            }
            return
        }
        if (pictureOnScreen()) {
            // A picture is already on screen, so this is a programme change, not a channel start:
            // leave it playing and only say that the next one is being prepared.
            showStatusLine(getString(R.string.channel_switching))
        } else {
            hideStatusLine()
            showStatus(getString(R.string.channel_loading))
        }
        if (videoId == null) {
            if (serverPage) resolveServerPage(slot, offsetSeconds) else resolvePlayerPage(slot, offsetSeconds)
            return
        }
        if (browserOnly) {
            resolveInBrowser(slot, videoId, offsetSeconds)
            return
        }
        resolveMetadata(slot, videoId, offsetSeconds)
    }

    /** Fetches a Dailymotion watch page's signed manifest off the UI thread and plays it. */
    private fun resolveMetadata(slot: ChannelSlot, videoId: String, offsetSeconds: Long) {
        val executor = io ?: return
        resolving = slot.url
        executor.execute {
            runCatching {
                val stream = ChannelFetcher.fetch(DailymotionLink.metadataUrl(videoId))
                    ?.let(DailymotionLink::playableUrl)
                handler.post {
                    resolving = null
                    clearPrefetch(slot)
                    if (isFinishing || isDestroyed) return@post
                    if (stream == null) {
                        if (onAirUrl == slot.url) showStatus(getString(R.string.channel_error_meta), retry = true)
                        return@post
                    }
                    resolved[slot.url] = stream
                    fromMetadata += slot.url
                    // The clock may have moved to another programme while the page was being read.
                    if (onAirUrl != slot.url) return@post
                    play(stream, offsetSeconds)
                }
            }.onFailure { e -> reportWorkFailure(slot, e) }
        }
    }

    /**
     * Reads a player page (liiivideo and its kind) for the manifest it names, and plays it.
     *
     * Every play reads the page again — its token is minted per page load, so a URL kept from an
     * earlier round of the schedule would be stale. When the page names nothing the player can
     * use, the page itself goes on screen instead of a failure message.
     */
    private fun resolvePlayerPage(slot: ChannelSlot, offsetSeconds: Long) {
        val executor = io ?: return
        resolving = slot.url
        executor.execute {
            runCatching {
                val stream = ChannelFetcher.fetch(slot.url)?.let(LiiiLink::streamFromHtml)
                handler.post {
                    resolving = null
                    clearPrefetch(slot)
                    if (isFinishing || isDestroyed) return@post
                    if (stream == null) {
                        if (onAirUrl == slot.url) {
                            pageMode = true
                            playInPage(slot, offsetSeconds)
                        }
                        return@post
                    }
                    resolved[slot.url] = stream
                    headersByUrl[stream] = LiiiLink.requestHeaders()
                    if (onAirUrl != slot.url) return@post
                    play(stream, offsetSeconds)
                }
            }.onFailure { e -> reportWorkFailure(slot, e) }
        }
    }

    /**
     * Reads a q-drama play page in the background, walks the alternative servers its JavaScript
     * list carries (the first is usually the blocked liiivideo host), and hands the first real
     * stream to the native player.
     *
     * The slot's own URL stays the cache and resume key, so the schedule behaves as it always did.
     * Each candidate gets a short timeout: a host the viewer's network blocks must cost one
     * timeout, not the whole programme. When every candidate needs JavaScript to mint its URL
     * (vidara, abyssplayer, …), the caller falls back to the page, where the channel clicks
     * through the same buttons.
     */
    private fun resolveServerPage(slot: ChannelSlot, offsetSeconds: Long) {
        val executor = io ?: return
        resolving = slot.url
        executor.execute {
            runCatching {
                var stream: String? = null
                var source: String? = null
                // A prefetched slot is not on air yet, so the walk follows whichever slot is still
                // wanted: the one being watched, or the next one being prepared.
                val page = if (!wanted(slot)) {
                    null
                } else {
                    ChannelFetcher.fetchPage(slot.url)
                }
                val candidates = page?.let { ServerPageLink.embedUrlsFromHtml(it, slot.url) }
                    .orEmpty()
                    // liiivideo is blocked on the viewer's network and costs a full candidate timeout
                    // before it fails, so it goes last: the page's own order is kept for the rest.
                    .let { list -> list.filterNot { isLiiivideo(it) } + list.filter { isLiiivideo(it) } }
                for (candidate in candidates) {
                    if (!wanted(slot)) break
                    val found = if (VidaraLink.isPlayerPage(candidate)) {
                        streamFromVidara(candidate)
                    } else {
                        ChannelFetcher.fetchPage(
                            candidate,
                            referer = ChannelFetcher.SERVER_PAGE_REFERER,
                            timeoutMs = SERVER_CANDIDATE_TIMEOUT_MS
                        )?.let(ServerPageLink::streamFromHtml)
                    }
                    if (found != null) {
                        stream = found
                        source = candidate
                        break
                    }
                }
                handler.post {
                    resolving = null
                    clearPrefetch(slot)
                    if (stopped || isFinishing || isDestroyed) return@post
                    val found = stream
                    val from = source
                    if (found == null) {
                        if (onAirUrl == slot.url) {
                            pageMode = true
                            playInPage(slot, offsetSeconds)
                        }
                        return@post
                    }
                    resolved[slot.url] = found
                    headersByUrl[found] = headersForEmbed(from.orEmpty())
                    if (onAirUrl != slot.url) return@post
                    play(found, offsetSeconds)
                }
            }.onFailure { e -> reportWorkFailure(slot, e) }
        }
    }

    /** True when [url]'s host is the liiivideo one (the network block, not just its embeds). */
    private fun isLiiivideo(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "liiivideo.com" || host.endsWith(".liiivideo.com")
    }

    /**
     * One vidara player page, asked the way its own player asks: the file code goes to the stream
     * API, which answers with a manifest signed for this device. Null on any failure — the next
     * candidate is just as valid.
     */
    private fun streamFromVidara(candidate: String): String? {
        val filecode = VidaraLink.filecodeFrom(candidate) ?: return null
        val body = ChannelFetcher.postJson(
            VidaraLink.apiUrl(),
            VidaraLink.requestJson(filecode),
            VidaraLink.requestHeaders() + mapOf(
                "Content-Type" to "application/json",
                "Accept" to "application/json",
                "User-Agent" to DesktopUserAgent.CLEAN_CHROME
            ),
            SERVER_CANDIDATE_TIMEOUT_MS
        ) ?: return null
        return VidaraLink.streamFromJson(body)
    }

    /** The headers a stream needs when it came from [embedUrl]'s own page. */
    private fun headersForEmbed(embedUrl: String): Map<String, String> {
        if (LiiiLink.isPlayerPage(embedUrl)) return LiiiLink.requestHeaders()
        if (VidaraLink.isPlayerPage(embedUrl)) return VidaraLink.requestHeaders()
        val uri = runCatching { java.net.URI(embedUrl) }.getOrNull() ?: return emptyMap()
        val scheme = uri.scheme ?: return emptyMap()
        val host = uri.host ?: return emptyMap()
        return mapOf("Referer" to embedUrl, "Origin" to "$scheme://$host")
    }

    /**
     * Turns a failure in the channel's background work into a status line with the retry button,
     * the way every other dead end is shown, instead of letting it kill the process.
     */
    private fun reportWorkFailure(slot: ChannelSlot, error: Throwable) {
        Log.e(TAG, "channel work failed for ${slot.url}", error)
        handler.post {
            resolving = null
            clearPrefetch(slot)
            if (isFinishing || isDestroyed) return@post
            if (onAirUrl == slot.url) {
                showStatus(
                    getString(
                        R.string.channel_error_work,
                        error.javaClass.simpleName,
                        error.message.orEmpty()
                    ),
                    retry = true
                )
            }
        }
    }

    /**
     * Asks the page itself: the embed is loaded in an offscreen, muted WebView and the first
     * manifest it requests is the stream. Slow (a page has to boot) but it is the path the browser
     * already plays, so it is the one that works where the metadata URL is refused.
     */
    private fun resolveInBrowser(slot: ChannelSlot, videoId: String, offsetSeconds: Long) {
        resolving = slot.url
        val root = findViewById<FrameLayout>(R.id.channelRoot)
        val view = browser ?: HiddenStreamBrowser(this).also { browser = it }
        // The watch page is what the browser itself already plays here; the embed is the lighter,
        // quieter retry when the page hands over nothing.
        view.resolve(slot.url, root) first@{ stream ->
            runCatching {
                if (isFinishing || isDestroyed) return@first
                if (stream != null) {
                    useBrowserStream(slot, stream, offsetSeconds)
                    return@first
                }
                if (onAirUrl != slot.url) {
                    resolving = null
                    return@first
                }
                view.resolve(EMBED_PREFIX + videoId + EMBED_QUERY, root) second@{ embedded ->
                    runCatching {
                        if (isFinishing || isDestroyed) return@second
                        if (embedded != null) {
                            useBrowserStream(slot, embedded, offsetSeconds)
                        } else {
                            resolving = null
                            if (onAirUrl == slot.url) {
                                showStatus(getString(R.string.channel_error_page), retry = true)
                            }
                        }
                    }.onFailure { e -> reportWorkFailure(slot, e) }
                }
            }.onFailure { e -> reportWorkFailure(slot, e) }
        }
    }

    private fun useBrowserStream(slot: ChannelSlot, stream: PageStream, offsetSeconds: Long) {
        resolving = null
        resolved[slot.url] = stream.url
        headersByUrl[stream.url] = replayable(stream.headers)
        if (onAirUrl != slot.url) return
        play(stream.url, offsetSeconds)
    }

    /**
     * Only the two headers a CDN gates on are replayed: a page's own `Cookie` or signing headers
     * are per-request and would be stale by the player's next request (see PlaybackHeaders).
     */
    private fun replayable(headers: Map<String, String>): Map<String, String> =
        headers.filterKeys { it.equals("Referer", true) || it.equals("Origin", true) }

    /**
     * Plays the episode **in the page**: the embed is loaded over the channel picture, unmuted, and
     * moved to the broadcast position as soon as its `<video>` exists. This is the browser's own
     * path — the one that is known to work where every URL the native player asks for is refused.
     */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun playInPage(slot: ChannelSlot, offsetSeconds: Long) {
        status.visibility = View.GONE
        hideStatusLine()
        player?.pause()
        playerView.visibility = View.INVISIBLE
        val root = findViewById<FrameLayout>(R.id.channelRoot)
        val view = pagePlayer ?: android.webkit.WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = DesktopUserAgent.CLEAN_CHROME
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = false
            setBackgroundColor(android.graphics.Color.BLACK)
            // A page that clicks through to an app (`intent://`, `market://`, a promo overlay)
            // must not leave the channel: the system would put an "open with" dialog over it.
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: android.webkit.WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }

                // The last fallback can fail too (the play page itself unreachable): say so and
                // offer the same retry every other dead end does, instead of a silent black page.
                override fun onReceivedError(
                    view: android.webkit.WebView?,
                    request: android.webkit.WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        showStatus(getString(R.string.channel_error_page), retry = true)
                    }
                }
            }
        }.also {
            pagePlayer = it
            // Just below the dim overlay, so the overlay still covers the page player while the
            // settings panel (added later) stays bright above it.
            root.addView(
                it,
                root.indexOfChild(dimOverlay).coerceAtLeast(0),
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        if (view.tag != slot.url) {
            view.tag = slot.url
            // The watch page is what the browser itself plays here; the embed refuses to build a
            // player for some of these episodes and leaves the page without a <video> at all.
            view.loadUrl(slot.url)
        }
        showHud(root)
        seekPage(liveOffset(offsetSeconds), PAGE_SEEK_TRIES)
    }

    /** Where the broadcast is now, for a player that has to be moved to it by hand. */
    private fun liveOffset(fallback: Long): Long {
        val now = Calendar.getInstance()
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return ChannelLive.playing(slots, minute, now.get(Calendar.SECOND))?.offsetSeconds ?: fallback
    }

    /**
     * The diagnostic line: the stage the channel is in, the page's own `<video>` state, and the
     * last thing the native player complained about. It is what makes a black screen readable.
     */
    private fun showHud(root: FrameLayout) {
        val text = hud ?: TextView(this).apply {
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(0xB3000000.toInt())
            setPadding(28, 16, 28, 16)
        }.also {
            hud = it
            // Below the dim overlay, like the page player it reports on.
            root.addView(
                it,
                root.indexOfChild(dimOverlay).coerceAtLeast(0),
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.TOP or Gravity.LEFT; topMargin = 20; leftMargin = 20 }
            )
        }
        if (text.text.isNullOrEmpty()) text.text = "المرحلة: تحميل الصفحة…"
    }

    private fun updateHud(page: String?) {
        val text = hud ?: return
        val stage = if (pageMode) "الصفحة" else "المشغّل"
        val detail = page ?: "…"
        text.text = "المرحلة: $stage · $detail"
        text.append(if (lastFailure.isEmpty()) "" else "\n$lastFailure")
    }

    /** Moves the page's own `<video>` to the broadcast position, retrying while it boots. */
    private fun seekPage(offsetSeconds: Long, tries: Int) {
        val view = pagePlayer ?: return
        if (pageMode && tries > 0) {
            val serverPage = ServerPageLink.isServerPage(onAirUrl.orEmpty())
            val script = """
                (function (t, serverPage) {
                  // A consent wall or a poster overlay stops the player from existing at all.
                  try {
                    var btns = document.querySelectorAll('button');
                    for (var i = 0; i < btns.length; i++) {
                      var s = (btns[i].innerText || '').trim();
                      if (s.indexOf('Accept') === 0 || s.indexOf('Agree') === 0 ||
                          s.indexOf('قبول') === 0 || s.indexOf('موافق') === 0) {
                        try { btns[i].click(); } catch (e) {}
                        break;
                      }
                    }
                  } catch (e) {}
                  try {
                    var ready = document.querySelector('video');
                    if (ready && ready.readyState >= 2) window.__novaServerDone = true;
                    // q-drama starts on the blocked liiivideo host. Step through the other
                    // buttons a few seconds apart, but never disturb a picture that is already up.
                    if (serverPage && !window.__novaServerDone) {
                      var now = Date.now();
                      var at = window.__novaServerAt || 0;
                      if (now - at >= 3500) {
                        var next = window.__novaServerTry || 1;
                        while (next <= 8 && !document.getElementById('server-btn-' + next)) next++;
                        if (next <= 8) {
                          window.__novaServerAt = now;
                          window.__novaServerTry = next + 1;
                          var b = document.getElementById('server-btn-' + next);
                          if (b) { try { b.click(); } catch (e) {} }
                        }
                      }
                    }
                    var v = document.querySelector('video');
                    if (!v) {
                      var pl = document.querySelector('[class*="play"], [aria-label*="lay"], [data-testid*="play"]');
                      if (pl) { try { pl.click(); } catch (e) {} }
                      return 0;
                    }
                    try { v.muted = false; } catch (e) {}
                    if (isFinite(t) && Math.abs(v.currentTime - t) > 5) { v.currentTime = t; }
                    if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function () {}); }
                    return 1;
                  } catch (e) { return -1; }
                })(""" + offsetSeconds + ", " + serverPage + ")"
            view.evaluateJavascript(script) { _ ->
                view.evaluateJavascript(PROBE_STATE) { state -> updateHud(state) }
            }
            handler.postDelayed({ seekPage(offsetSeconds, maxOf(tries - 1, 0)) }, PAGE_SEEK_MS)
        } else if (pageMode) {
            // The page is on its own now; the HUD keeps reporting so a stuck picture is readable.
            view.evaluateJavascript(PROBE_STATE) { state -> updateHud(state) }
            handler.postDelayed({ seekPage(offsetSeconds, 0) }, PAGE_SEEK_MS)
        }
    }

    /** Plays [url] at the live position the clock gives, and clears the loading message. */
    private fun play(url: String, fallbackOffsetSeconds: Long) {
        status.visibility = View.GONE
        val now = Calendar.getInstance()
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val offset = ChannelLive.playing(slots, minute, now.get(Calendar.SECOND))
            ?.offsetSeconds ?: fallbackOffsetSeconds
        start(url, offset)
    }

    /** Hands one URL to the player at the broadcast position, replacing whatever was on. */
    private fun start(url: String, offsetSeconds: Long) {
        playingUrl = url
        streamHeaders = headersByUrl[url].orEmpty()
        // The new programme is up: the boundary's little line has done its job.
        hideStatusLine()
        status.visibility = View.GONE
        val exo = player ?: return
        val item = MediaItem.Builder().setUri(url).build()
        exo.setMediaItem(item, offsetSeconds * 1000L)
        exo.prepare()
        exo.play()
    }

    /**
     * Pulls the channel file again, off the UI thread, and applies a schedule that changed while
     * the channel was on air: new start times, new clips, or a new logo. The clip being watched
     * survives if the new schedule still has it.
     */
    private fun refreshSchedule() {
        val repo = repository ?: return
        val current = channel ?: return
        // The lineup first (a renamed channel or a moved logo), then this channel's own file.
        repo.refreshNow { catalog ->
            if (isFinishing || isDestroyed) return@refreshNow
            val updated = catalog?.channels?.firstOrNull { it.id == current.id }
            if (updated != null && updated != channel) {
                val before = channel
                if (updated.logo != before?.logo) applyLogo(updated.logo)
                if (updated.fill != before?.fill) applyFill(updated.fill)
                channel = updated
                if (updated.ticker != before?.ticker) {
                    feedUrl = updated.ticker?.feed
                    newsItems = updated.ticker?.items.orEmpty()
                    feedItems = emptyList()
                    fetchNews()
                }
                if (updated.ticker != before?.ticker ||
                    updated.showClock != before?.showClock ||
                    updated.episode != before?.episode
                ) {
                    applyOverlays()
                }
                if (updated.episode != before?.episode) {
                    updateEpisode(slots.getOrNull(onAirIndex))
                }
            }
        }
        repo.schedule(current, force = true) { schedule ->
            if (isFinishing || isDestroyed) return@schedule
            applySchedule(schedule)
        }
    }

    /** A new schedule lands without a cut when the clip on air is still in it. */
    private fun applySchedule(schedule: ChannelSchedule?) {
        if (schedule == null || schedule.slots == slots) return
        slots = schedule.slots
        syncSchedule()
    }

    /**
     * Shows or hides the ticker and the clock as the viewer set them, falling back to what the
     * channel's own file asks for. Called on every change, so the panel shows its effect at once.
     */
    private fun applyOverlays() {
        dimOverlay.apply(overlaySettings.dimPercent)
        val current = channel ?: return
        val on = overlaySettings.tickerOn ?: (current.ticker?.enabled == true)
        val mode = overlaySettings.mode ?: current.ticker?.mode ?: TickerMode.MARQUEE
        val news = tickerItemsFor(current)
        shownCards = news
        // The channel's file styles the bar; the viewer's own presses win once they make one.
        newsTicker.apply(TickerLook.resolve(overlaySettings, current.ticker), mode, news)
        if (on && news.isNotEmpty() && !isFinishing && !isDestroyed) newsTicker.start() else newsTicker.stop()

        val visible = overlaySettings.clockOverride ?: current.showClock
        clock.visibility = if (visible) View.VISIBLE else View.GONE
        clock.textSize = overlaySettings.clockSizeSp.toFloat()
        // The whole channel is Thmanyah Sans, so the clock is too — no per-channel choice.
        clock.typeface = Thmanyah.typeface(this, Thmanyah.WEIGHT_MEDIUM)
        val placed = ClockPlacement.place(overlaySettings.clockAnchor, resources.displayMetrics.density)
        (clock.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            params.gravity = placed.gravity
            params.setMargins(placed.leftPx, placed.topPx, placed.rightPx, placed.bottomPx)
            clock.layoutParams = params
        }
    }

    /** The channel file's own scaling choice, e.g. `stretch` to fill the screen without bands. */
    private fun applyFill(fill: VideoFill?) {
        playerView.resizeMode = when (fill) {
            VideoFill.FIT, null -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoFill.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            VideoFill.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            // media3-ui 1.10 has no stretch constant: any mode outside its 0..4 switch measures
            // the content frame at the full view size, i.e. the picture is stretched to fill.
            VideoFill.STRETCH -> RESIZE_MODE_STRETCH
            VideoFill.FIXED_WIDTH -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
            VideoFill.FIXED_HEIGHT -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
        }
    }

    /**
     * What the bar carries: the channel's messages (or the feed's headlines), and — when the
     * channel asks for it — its programme guide, interleaved so both are seen.
     */
    private fun tickerItemsFor(current: Channel): List<String> {
        val messages = feedItems.ifEmpty { newsItems }
        if (current.ticker?.scheduleCards != true || slots.isEmpty()) return messages
        val cards = ProgramCards.build(slots, secondOfDay())
        return ProgramCards.interleave(cards, messages)
    }

    private fun secondOfDay(): Int {
        val now = Calendar.getInstance()
        return now.get(Calendar.HOUR_OF_DAY) * 3600 + now.get(Calendar.MINUTE) * 60 + now.get(Calendar.SECOND)
    }

    /** The channel's own headlines and its feed, fetched off the UI thread; failures keep the old. */
    private fun fetchNews() {
        val url = feedUrl ?: return
        val exec = io ?: return
        exec.execute {
            val body = NewsFetcher.fetch(url) ?: return@execute
            val parsed = NewsFeed.parse(body)
            if (parsed.isEmpty()) return@execute
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                feedItems = parsed
                applyOverlays()
            }
        }
    }

    private fun updateClock() {
        val now = Calendar.getInstance()
        val hour = when (val h = now.get(Calendar.HOUR)) {
            0 -> 12
            else -> h
        }
        val minute = now.get(Calendar.MINUTE).toString().padStart(2, '0')
        val suffix = if (now.get(Calendar.AM_PM) == Calendar.PM) halfDayPm else halfDayAm
        clock.text = "$hour:$minute$suffix"
    }

    private fun showStatus(message: String, retry: Boolean = false) {
        hideStatusLine()
        statusText.text = message
        status.visibility = View.VISIBLE
        retryButton.visibility = if (retry) View.VISIBLE else View.GONE
        if (retry) retryButton.requestFocus()
        if (retry) {
            // A failure on the screen is also written to the HUD, where it can be photographed.
            lastFailure = message
            showHud(findViewById(R.id.channelRoot))
            updateHud(null)
        }
    }

    /** The boundary's quiet message: it sits over the old picture without covering it. */
    private fun showStatusLine(message: String) {
        statusLine.text = message
        statusLine.visibility = View.VISIBLE
    }

    private fun hideStatusLine() {
        statusLine.visibility = View.GONE
    }

    /** A broadcast has no timeline: the seek keys do nothing, and BACK leaves the channel. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // MENU opens a small on-screen ruler for the logo: no rebuild, no GitHub edit, just the
        // remote in hand. LEFT/RIGHT move it, OK keeps the value, BACK puts it back.
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            when {
                editingLogo -> closeLogoEditor(save = false)
                panel.isOpen() -> panel.close()
                else -> {
                    val current = channel
                    panel.show(TickerLook.seed(overlaySettings, current?.ticker), current?.name.orEmpty())
                }
            }
            return true
        }
        // BACK closes the settings panel instead of leaving the channel.
        if (panel.isOpen() && keyCode == KeyEvent.KEYCODE_BACK) {
            panel.close()
            return true
        }
        if (editingLogo) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    nudgeLogo(-LOGO_STEP_DP)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    nudgeLogo(LOGO_STEP_DP)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER -> {
                    closeLogoEditor(save = true)
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    closeLogoEditor(save = false)
                    return true
                }
            }
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun logoPrefs() = getSharedPreferences(LOGO_PREFS, MODE_PRIVATE)

    private fun logoKey(id: String) = "right_$id"

    private fun openLogoEditor() {
        if (channel?.logo == null) return
        editingLogo = true
        logoRightBeforeEdit = savedLogoRight
        showLogoHint()
    }

    private fun nudgeLogo(deltaDp: Int) {
        val next = (currentLogoRight() + deltaDp).coerceIn(MIN_LOGO_DP, MAX_LOGO_DP)
        savedLogoRight = next
        layoutLogo()
        showLogoHint()
    }

    private fun showLogoHint() {
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        logoHint.text = getString(R.string.channel_logo_hint, currentLogoRight()) +
            if (version.isEmpty()) "" else "  ·  $version"
        logoHint.visibility = View.VISIBLE
    }

    private fun closeLogoEditor(save: Boolean) {
        editingLogo = false
        logoHint.visibility = View.GONE
        if (save && savedLogoRight != null) {
            logoPrefs().edit().putInt(logoKey(channelId), savedLogoRight!!).apply()
        } else {
            savedLogoRight = logoRightBeforeEdit
            layoutLogo()
        }
    }

    override fun onStart() {
        super.onStart()
        stopped = false
        player?.play()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        // On the way back in, the lineup may have been edited while the player was paused.
        handler.removeCallbacks(scheduleRefresher)
        handler.post(scheduleRefresher)
        if (overlaySettings.tickerOn ?: (channel?.ticker?.enabled == true)) newsTicker.start()
        handler.removeCallbacks(newsRefresher)
        handler.post(newsRefresher)
        handler.removeCallbacks(cardsRefresher)
        handler.post(cardsRefresher)
    }

    override fun onStop() {
        super.onStop()
        stopped = true
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(scheduleRefresher)
        handler.removeCallbacks(newsRefresher)
        handler.removeCallbacks(cardsRefresher)
        newsTicker.stop()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopped = true
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(scheduleRefresher)
        handler.removeCallbacks(newsRefresher)
        handler.removeCallbacks(cardsRefresher)
        newsTicker.stop()
        browser?.cancel()
        browser = null
        pagePlayer?.let { view ->
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        }
        pagePlayer = null
        playerView.player = null
        player?.release()
        player = null
        io?.shutdownNow()
        io = null
    }

    companion object {
        const val EXTRA_CHANNEL_ID = "channel_id"

        private const val TAG = "ChannelActivity"

        /** The embed player, which is what asks for a stream without a watch page's furniture. */
        private const val EMBED_PREFIX = "https://www.dailymotion.com/embed/video/"
        private const val EMBED_QUERY = "?autoplay=1&mute=1"
        private const val EMBED_PLAY = "?autoplay=1&mute=0"
        private const val PAGE_SEEK_MS = 2_000L

        /** What the page's own video element says about itself, for the HUD. */
        private val PROBE_STATE = """
            (function () {
              try {
                var vs = document.querySelectorAll('video');
                var v = vs[0];
                var frames = document.querySelectorAll('iframe').length;
                var body = (document.body ? (document.body.innerText || '') : '').replace(/\s+/g, ' ').slice(0, 90);
                var head = (document.title || '') + ' | frames=' + frames + ' | ';
                if (!v) return head + 'لا video | ' + body;
                return head + 'v=' + vs.length + ' rs=' + v.readyState + ' t=' + Math.round(v.currentTime || 0) +
                  ' paused=' + v.paused + ' err=' + (v.error ? v.error.code : '-') + ' net=' + v.networkState;
              } catch (e) { return 'js:' + e; }
            })()
        """.trimIndent()
        private const val PAGE_SEEK_TRIES = 15
        private const val TICK_MS = 1_000L

        /**
         * How early the next programme is minted: a page walk takes seconds and the signed URLs
         * live for hours, so three minutes is comfortably ahead without holding stale links.
         */
        private const val PREFETCH_SECONDS = 180L

        /** A blocked alternative server must cost one short timeout, not the whole programme. */
        private const val SERVER_CANDIDATE_TIMEOUT_MS = 4_000

        /** How often the channel file is re-read while the channel plays: an edit lands within it. */
        private const val SCHEDULE_CHECK_MS = 5 * 60 * 1000L

        /** How often the news feed is pulled again (the app's own cache follows the feed's ttl). */
        private const val NEWS_REFRESH_MS = 6 * 60 * 1000L

        /** How often the "الآن / التالي" cards are recomputed; they only redraw on a change. */
        private const val CARDS_REFRESH_MS = 60 * 1000L

        /** Stretch-to-fill: see [applyFill] — media3 treats anything outside 0..4 this way. */
        private const val RESIZE_MODE_STRETCH = 5

        /** The logo ruler: MENU opens it, LEFT/RIGHT step by [LOGO_STEP_DP], OK keeps it. */
        private const val LOGO_PREFS = "channel_logo_v2"
        private const val LOGO_STEP_DP = 20
        private const val MIN_LOGO_DP = 0
        private const val MAX_LOGO_DP = 1200
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
