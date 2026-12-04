package com.nova.browser.channels

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * The channel's logo over the picture: a still image, or a transparent GIF playing at its own
 * frame rate.
 *
 * Android's `ImageView` does not animate GIFs, and the app takes no third-party dependencies, so
 * the frames come from the framework's own [Movie] decoder — the one API that plays GIF from
 * API 1 and honours the format's transparent index. It is driven from the view's own draw clock
 * (not a fixed frame timer), so a slow TV drops frames instead of drifting.
 */
class AnimatedLogoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var movie: Movie? = null
    private var bitmap: Bitmap? = null
    private var startedAt = 0L

    private val ticker = object : Runnable {
        override fun run() {
            invalidate()
            if (movie != null && isAttachedToWindow) postDelayed(this, FRAME_MS)
        }
    }

    /** A GIF (or any animated format [Movie] can read); restarts its loop from frame 0. */
    fun setMovie(bytes: ByteArray) {
        val decoded = Movie.decodeByteArray(bytes, 0, bytes.size)
        if (decoded == null) return
        movie = decoded
        bitmap = null
        startedAt = SystemClock.uptimeMillis()
        invalidate()
        schedule()
    }

    fun setBitmap(image: Bitmap) {
        movie = null
        bitmap = image
        invalidate()
    }

    fun clear() {
        removeCallbacks(ticker)
        movie = null
        bitmap = null
        invalidate()
    }

    private fun schedule() {
        removeCallbacks(ticker)
        if (movie != null) post(ticker)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        schedule()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val animation = movie
        if (animation != null) {
            val duration = animation.duration().coerceAtLeast(1)
            val elapsed = (SystemClock.uptimeMillis() - startedAt) % duration
            animation.setTime(elapsed.toInt())
            draw(movie = animation, canvas = canvas)
            return
        }
        bitmap?.let { draw(image = it, canvas = canvas) }
    }

    /** Fit the frame inside the view, centred, keeping its aspect ratio. */
    private fun draw(movie: Movie, canvas: Canvas) {
        val width = movie.width()
        val height = movie.height()
        if (width <= 0 || height <= 0) return
        val scale = min(this.width.toFloat() / width, this.height.toFloat() / height)
        val drawnW = width * scale
        val drawnH = height * scale
        canvas.save()
        canvas.translate((this.width - drawnW) / 2f, (this.height - drawnH) / 2f)
        canvas.scale(scale, scale)
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
    }

    private fun draw(image: Bitmap, canvas: Canvas) {
        if (image.width <= 0 || image.height <= 0) return
        val scale = min(this.width.toFloat() / image.width, this.height.toFloat() / image.height)
        val drawnW = image.width * scale
        val drawnH = image.height * scale
        canvas.drawBitmap(
            image, null,
            android.graphics.RectF(
                (this.width - drawnW) / 2f, (this.height - drawnH) / 2f,
                (this.width + drawnW) / 2f, (this.height + drawnH) / 2f
            ),
            null
        )
    }

    private companion object {
        /** ~30fps is what a GIF loop is authored for; a heavier file just repeats frames. */
        const val FRAME_MS = 33L
    }
}
