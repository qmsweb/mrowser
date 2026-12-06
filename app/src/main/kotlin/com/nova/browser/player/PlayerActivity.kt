package com.nova.browser.player

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.TrackSelectionDialogBuilder
import com.nova.browser.R
import com.nova.browser.data.SettingsRepository
import com.nova.browser.data.SettingsStore
import com.nova.browser.data.WatchEntry
import com.nova.browser.data.WatchStore
import com.nova.browser.stream.MediaMimeType
import com.nova.browser.stream.PlaybackRequest
import com.nova.browser.ui.DimDialog
import com.nova.browser.ui.DimOverlay
import com.nova.browser.web.DesktopUserAgent
import com.nova.browser.web.UrlHost
import java.util.Locale

@OptIn(UnstableApi::class)
class PlayerActivity : Activity() {

    private var player: ExoPlayer? = null
    private var subtitleController: SubtitleSyncController? = null
    private var playerView: PlayerView? = null
    private var timeLabel: TextView? = null
    private var dimOverlay: DimOverlay? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var request: PlaybackRequest? = null
    private var streamUrl: String? = null

    /** The stream this player opened, and the page's other candidates when it has any. */
    private var alternatives: List<PlaybackRequest> = emptyList()

    /** Where this stream would have resumed; dropped once it turns out to be live. */
    private var initialStartMs = 0L
    private var playbackStarted = false
    private var live = false
    private var errorDialog: AlertDialog? = null

    /** The set PlaybackHeaders built (Cookie stripped), kept for the single fallback attempt. */
    private var fullHeaders: Map<String, String> = emptyMap()

    // Shared with the browser, the read/write settings store: a dim level set here must reach the
    // page player's copy without a relaunch.
    private val settings: SettingsRepository by lazy { SettingsStore.of(this) }

    /** Repaints the custom progress label twice a second while the controller is visible. */
    private val timeTicker = object : Runnable {
        override fun run() {
            updateTimeLabel()
            uiHandler.postDelayed(this, TIME_TICK_MS)
        }
    }

