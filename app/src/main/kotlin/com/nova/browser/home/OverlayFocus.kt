package com.nova.browser.home

/**
 * Pure focus-recovery rule for the six overlays, the page-error screen and the
 * page behind them.
 *
 * D-pad focus search is window-global and the root layout's first focusable child
 * is [com.nova.browser.web.CursorLayout], so whenever something destroys the focused
 * view — rebuilding the favorites grid after an edit, say — the window's fallback
 * drops focus onto the page *behind* a still-visible overlay. Focus is not null
 * then, just in the wrong subtree, and the arrows drive the hidden cursor instead
 * of the overlay. This states where focus belongs; `MainActivity` maps its views
 * to [Zone]s and re-seats it.
 */
object OverlayFocus {

    /** A view tree D-pad focus can sit in. [NONE] is "nothing focused at all". */
    enum class Zone { SETTINGS, HISTORY, WATCH, DOWNLOADS, CHANNELS, HOME, ERROR, PAGE, RAIL, NONE }

    /**
     * The zone that should own focus for what is on screen, or null when [focus]
     * already sits there and nothing needs re-seating.
     *
     * Overlays are focus-modal (only one is ever visible), but the flags are ranked
     * so a transient double-visible state still resolves the same way every time:
     * settings, history, watch, downloads, channels, home.
     * The error screen ([com.nova.browser.web.PageErrorView]) stands in for the page, so
     * it ranks below every overlay and above the page.
     */
    fun recoveryTarget(
        settingsVisible: Boolean,
        historyVisible: Boolean,
        watchVisible: Boolean,
        downloadsVisible: Boolean,
        channelsVisible: Boolean,
        homeVisible: Boolean,
        errorVisible: Boolean,
        focus: Zone
    ): Zone? {
        // The rail is window chrome, not an overlay: it is on screen in every state and reachable
        // from all of them, so focus on it is never "wrong" and must not be pulled away.
        if (focus == Zone.RAIL) return null
        val owner = when {
            settingsVisible -> Zone.SETTINGS
            historyVisible -> Zone.HISTORY
            watchVisible -> Zone.WATCH
            downloadsVisible -> Zone.DOWNLOADS
            channelsVisible -> Zone.CHANNELS
            homeVisible -> Zone.HOME
            errorVisible -> Zone.ERROR
            else -> Zone.PAGE
        }
        return owner.takeIf { it != focus }
    }
}
