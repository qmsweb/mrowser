package com.nova.browser.channels

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView

/**
 * The channel's news bar, laid over the picture: a strip near the bottom of the screen carrying
 * one headline at a time.
 *
 * Two modes, as the channels do it:
 *  - **marquee** — the headline travels in from the left edge and out of the right one, then the
 *    next one follows;
 *  - **card** — one headline stands still for the configured seconds, then fades to the next.
 *
 * The geometry (how far from the bottom, and from the right and left) and the look (colours, font,
 * text size, strip height, speed) come from [OverlaySettings]; the headlines come from the
 * channel's file or its feed. This view only draws: it never fetches and holds no prefs.
 */
class NewsTickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val bar = FrameLayout(context)
    private val label = TextView(context).apply {
        maxLines = 1
        isSingleLine = true
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var look: TickerLook.Look = TickerLook.resolve(OverlaySettings(), null)
    private var mode = TickerMode.MARQUEE
    private var items: List<String> = emptyList()
    private var index = 0
    private var running = false
    private var animator: ValueAnimator? = null
    private var cardTick: Runnable? = null

    init {
        visibility = View.GONE
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        // The bar is the clipping box: a marquee's text is wider than it and slides through it.
        bar.clipChildren = true
        bar.addView(
            label,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
        )
        addView(
            bar,
            LayoutParams(LayoutParams.MATCH_PARENT, 0).apply { gravity = Gravity.BOTTOM }
        )
    }

    /** Applies the viewer's look and the current headlines; (re)starts the animation if running. */
    fun apply(look: TickerLook.Look, mode: TickerMode, items: List<String>) {
        this.look = look
        this.mode = mode
        this.items = items.filter { it.isNotBlank() }
        index = 0
        renderChrome()
        if (running) restart()
    }

    fun start() {
        if (items.isEmpty()) {
            visibility = View.GONE
            return
        }
        running = true
        visibility = View.VISIBLE
        restart()
    }

    fun stop() {
        running = false
        cancelAnimation()
        handler.removeCallbacksAndMessages(null)
        visibility = View.GONE
    }

    fun hasNews(): Boolean = items.isNotEmpty()

    // ---------------------------------------------------------------- drawing

    private fun renderChrome() {
        // The activity resolves the colours before handing the settings over; the defaults are
        // only a belt-and-braces for a caller that did not.
        label.setTextColor(look.textColor)
        label.textSize = look.textSizeSp.toFloat()
        label.typeface = typefaceOf(look.font)
        label.setPadding(dpx(20), 0, dpx(20), 0)
        bar.background = GradientDrawable().apply {
            setColor(look.bgColor)
            cornerRadius = dpx(4).toFloat()
        }
        applyInsets()
    }

    private fun applyInsets() {
        val insets = TickerLayout.resolve(
            look.heightDp, look.bottomDp, look.leftDp, look.rightDp,
            resources.displayMetrics.density, width
        )
        val params = bar.layoutParams as? LayoutParams ?: LayoutParams(LayoutParams.MATCH_PARENT, 0)
        params.height = insets.heightPx
        params.gravity = Gravity.BOTTOM
        // LTR margins: "start" would flip with the locale, and the bar's own insets are pixels.
        params.setMargins(insets.leftPx, 0, insets.rightPx, insets.bottomPx)
        bar.layoutParams = params
        bar.requestLayout()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) applyInsets()
    }

    private fun typefaceOf(font: TickerFont): Typeface = when (font) {
        TickerFont.SYSTEM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        TickerFont.THMANYAH -> Thmanyah.typeface(context)
    }

    private fun dpx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    // -------------------------------------------------------------- animation

    private fun restart() {
        cancelAnimation()
        renderChrome()
        index = 0
        // The bar's width is only known after a layout pass; the animation needs it.
        bar.post { if (running) next() }
    }

    private fun next() {
        if (!running || items.isEmpty()) return
        label.text = items[index % items.size]
        label.translationX = 0f
        when (mode) {
            TickerMode.MARQUEE -> {
                // The whole headline scrolls: it must keep its own width, not the bar's.
                label.maxWidth = Int.MAX_VALUE
                label.ellipsize = null
                label.alpha = 1f
                marquee()
            }
            TickerMode.CARD -> {
                // Standing still inside the bar: a long headline ends in an ellipsis instead
                // of being cut at the edge.
                label.maxWidth = (bar.width - dpx(40)).coerceAtLeast(dpx(40))
                label.ellipsize = TextUtils.TruncateAt.END
                label.alpha = 0f
                card()
            }
        }
    }

    /** In from the left edge, out of the right one — the direction Arabic channels use. */
    private fun marquee() {
        label.post {
            if (!running) return@post
            val textWidth = label.width.toFloat()
            val barWidth = bar.width.toFloat()
            if (textWidth <= barWidth) {
                // Short enough to stand still: centre it and hold it like a card.
                label.translationX = (barWidth - textWidth) / 2f
                handler.postDelayed({ advance() }, TickerSequence.holdMs(look.holdSeconds))
                return@post
            }
            val from = -textWidth
            val to = barWidth
            val speedPx = (look.speedDp * resources.displayMetrics.density).coerceAtLeast(1f)
            val duration = ((to - from) / speedPx * 1000f).toLong().coerceIn(1200L, 90_000L)
            animator = ValueAnimator.ofFloat(from, to).apply {
                this.duration = duration
                interpolator = LinearInterpolator()
                addUpdateListener { label.translationX = it.animatedValue as Float }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (running) advance()
                    }
                })
                start()
            }
        }
    }

    /** One headline, one bar, for the configured seconds, then a soft fade to the next. */
    private fun card() {
        label.animate().alpha(1f).setDuration(240L).start()
        val hold = TickerSequence.holdMs(look.holdSeconds)
        cardTick = Runnable {
            if (!running) return@Runnable
            label.animate().alpha(0f).setDuration(220L).withEndAction {
                if (running) advance()
            }.start()
        }
        handler.postDelayed(cardTick!!, hold)
    }

    private fun advance() {
        if (!running || items.isEmpty()) return
        index++
        label.translationX = 0f
        label.alpha = 1f
        handler.removeCallbacksAndMessages(null)
        cancelAnimationKeepingLabel()
        next()
    }

    private fun cancelAnimation() {
        animator?.cancel()
        animator = null
        cardTick?.let { handler.removeCallbacks(it) }
        cardTick = null
        label.animate().cancel()
        label.alpha = 1f
        label.translationX = 0f
    }

    /** [advance] already reset the label's animation; this only drops the pending callbacks. */
    private fun cancelAnimationKeepingLabel() {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
        cardTick?.let { handler.removeCallbacks(it) }
        cardTick = null
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stop()
    }
}

/** Cached Thmanyah Sans faces, loaded from `assets/fonts` (works below API 26 too). */
object Thmanyah {
    private var regular: Typeface? = null
    private var medium: Typeface? = null
    private var bold: Typeface? = null

    fun typeface(context: Context, weight: Int = WEIGHT_REGULAR): Typeface {
        val face = when (weight) {
            WEIGHT_BOLD -> bold ?: load(context, "fonts/thmanyahsans-Bold.otf").also { bold = it }
            WEIGHT_MEDIUM -> medium ?: load(context, "fonts/thmanyahsans-Medium.otf").also { medium = it }
            else -> regular ?: load(context, "fonts/thmanyahsans-Regular.otf").also { regular = it }
        }
        return face ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun load(context: Context, path: String): Typeface? = runCatching {
        Typeface.createFromAsset(context.assets, path)
    }.getOrNull()

    const val WEIGHT_REGULAR = 0
    const val WEIGHT_MEDIUM = 1
    const val WEIGHT_BOLD = 2
}
