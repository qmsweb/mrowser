package com.nova.browser.channels

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.nova.browser.R
import com.nova.browser.catalog.Channel
import com.nova.browser.home.FaviconLoader

/**
 * The Channels page: a grid of channel tiles (logo or its initial, the name under it). Focus-modal
 * like History, and rebuilt only when the lineup itself changes, because a rebuild destroys the
 * focused tile — the window would then hand focus to the page behind this overlay.
 */
class ChannelsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val grid: GridLayout
    private val emptyHint: TextView
    private val statusLine: TextView

    private var onOpen: (Channel) -> Unit = {}
    private var channels: List<Channel> = emptyList()
    private var shownIds: List<String> = emptyList()

    init {
        LayoutInflater.from(context).inflate(R.layout.channels_view, this, true)
        grid = findViewById(R.id.channelGrid)
        emptyHint = findViewById(R.id.channelsEmptyHint)
        statusLine = findViewById(R.id.channelsStatus)
    }

    fun bind(onOpen: (Channel) -> Unit) {
        this.onOpen = onOpen
    }

    fun show() {
        visibility = View.VISIBLE
        post { restoreFocus() }
    }

    fun hide() {
        visibility = View.GONE
    }

    /** Re-seat D-pad focus on the first tile. False when there is nothing to focus. */
    fun restoreFocus(): Boolean = grid.getChildAt(0)?.requestFocus() ?: false

    /** One line under the title: how many channels, and where the list came from. */
    fun showStatus(text: String) {
        statusLine.text = text
        statusLine.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Rebuilds only when the lineup changed: same channels in the same order keep their tiles. */
    fun render(list: List<Channel>) {
        channels = list
        emptyHint.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        val ids = list.map { it.id }
        if (ids == shownIds) return
        val focusedId = grid.focusedChild?.tag as String?
        shownIds = ids
        grid.removeAllViews()
        list.forEach { channel ->
            val tile = tile(channel)
            grid.addView(tile)
            if (channel.id == focusedId) tile.requestFocus()
        }
    }

    private fun tile(channel: Channel): View {
        val v = LayoutInflater.from(context).inflate(R.layout.channel_tile, grid, false)
        v.tag = channel.id
        v.setOnClickListener { onOpen(channel) }
        v.findViewById<TextView>(R.id.channelName).text = channel.name
        val logo = v.findViewById<ImageView>(R.id.channelLogo)
        val fallback = v.findViewById<ImageView>(R.id.channelFallback)
        // The cover is the tile's artwork; the logo (often a transparent wordmark) is the fallback
        // and the mark the player draws over the picture.
        val logoUrl = channel.cover ?: channel.logo?.url.orEmpty()
        if (logoUrl.isNotBlank()) {
            FaviconLoader.load(context, logoUrl, logoUrl) { bitmap ->
                if (bitmap != null && v.tag == channel.id) {
                    logo.setImageBitmap(bitmap)
                    logo.visibility = View.VISIBLE
                    fallback.visibility = View.GONE
                }
            }
        }
        // The tile is the focus target; its children are decoration.
        val group = v as android.view.ViewGroup
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            child.isFocusable = false
            child.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        return v
    }
}
