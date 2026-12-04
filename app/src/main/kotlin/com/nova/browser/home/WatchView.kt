package com.nova.browser.home

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.nova.browser.R
import com.nova.browser.data.WatchEntry
import com.nova.browser.data.WatchRepository
import com.nova.browser.web.PageName
import com.nova.browser.web.UrlHost

/**
 * Continue-watching overlay: a heading, Clear all and one row per stream the player left
 * part-way, newest first. Laid out like History, and focus-modal for the same reason: a second
 * visible overlay would steal the window-global D-pad focus.
 */
class WatchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val list: LinearLayout
    private val emptyHint: TextView
    private val clearButton: Button

    private var repository: WatchRepository? = null
    private var onPlay: (WatchEntry) -> Unit = {}
    private var onRemove: (WatchEntry) -> Unit = {}
    private var onClear: () -> Unit = {}
    private var now: () -> Long = { System.currentTimeMillis() }

    init {
        LayoutInflater.from(context).inflate(R.layout.watch_view, this, true)
        list = findViewById(R.id.watchList)
        emptyHint = findViewById(R.id.watchEmptyHint)
        clearButton = findViewById(R.id.watchClearButton)
        clearButton.setOnClickListener { onClear() }
    }

    fun bind(
        repository: WatchRepository,
        onPlay: (WatchEntry) -> Unit,
        onRemove: (WatchEntry) -> Unit,
        onClear: () -> Unit,
        now: () -> Long = { System.currentTimeMillis() }
    ) {
        this.repository = repository
        this.onPlay = onPlay
        this.onRemove = onRemove
        this.onClear = onClear
        this.now = now
    }

    fun show() {
        visibility = View.VISIBLE
        refresh()
        // Post: see HomeView.show — a sync requestFocus before layout can no-op.
        post { restoreFocus() }
    }

    fun hide() {
        visibility = View.GONE
    }

    /** Re-seat D-pad focus on the first row (or Clear all). Returns false on failure. */
    fun restoreFocus(): Boolean = (list.getChildAt(0) ?: clearButton).requestFocus()

    fun refresh() {
        val items = repository?.findAll().orEmpty().sortedByDescending { it.updatedAt }
        // Captured before the rows go: removing the focused row moves focus out of this view,
        // and the window would hand it to the page behind the overlay (#32).
        val focusedUrl = list.focusedChild?.tag as? String
        list.removeAllViews()
        emptyHint.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        val nowMs = now()
        items.forEach { list.addView(row(it, nowMs)) }
        if (focusedUrl == null) return
        val same = (0 until list.childCount).map(list::getChildAt).firstOrNull { it.tag == focusedUrl }
        (same ?: list.getChildAt(0) ?: clearButton).requestFocus()
    }

    private fun row(entry: WatchEntry, nowMs: Long): View {
        val v = LayoutInflater.from(context).inflate(R.layout.watch_row, list, false)
        v.tag = entry.url
        val title = v.findViewById<TextView>(R.id.watchRowTitle)
        val meta = v.findViewById<TextView>(R.id.watchRowMeta)
        val time = v.findViewById<TextView>(R.id.watchRowTime)
        val progress = v.findViewById<ProgressBar>(R.id.watchRowProgress)
        val remove = v.findViewById<TextView>(R.id.watchRowRemove)

        title.text = PageName.display(entry.pageName, entry.title)
        // The page the stream came from, not the CDN that serves it.
        val host = UrlHost.of(entry.title) ?: UrlHost.of(entry.url) ?: entry.url
        meta.text = "$host · ${WatchFormat.remaining(entry.durationMs, entry.positionMs)}"
        time.text = RelativeTime.format(nowMs - entry.updatedAt)
        progress.progress = WatchFormat.progressPermille(entry.durationMs, entry.positionMs)

        v.setOnClickListener { onPlay(entry) }
        remove.setOnClickListener { onRemove(entry) }
        // Focus highlight comes from row_bg's state_focused; no scale, so full-width rows never
        // overflow the screen edges.
        return v
    }
}
