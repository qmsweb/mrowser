package com.ipvio.stream

import android.content.Context
import android.content.ContextWrapper
import android.view.TextureView
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.delay

/**
 * T-104: the running preview player, so the full player can stop it before it opens its own connection (many providers
 * allow one connection per login). [stopNow] is called by `MainActivity.start`; leaving the home screen releases it too.
 */
object LivePreviewHub {
    @Volatile var player: ExoPlayer? = null

    fun stopNow() {
        runCatching { player?.stop() }
    }
}

private fun activityOf(c: Context): ComponentActivity? = when (c) {
    is ComponentActivity -> c
    is ContextWrapper -> activityOf(c.baseContext)
    else -> null
}

/**
 * T-104: muted preview of a live channel in the big preview of the home screen. Starts after
 * [BillboardLogic.LIVE_PREVIEW_DELAY_MS] of rest on the channel while [active] is true; fades in with the first frame.
 *
 * Ends when [active] turns false (the focus left the live card, the preview fades out, the home screen is hidden), when
 * the channel changes, when the app goes to the background, and when the full player starts ([LivePreviewHub]).
 * No sound: the audio track is not even selected. At most 720p and a small buffer. On an error it ends silently (the
 * channel logo stays). A TextureView is used so the preview's gradients and text are drawn over the video.
 */
@Composable
fun LivePreview(item: Item, active: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lifecycle = remember(ctx) { activityOf(ctx) }?.lifecycle
    var resumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_PAUSE -> resumed = false
                Lifecycle.Event.ON_RESUME -> resumed = true
                else -> {}
            }
        }
        lifecycle?.addObserver(obs)
        onDispose { lifecycle?.removeObserver(obs) }
    }
    val run = active && resumed && !DevicePerf.reduceVisuals && !DemoMode.active && item.kind == Kind.LIVE
    var started by remember(item.id, run) { mutableStateOf(false) }
    LaunchedEffect(item.id, run) {
        if (!run) return@LaunchedEffect
        delay(BillboardLogic.LIVE_PREVIEW_DELAY_MS)
        started = true
    }
    if (!started) return
    var shown by remember(item.id) { mutableStateOf(false) }
    var failed by remember(item.id) { mutableStateOf(false) }
    val player = remember(item.id) {
        runCatching {
            val http = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(12_000)
            val lc = DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_500, 8_000, 1_000, 1_500)
                .setTargetBufferBytes(6 * 1024 * 1024)
                .build()
            ExoPlayer.Builder(ctx, SoftAudio.factory(ctx))
                .setLoadControl(lc)
                .setMediaSourceFactory(DefaultMediaSourceFactory(ctx).setDataSourceFactory(HostFailover.DataSourceWrapper.Factory(DefaultDataSource.Factory(ctx, http))))
                .build()
                .also { p ->
                    p.volume = 0f
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .setMaxVideoSize(BillboardLogic.LIVE_PREVIEW_MAX_W, BillboardLogic.LIVE_PREVIEW_MAX_H)
                        .setMaxVideoBitrate(BillboardLogic.LIVE_PREVIEW_MAX_BITRATE)
                        .build()
                    p.addListener(object : Player.Listener {
                        override fun onRenderedFirstFrame() { shown = true }
                        override fun onPlayerError(error: PlaybackException) { failed = true; runCatching { p.stop() } }
                    })
                }
        }.getOrNull()
    } ?: return
    DisposableEffect(player) {
        LivePreviewHub.player = player
        onDispose {
            runCatching { player.stop() }
            runCatching { player.release() }
            if (LivePreviewHub.player === player) LivePreviewHub.player = null
        }
    }
    LaunchedEffect(player) {
        // Stalker portal: the real address comes from the portal only now (as in the player)
        val url = runCatching { if (StalkerLogic.isItem(item.url)) StalkerApi.resolve(ctx, item.url) else item.url }.getOrNull()
        if (url == null || !openStream(player, url, C.TIME_UNSET)) failed = true
    }
    val a by animateFloatAsState(if (shown && !failed) 1f else 0f, tween(if (Look.motion == 0) 0 else 500), label = "livePreview")
    // T-105: a still picture of the channel for its card, a moment after the preview shows a picture
    val texture = remember(item.id) { arrayOfNulls<TextureView>(1) }
    LaunchedEffect(item.id, shown) {
        if (!shown) return@LaunchedEffect
        delay(3_000)
        texture[0]?.let { tv -> runCatching { LiveStills.captureTexture(ctx, tv, item.id) } }
    }
    AndroidView(
        factory = { c -> TextureView(c).also { tv -> texture[0] = tv; player.setVideoTextureView(tv) } },
        modifier = modifier.graphicsLayer { alpha = a }
    )
}
