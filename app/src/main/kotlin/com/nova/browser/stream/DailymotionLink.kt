package com.nova.browser.stream

/**
 * A Dailymotion watch link is a page, not a stream: `dailymotion.com/video/x99cyrm` carries a
 * player, and the manifest behind it is signed and short-lived, so it can never be written into a
 * channel file. This turns such a link into the two things the player can use on its own: the
 * metadata endpoint that answers with fresh URLs, and the picked URL itself.
 *
 * Pure string and JSON work only — the fetch lives with the caller, so the rules can be tested
 * without a network or a device.
 */
object DailymotionLink {

    private const val METADATA_PREFIX = "https://www.dailymotion.com/player/metadata/video/"

    /** The id shapes Dailymotion hands out: /video/<id>, /embed/video/<id>, dai.ly/<id>. */
    private val PATTERNS = listOf(
        Regex("""dai\.ly/([A-Za-z0-9]{5,10})"""),
        Regex("""/embed/(?:video/)?([A-Za-z0-9]{5,10})(?:[/?#]|$)"""),
        Regex("""/video/([A-Za-z0-9]{5,10})(?:[/?#]|$)""")
    )

    /** The video id behind a Dailymotion page URL, or null when this is not one. */
    fun videoId(url: String): String? {
        val text = url.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()
        if (!lower.contains("dailymotion.com") && !lower.contains("dai.ly")) return null
        for (pattern in PATTERNS) {
            pattern.find(text)?.let { return it.groupValues[1] }
        }
        return null
    }

    /** True for a stream URL served by Dailymotion itself (manifest or segment). */
    fun isCdnHost(url: String): Boolean {
        val host = try { java.net.URI(url).host?.lowercase() } catch (e: Exception) { null } ?: return false
        return host == "dailymotion.com" || host.endsWith(".dailymotion.com") ||
            host == "dmcdn.net" || host.endsWith(".dmcdn.net")
    }

    /**
     * The headers Dailymotion's CDN expects: its own player always sends them, and a request
     * without them is refused the same way a hotlink would be.
     */
    fun requestHeaders(): Map<String, String> = mapOf(
        "Origin" to "https://www.dailymotion.com",
        "Referer" to "https://www.dailymotion.com/"
    )

    /** Where the player's fresh stream URLs for [videoId] are published. */
    fun metadataUrl(videoId: String): String = METADATA_PREFIX + videoId

    /**
     * The first playable URL in the metadata answer: the adaptive `auto` manifest, else the best
     * numbered quality. Null when the answer carries no stream (deleted, private, geo-blocked).
     */
    fun playableUrl(metadataJson: String): String? {
        val qualities = try {
            org.json.JSONObject(metadataJson).optJSONObject("qualities")
        } catch (e: Exception) {
            return null
        } ?: return null
        val keys = qualities.keys().asSequence().toList()
            .sortedWith(compareBy({ it != "auto" }, { -(it.toIntOrNull() ?: 0) }))
        for (key in keys) {
            val list = qualities.optJSONArray(key) ?: continue
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val url = item.optString("url").trim()
                if (!url.startsWith("https://") && !url.startsWith("http://")) continue
                val type = item.optString("type").trim().lowercase()
                if (type.startsWith("video/") || type.contains("mpegurl")) return url
            }
        }
        return null
    }
}
