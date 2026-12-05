package com.nova.browser.remote

import android.content.res.AssetManager

/**
 * The process-wide owner of the pairing server.
 *
 * The server used to live exactly as long as the QR dialog did, so the first link that started
 * playback dismissed the dialog (onStop) and the phone's page went dead — it could not send a
 * second link, and a page kept open in the phone's browser stopped answering. Here it starts with
 * the browser and lasts until the Activity finishes for good: the address printed on the QR keeps
 * working while the player is in front, and only [stop] (app exit) closes the socket.
 *
 * The Activity hands over its link handler and favorites reader; both are read on the server's
 * worker thread, so the handler posts to the UI thread itself.
 */
object RemoteLinkHost {

    @Volatile private var handler: ((String) -> Unit)? = null

    /** The open QR dialog, if any, so it can confirm an arrival on screen. */
    @Volatile private var arrival: ((String) -> Unit)? = null

    private var favoritesProvider: () -> List<Pair<String, String>> = { emptyList() }
    private var assets: AssetManager? = null

    @Volatile private var server: RemoteServer? = null

    @Volatile private var port: Int = 0

    /**
     * Starts the server once per process and points it at [onLink]. Safe to call again after an
     * Activity recreate: the running socket and its port are kept, only the handlers change.
     */
    @Synchronized
    fun start(
        onLink: (String) -> Unit,
        favorites: () -> List<Pair<String, String>>,
        assets: AssetManager
    ): Int? {
        handler = onLink
        favoritesProvider = favorites
        this.assets = assets
        val running = port
        if (running != 0 && server != null) return running
        val created = RemoteServer(
            onLink = { url ->
                arrival?.invoke(url)
                handler?.invoke(url)
            },
            favorites = { favoritesProvider() },
            // The pairing page's font and logo. Only these names are ever asked for.
            asset = { name ->
                runCatching {
                    assets?.open("pairing/$name")?.use { it.readBytes() }
                }.getOrNull()
            }
        )
        val bound = created.start() ?: return null
        server = created
        port = bound
        return bound
    }

    /**
     * The address a phone can reach right now, or null when the server is not up or the device
     * has no LAN address. The IP is re-read on every call: a phone that scanned the QR after a
     * Wi-Fi change gets the current address rather than the one from launch.
     */
    fun address(): String? {
        val bound = port
        if (bound == 0 || server == null) return null
        val host = LanAddress.ipv4() ?: return null
        return "http://$host:$bound/"
    }

    /** The dialog currently on screen, or null; the server outlives it either way. */
    fun onArrival(listener: ((String) -> Unit)?) {
        arrival = listener
    }

    /** The app is finishing: the page must stop answering. */
    @Synchronized
    fun stop() {
        server?.stop()
        server = null
        port = 0
        handler = null
        arrival = null
    }
}
