package com.nova.browser.channels

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.nova.browser.R
import com.nova.browser.catalog.Channel
import com.nova.browser.catalog.ChannelFetcher
import com.nova.browser.catalog.ChannelLive
import com.nova.browser.catalog.ChannelRepository
import com.nova.browser.catalog.ChannelStore
import com.nova.browser.home.FaviconLoader
import com.nova.browser.web.DesktopUserAgent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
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
    private lateinit var logo: ImageView
    private lateinit var status: View
    private lateinit var statusText: TextView
    private lateinit var retryButton: Button

    /** The slot on air, so a schedule change is noticed once; and its URL, so a retry is a retry. */
    private var onAirIndex = -1
    private var onAirUrl: String? = null

    private val handler = Handler(Looper.getMainLooper())
    // 12-hour clock in Arabic: Arabic-Indic digits and the ص/م marker the locale provides.
    private val clockFormat = SimpleDateFormat("h:mm:ss a", Locale.forLanguageTag("ar"))

    private val ticker = object : Runnable {
        override fun run() {
            updateClock()
            syncSchedule()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.channel_activity)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        playerView = findViewById(R.id.channelPlayerView)
        clock = findViewById(R.id.channelClock)
        logo = findViewById(R.id.channelLogo)
        status = findViewById(R.id.channelStatus)
        statusText = findViewById(R.id.channelStatusText)
        retryButton = findViewById(R.id.channelRetryButton)
        retryButton.setOnClickListener { channel?.let(::startChannel) }

        val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID)
        if (channelId.isNullOrBlank()) {
            showStatus(getString(R.string.channel_missing))
            return
        }
        val executor = Executors.newSingleThreadExecutor()
        io = executor
        val repo = ChannelRepository(
            store = ChannelStore(File(filesDir, "channels.json")),
            fetch = ChannelFetcher::fetch,
            io = executor,
            main = { task -> runOnUiThread(task) },
            now = { System.currentTimeMillis() }
        )
        repository = repo
        showStatus(getString(R.string.channel_loading))
        repo.load { catalog ->
            if (isFinishing || isDestroyed) return@load
            val found = catalog?.channels?.firstOrNull { it.id == channelId }
            if (found == null) {
                showStatus(getString(R.string.channel_unavailable))
                repo.load { retry ->
                    val again = retry?.channels?.firstOrNull { it.id == channelId }
                    if (again != null && !isFinishing) startChannel(again)
                }
            } else {
                startChannel(found)
            }
        }
    }

    private fun startChannel(found: Channel) {
        channel = found
        onAirIndex = -1
        onAirUrl = null
        if (found.logo.isNotBlank()) {
            FaviconLoader.load(this, found.logo, found.logo) { bitmap ->
                if (bitmap != null && !isFinishing) {
                    logo.setImageBitmap(bitmap)
                    logo.visibility = View.VISIBLE
                }
            }
        }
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

    private fun buildPlayer(): ExoPlayer {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(DesktopUserAgent.CLEAN_CHROME)
            .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(READ_TIMEOUT_MS)
            .setAllowCrossProtocolRedirects(true)
        val source = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(source)
            .build()
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                showStatus(getString(R.string.channel_error), retry = true)
            }

            // A clip shorter than its slot runs out mid-programme: a real channel would still be
            // on air, so the same programme restarts at the position the clock gives it.
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) syncSchedule(force = true)
            }
        })
        return exo
    }

    /** Puts the clip the clock says is on air on screen, at its own live offset. */
    private fun syncSchedule(force: Boolean = false) {
        val ch = channel ?: return
        val exo = player ?: return
        val now = Calendar.getInstance()
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val onAir = ChannelLive.playing(ch.slots, minute, now.get(Calendar.SECOND)) ?: return
        val slot = onAir.slot
        if (!force && onAir.index == onAirIndex && slot.url == onAirUrl) return
        onAirIndex = onAir.index
        onAirUrl = slot.url
        val item = MediaItem.Builder().setUri(slot.url).build()
        exo.setMediaItem(item, onAir.offsetSeconds * 1000L)
        exo.prepare()
        exo.play()
    }

    private fun updateClock() {
        clock.text = clockFormat.format(Date())
    }

    private fun showStatus(message: String, retry: Boolean = false) {
        statusText.text = message
        status.visibility = View.VISIBLE
        retryButton.visibility = if (retry) View.VISIBLE else View.GONE
        if (retry) retryButton.requestFocus()
    }

    /** A broadcast has no timeline: the seek keys do nothing, and BACK leaves the channel. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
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

    override fun onStart() {
        super.onStart()
        player?.play()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(ticker)
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        playerView.player = null
        player?.release()
        player = null
        io?.shutdownNow()
        io = null
    }

    companion object {
        const val EXTRA_CHANNEL_ID = "channel_id"
        private const val TICK_MS = 1_000L
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