    // Display-mode matching. The matcher runs once per stream (this activity is one stream);
    // the window's own preference before that is what onStop puts back, and onStart re-asks.
    private var displayModeMatched = false
    private var originalModeId = 0
    private var requestedModeId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.player_activity)
        val playerView = findViewById<PlayerView>(R.id.playerView)
        this.playerView = playerView
        timeLabel = findViewById(R.id.timeLabel)
        dimOverlay = findViewById<DimOverlay>(R.id.dimOverlay).also {
            it.apply(settings.get().dimPercent)
        }
        hideBuiltInTimeViews()

        val json = intent.getStringExtra(EXTRA_REQUEST) ?: run { finish(); return }
        val loaded = PlaybackRequest.fromJson(json)
        request = loaded
        streamUrl = loaded.url
        alternatives = readAlternatives()

        // The browser already built the full set (PlaybackHeaders): User-Agent, Accept, Referer
        // and Origin. Cookie is re-resolved per request host (via CookieManager) instead of being
        // sent blanket on every request, so a session cookie scoped to the stream host never rides
        // along to a different CDN/key/redirect host (cross-host session-cookie leak).
        fullHeaders = loaded.headers
            .filterKeys { !it.equals("Cookie", ignoreCase = true) }
            .toMutableMap()
            .apply {
                // Every handoff carries the browser's agent; older callers (a downloaded file)
                // have no headers at all, so give the request the same clean Chrome UA.
                if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    put("User-Agent", DesktopUserAgent.CLEAN_CHROME)
                }
            }
        val minimalHeaders = PlaybackAttempts.minimal(fullHeaders, Locale.getDefault().toLanguageTag())

        // Replace the built-in control-bar gear's menu with ours, so video Quality sits
        // alongside Audio and Speed in the same gear. Re-applied whenever the controls
        // re-appear (the player can reset its own listeners).
        // Subtitle on/off + track selection is NOT done via media3's CC button: with no player
        // text track, media3 keeps re-disabling/greying it (its updateAll() wins the ordering),
        // so it's hidden (show_subtitle_button=false) and we use our own button inside the sync box.
        // This wiring is view-level, so it survives the header retry building a new ExoPlayer.
        val syncBox = findViewById<View>(R.id.subSyncBox)
        val hasSubtitles = loaded.subtitles.isNotEmpty()
        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibility ->
                installControls()
                syncBox.visibility = if (hasSubtitles) visibility else View.GONE
                if (visibility == View.VISIBLE) showTimeLabel() else hideTimeLabel()
            }
        )
        playerView.post { installControls() }

        // A live stream must always start at its edge, so the item is set without a start
        // position; a VOD's saved position is applied once the timeline proves it is not live.
        // A continue-watching replay passes its position explicitly (it may be older than the
        // in-memory resume entry), and the in-memory resume is the fallback for a plain handoff.
        initialStartMs = intent.getLongExtra(EXTRA_START_MS, 0L).takeIf { it > 0L }
            ?: resumePositions.startFor(loaded.url)
        originalModeId = window.attributes.preferredDisplayModeId

        showDelay(findViewById(R.id.subSyncValue), 0L)
        findViewById<View>(R.id.subSyncSubs).setOnClickListener { showSubtitlePicker() }
        findViewById<View>(R.id.subSyncMinus).setOnClickListener { subtitleController?.adjust(-STEP_MS) }
        findViewById<View>(R.id.subSyncPlus).setOnClickListener { subtitleController?.adjust(STEP_MS) }

        startPlayback(minimalHeaders, attempt = 0)
    }

    /**
     * Build the player for one attempt and prepare it. Called from [onCreate] with the minimal
     * header set, and once more from the error listener with the full one: some CDNs (the
     * Spacetoon/OpenResty edge) answer 403 to a Referer, so the first try omits Referer and Origin
     * and they are only sent when that try fails with an HTTP status.
     *
     * A retry replaces the player wholesale — release, rebuild, prepare — but not the state that
     * does not belong to one ExoPlayer: the subtitle controller keeps its selection, cached cues
     * and delay, the view wiring stays, and the live badge and display mode are untouched.
     */
    private fun startPlayback(headers: Map<String, String>, attempt: Int) {
        val loaded = request ?: return
        val view = playerView ?: return
        // A mid-stream HTTP failure (a segment rather than the manifest) should not throw the
        // user back to the beginning: whatever was playing is where the new player resumes.
        if (!live) {
            player?.takeIf { it.currentPosition > 0 && it.duration != C.TIME_UNSET }?.let {
                initialStartMs = it.currentPosition
            }
        }
        val old = player
        player = null
        view.player = null
        subtitleController?.stop()
        old?.release()

        // DefaultMediaSourceFactory builds the source the request's MIME type asks for — HLS for
        // an .m3u8, DASH for an .mpd, progressive for a plain file. The player carries no text
        // track — side-loaded subtitles are rendered by SubtitleSyncController, not merged here.
        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)
            // Live HLS manifests and their segment hosts can be slower than the 8s default.
            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(READ_TIMEOUT_MS)
        val cookieManager = CookieManager.getInstance()
        val dataSourceFactory = ResolvingDataSource.Factory(httpFactory) { dataSpec ->
            val cookie = cookieManager.getCookie(dataSpec.uri.toString())
            if (cookie.isNullOrEmpty()) dataSpec
            else dataSpec.withAdditionalHeaders(mapOf("Cookie" to cookie))
        }
        // A finished download plays from its content:// or file:// URI, which only DefaultDataSource
        // opens. A web stream keeps the http-only factory: DefaultDataSource would also follow a
        // file:, content: or asset: URI that a hostile manifest lists, and read local data.
        val scheme = Uri.parse(loaded.url).scheme?.lowercase()
        val sourceFactory: DataSource.Factory =
            if (scheme == "content" || scheme == "file") {
                DefaultDataSource.Factory(this, dataSourceFactory)
            } else {
                dataSourceFactory
            }
        // A short retry policy on the source, before the player gives up on a segment: a flaky
        // CDN edge (one dropped segment) should not end the movie. The header retry below is a
        // separate, earlier step.
        val mediaSourceFactory = DefaultMediaSourceFactory(sourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(LOAD_RETRIES))
        // Many cheap TV boxes expose only a few hardware decoders. Without fallback a stream the
        // box could decode in software is reported as "unsupported format" instead.
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
        val exo = ExoPlayer.Builder(this, renderers)
            .setTrackSelector(DefaultTrackSelector(this))
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    // HLS live edges and slow segment hosts stall on the defaults; a deeper
                    // buffer trades a little memory for fewer rebuffers on a TV stick.
                    .setBufferDurationsMs(
                        BUFFER_MIN_MS, BUFFER_MAX_MS, BUFFER_PLAYBACK_MS, BUFFER_REBUFFER_MS
                    )
                    .build()
            )
            .build()
        player = exo
        view.player = exo
        timeLabel?.text = PlayerTimeLabel.format(0L, C.TIME_UNSET)
        hideBuiltInTimeViews()

        exo.setMediaItem(buildMediaItem(loaded))
        exo.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                matchDisplayMode(settle = false)
            }

            // First decoded frame: the last chance for a frame rate, so settle with what we have.
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                matchDisplayMode(settle = true)
            }

            override fun onPlayerError(error: PlaybackException) {
                retryWithFullHeadersOrShow(error, attempt)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    // The caller knows the handoff worked only once there is a timeline to play.
                    Player.STATE_READY -> {
                        if (!playbackStarted) {
                            playbackStarted = true
                            setResult(RESULT_OK)
                        }
                        detectLive()
                        applyInitialPosition()
                    }
                    // Played to the end: the next open starts over, and the stream leaves the
                    // continue-watching list (it is done, not resumable).
                    Player.STATE_ENDED -> request?.let {
                        resumePositions.clear(it.url)
                        WatchStore.of(this@PlayerActivity).remove(it.url)
                    }
                }
            }

            // TV ignores D-pad/touch during playback, so without this the system
            // sleep timeout fires mid-movie. Hold the wake lock only while actually
            // playing — a paused stream should still let the screen sleep.
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        })
        exo.prepare()

        val existing = subtitleController
        if (existing != null) {
            // Same controller, new player: keeps the chosen track, the fetched cues and the offset.
            existing.rebind(exo, headers)
        } else {
            val subtitleView = view.findViewById<SubtitleView>(androidx.media3.ui.R.id.exo_subtitles)
            val syncValue = findViewById<TextView>(R.id.subSyncValue)
            subtitleController = SubtitleSyncController(exo, subtitleView, loaded.subtitles, headers) { off ->
                showDelay(syncValue, off)
            }.also { it.start() }
        }
        installControls()
        updateSubsButton()
        exo.playWhenReady = true
    }

    private fun installControls() {
        val view = playerView ?: return
        view.findViewById<View?>(androidx.media3.ui.R.id.exo_settings)?.setOnClickListener {
            player?.let { showSettings(it) }
        }
        // Our own label replaces media3's pair on every controller rebuild.
        hideBuiltInTimeViews()
        if (live) applyLiveControls()
        else if (view.isControllerFullyVisible) showTimeLabel()
    }

    /**
     * Ask the display for the mode that fits the stream (DisplayModeMatcher decides), once its
     * video tracks are known. All the selected renditions are passed in, not just the one
     * playing: adaptive HLS starts on a small variant and climbs. A manifest without FRAME-RATE
     * leaves the tracks' rate unknown, so with rate matching on that waits for the decoder's
     * format at the first frame ([settle]) rather than giving up early. `preferredDisplayModeId` is
     * API 23 and switches resolution too, unlike media3's frame-rate strategy (seamless only,
     * API 30+). Most TVs blank for a moment on a switch, which is why both toggles are opt-in.
     */
    private fun matchDisplayMode(settle: Boolean) {
        if (displayModeMatched) return
        val p = player ?: return
        val formats = p.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
            .flatMap { g -> (0 until g.length).filter { g.isTrackSelected(it) }.map { g.getTrackFormat(it) } }
        val renditions = (formats + listOfNotNull(p.videoFormat))
            .map { DisplayModeMatcher.Video(it.width, it.height, it.frameRate) }
        val video = DisplayModeMatcher.target(renditions) ?: return
        val s = settings.get()
        if (!settle && s.matchFrameRate && video.fps == null) return
        displayModeMatched = true
        if (!s.matchFrameRate && !s.matchResolution) return

        @Suppress("DEPRECATION") // Activity.display is API 30; minSdk is 23
        val display = windowManager.defaultDisplay
        val modes = display.supportedModes.map { it.toMatcherMode() }
        val current = display.mode.toMatcherMode()
        val id = DisplayModeMatcher.pick(
            modes, current, video.fps, video.width, video.height, s.matchFrameRate, s.matchResolution
        )
        Log.d(TAG, "display modes=$modes current=$current video=$video -> ${id ?: "keep"}")
        if (id == null) return
        requestedModeId = id
        setPreferredDisplayMode(id)
    }

    private fun android.view.Display.Mode.toMatcherMode() =
        DisplayModeMatcher.Mode(modeId, physicalWidth, physicalHeight, refreshRate)

    private fun setPreferredDisplayMode(id: Int) {
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId == id) return
        attrs.preferredDisplayModeId = id
        window.attributes = attrs
    }

    private fun showSettings(p: ExoPlayer) {
        val items = arrayOf(
            getString(R.string.dim_row),
            getString(R.string.track_video),
            getString(R.string.track_audio),
            getString(R.string.speed)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showDim()
                    1 -> TrackSelectionDialogBuilder(this, items[1], p, C.TRACK_TYPE_VIDEO).build().show()
                    2 -> TrackSelectionDialogBuilder(this, items[2], p, C.TRACK_TYPE_AUDIO).build().show()
                    3 -> showSpeed(p)
                }
            }
            .show()
    }

    /** The gear's first row: one saved dim level for every surface, applied at once. */
    private fun showDim() {
        DimDialog.show(this, settings.get().dimPercent) { value ->
            settings.update(settings.get().copy(dimPercent = value))
            dimOverlay?.apply(value)
        }
    }

    private fun showSubtitlePicker() {
        val c = subtitleController ?: return
        val labels = (listOf(getString(R.string.subtitle_off)) + c.trackLabels()).toTypedArray()
        // Single-choice: the showing track (or Off) carries the checked dot and takes first focus.
        AlertDialog.Builder(this)
            .setTitle(R.string.track_subtitles)
            .setSingleChoiceItems(labels, c.selected() + 1) { dialog, which ->
                c.select(which - 1) // entry 0 = Off -> index -1
                updateSubsButton()
                dialog.dismiss()
            }
            .show()
    }

    // Our own subtitle button (in the sync box) — the CC badge is accent when a track is showing
    // (on the white focus disc too), light when off and dark on the disc.
    private fun updateSubsButton() {
        val on = subtitleController?.isShowing() == true
        findViewById<ImageView>(R.id.subSyncSubs).imageTintList =
            if (on) ColorStateList.valueOf(getColor(R.color.accent)) else getColorStateList(R.color.bar_icon_tint)
    }

    /** "Subtitle delay +0.5s": the label in the box's text colour, the number white and medium. */
    private fun showDelay(view: TextView, offsetMs: Long) {
        val label = getString(R.string.sub_sync_label)
        // A true minus sign: as wide as "+" in tabular figures, so the box doesn't shift.
        val number = getString(R.string.sub_sync_value, offsetMs / 1000.0).replace('-', '\u2212')
        view.text = SpannableStringBuilder(label).append(' ').append(
            number,
            ForegroundColorSpan(getColor(R.color.on_surface)),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        ).apply {
            setSpan(TypefaceSpan("sans-serif-medium"), length - number.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun showSpeed(p: ExoPlayer) {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.speed)
            .setSingleChoiceItems(labels, speeds.indexOfFirst { it == p.playbackParameters.speed }) { dialog, w ->
                p.setPlaybackSpeed(speeds[w])
                dialog.dismiss()
            }
            .show()
    }

    /** A live stream has no timeline to seek through: hide its controls and label it. */
    private fun detectLive() {
        if (live) return
        val p = player ?: return
        if (!p.isCurrentMediaItemLive && p.duration != C.TIME_UNSET) return
        live = true
        // It was opened with setMediaItem(item), so it is already at the live edge; drop any
        // saved position so a later open cannot resume behind it.
        initialStartMs = 0
        request?.let { resumePositions.clear(it.url) }
        p.seekToDefaultPosition()
        applyLiveControls()
    }

    /** Apply a VOD's saved position once the timeline has shown the stream is not live. */
    private fun applyInitialPosition() {
        if (live) return
        val p = player ?: return
        val start = initialStartMs
        if (start <= 0) return
        initialStartMs = 0
        p.seekTo(start)
    }

    private fun applyLiveControls() {
        findViewById<View>(R.id.liveBadge)?.visibility = if (live) View.VISIBLE else View.GONE
        val view = playerView ?: return
        listOf(
            androidx.media3.ui.R.id.exo_progress,
            androidx.media3.ui.R.id.exo_progress_placeholder,
            androidx.media3.ui.R.id.exo_position,
            androidx.media3.ui.R.id.exo_duration
        ).forEach { id -> view.findViewById<View>(id)?.visibility = View.GONE }
        // A live stream's clock is meaningless; a VOD keeps our own label.
        if (live) {
            hideTimeLabel()
        } else if (view.isControllerFullyVisible) {
            showTimeLabel()
        }
    }

    private fun hideBuiltInTimeViews() {
        val view = playerView ?: return
        view.findViewById<View?>(androidx.media3.ui.R.id.exo_position)?.visibility = View.GONE
        view.findViewById<View?>(androidx.media3.ui.R.id.exo_duration)?.visibility = View.GONE
    }

    private fun showTimeLabel() {
        val label = timeLabel ?: return
        if (live) {
            label.visibility = View.GONE
            return
        }
        label.visibility = View.VISIBLE
        updateTimeLabel()
        uiHandler.removeCallbacks(timeTicker)
        uiHandler.postDelayed(timeTicker, TIME_TICK_MS)
    }

    private fun hideTimeLabel() {
        uiHandler.removeCallbacks(timeTicker)
        timeLabel?.visibility = View.GONE
    }

    private fun updateTimeLabel() {
        val label = timeLabel ?: return
        if (live) {
            label.visibility = View.GONE
            return
        }
        val p = player ?: return
        label.text = PlayerTimeLabel.format(p.currentPosition, p.duration)
    }

    /**
     * An HTTP failure on the minimal header set may be the headers themselves (a Referer is
     * enough for Spacetoon's OpenResty), so the player gets one more try with the full set —
     * Referer and Origin included — before the user is told. Anything else, or a second failure,
     * is the stream's problem and goes straight to the dialog.
     */
    private fun retryWithFullHeadersOrShow(error: PlaybackException, attempt: Int) {
        if (isFinishing) return
        val status = httpResponseCode(error)
        val retry = PlaybackAttempts.shouldRetryWithFullSet(
            attempt,
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            status
        )
        if (!retry) {
            // The page offered other sources: try the next one before telling the user. Each
            // alternative carries the ones after it, so the chain is finite.
            if (alternatives.isNotEmpty()) {
                Log.i(TAG, "stream failed (${error.errorCodeName}); trying the page's next source")
                openAlternative(startMs = if (live) 0L else player?.currentPosition ?: 0L)
            } else {
                showPlaybackError(error)
            }
            return
        }
        Log.i(TAG, "attempt $attempt failed with HTTP $status; retrying with the full header set")
        startPlayback(fullHeaders, attempt + 1)
    }

    /**
     * A failed stream keeps the player open: closing it silently left the user staring at the
     * browser with no idea what happened. Retry the same URL, go back, or try another candidate
     * the sniffer collected.
     */
    private fun showPlaybackError(error: PlaybackException) {
        if (isFinishing) return
        errorDialog?.dismiss()
        // The player's own code name is the real reason (its localized message is often just the
        // wrapper); the host says which stream failed, and an HTTP failure also its status. The
        // compact URL on its own line makes the failing request identifiable at a glance.
        val message = getString(
            R.string.player_error_reason,
            error.errorCodeName,
            errorDetail(error)
        ) + "\n" + getString(R.string.player_error_url, compactErrorUrl(error))
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.player_error_title)
            .setPositiveButton(R.string.player_error_retry) { dialog, _ ->
                dialog.dismiss()
                retryPlayback()
            }
            .setNegativeButton(R.string.player_error_back) { dialog, _ ->
                dialog.dismiss()
                setResult(RESULT_CANCELED)
                finish()
            }
        if (alternatives.isNotEmpty()) {
            builder.setNeutralButton(R.string.player_error_other_source) { dialog, _ ->
                dialog.dismiss()
                openAlternative()
            }
        }
        // AlertDialog has only three button slots, so the fourth choice is a pill in the dialog's
        // content area: retry, back and another source keep their buttons and their behaviour.
        val content = LayoutInflater.from(builder.context).inflate(R.layout.player_error_dialog, null)
        content.findViewById<TextView>(R.id.playerErrorMessage).text = message
        content.findViewById<Button>(R.id.playerErrorInPage).setOnClickListener {
            errorDialog?.dismiss()
            setResult(RESULT_CANCELED, Intent().putExtra(EXTRA_RESUME_PAGE, true))
            finish()
        }
        builder.setView(content)
        errorDialog = builder.setCancelable(false).show()
        val positive = errorDialog?.getButton(AlertDialog.BUTTON_POSITIVE)
        positive?.post { positive.requestFocus() }
    }

    /** "host · HTTP 403": where the stream was and, for an HTTP failure, what the server answered. */
    private fun errorDetail(error: PlaybackException): String {
        val url = failedUrl(error)
        val host = UrlHost.of(url) ?: url
        val code = httpResponseCode(error)
        return if (code == null) host else "$host · " + getString(R.string.page_error_code_http, code)
    }

    /** scheme://host/path, query dropped and capped — the URL as the error dialog shows it. */
    private fun compactErrorUrl(error: PlaybackException): String =
        PlayerErrorUrl.compact(failedUrl(error))

    /**
     * The URL whose request failed. media3 keeps the DataSpec at the failing hop (a manifest's
     * segment or key request included); when the error carries none, the stream's own URL is it.
     */
    private fun failedUrl(error: PlaybackException): String {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth++ < MAX_ERROR_CAUSE_DEPTH) {
            if (cause is HttpDataSource.HttpDataSourceException) return cause.dataSpec.uri.toString()
            cause = cause.cause
        }
        return request?.url ?: streamUrl.orEmpty()
    }

    /** The response code media3 kept in the exception chain, when the failure was an HTTP one. */
    private fun httpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth++ < MAX_ERROR_CAUSE_DEPTH) {
            if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
            cause = cause.cause
        }
        return null
    }

    private fun retryPlayback() {
        val p = player ?: return
        // A live stream is always joined at the edge, never at the position it failed on.
        p.seekToDefaultPosition()
        p.prepare()
        p.playWhenReady = true
    }

    private fun openAlternative(startMs: Long = 0L) {
        val next = alternatives.firstOrNull() ?: return
        val rest = alternatives.drop(1)
        val intent = Intent(this, PlayerActivity::class.java)
            .putExtra(EXTRA_REQUEST, next.toJson())
        if (rest.isNotEmpty()) {
            intent.putExtra(EXTRA_ALTERNATIVES, rest.map { it.toJson() }.toTypedArray())
        }
        // A mid-stream failure keeps its place; a stream that never got a timeline has none.
        if (startMs > 0) intent.putExtra(EXTRA_START_MS, startMs)
        startActivity(intent)
        finish()
    }

    private fun readAlternatives(): List<PlaybackRequest> =
        intent.getStringArrayExtra(EXTRA_ALTERNATIVES)?.mapNotNull { json ->
            try {
                PlaybackRequest.fromJson(json)
            } catch (e: Exception) {
                Log.w(TAG, "ignoring a malformed alternative stream", e)
                null
            }
        } ?: emptyList()

    private fun buildMediaItem(request: PlaybackRequest): MediaItem =
        MediaItem.Builder()
            .setUri(request.url)
            // Null for a progressive file: the factory reads the container itself, and a query
            // string can hide the extension it would otherwise guess a manifest from.
            .setMimeType(MediaMimeType.of(request.url))
            .build()

    override fun onStart() {
        super.onStart()
        subtitleController?.resume()
        if (requestedModeId != 0) setPreferredDisplayMode(requestedModeId)
        if (!live && playerView?.isControllerFullyVisible == true) showTimeLabel()
    }

    // media3's PlayerView does not consume BACK, so the press that was meant to dismiss the
    // controls would close the player. Hide them first; exit only when they are already hidden.
    // The settings and subtitle dialogs take BACK themselves and never get here.
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        val view = playerView
        if (view != null && view.isControllerFullyVisible) {
            view.hideController()
            return
        }
        super.onBackPressed()
    }

    override fun onStop() {
        savePosition()
        hideTimeLabel()
        super.onStop()
        setPreferredDisplayMode(originalModeId)
        player?.playWhenReady = false
        subtitleController?.stop()
    }

    private fun savePosition() {
        val p = player ?: return
        val url = streamUrl ?: return
        // A live stream has nothing to resume, and a resume position saved from before it was
        // known to be live must not come back.
        if (live) {
            resumePositions.clear(url)
            WatchStore.of(this).remove(url)
            return
        }
        // No timeline yet (left while still loading, or failed before it loaded): nothing is
        // known about this stream, so keep whatever was saved rather than forget it.
        if (p.duration == C.TIME_UNSET) return
        resumePositions.record(url, p.currentPosition, p.duration, p.isCurrentMediaItemLive)
        // The durable list follows the in-memory one: a stream worth resuming is recorded,
        // anything else (finished, too early, or live) is removed.
        val resumable = !p.isCurrentMediaItemLive && p.duration > 0 &&
            p.currentPosition >= ResumePositions.MIN_POSITION_MS &&
            p.currentPosition < p.duration - ResumePositions.END_MARGIN_MS
        val watch = WatchStore.of(this)
        if (resumable) {
            val loaded = request ?: return
            watch.record(
                WatchEntry(
                    url = url,
                    title = loaded.title,
                    requestJson = loaded.toJson(),
                    positionMs = p.currentPosition,
                    durationMs = p.duration,
                    updatedAt = System.currentTimeMillis(),
                    pageName = loaded.pageName
                )
            )
        } else {
            watch.remove(url)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacks(timeTicker)
        errorDialog?.dismiss()
        errorDialog = null
        setPreferredDisplayMode(originalModeId)
        subtitleController?.stop()
        subtitleController = null
        player?.release()
        player = null
        playerView = null
        request = null
    }

    companion object {
        const val EXTRA_REQUEST = "mrowser.request"
        const val EXTRA_ALTERNATIVES = "mrowser.alternatives"
        /** Where to start this stream, overriding the in-memory resume position (continue watching). */
        const val EXTRA_START_MS = "mrowser.startMs"
        /** "Continue in page": finish without tearing the browser's page down. */
        const val EXTRA_RESUME_PAGE = "mrowser.resumePage"
        private const val STEP_MS = 500L
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val LOAD_RETRIES = 3
        // Buffer: at least 15s loaded, up to 60s, start after 2s, refill after a stall to 4s.
        private const val BUFFER_MIN_MS = 15_000
        private const val BUFFER_MAX_MS = 60_000
        private const val BUFFER_PLAYBACK_MS = 2_000
        private const val BUFFER_REBUFFER_MS = 4_000
        private const val MAX_ERROR_CAUSE_DEPTH = 10
        /** Twice a second: smooth enough for a clock, cheap enough for a TV box. */
        private const val TIME_TICK_MS = 500L
        private const val TAG = "PlayerActivity"

        // Process-wide, so it outlives each PlayerActivity: BACK finishes the player, and the
        // next Play synced starts a new one.
        private val resumePositions = ResumePositions()
    }
}
