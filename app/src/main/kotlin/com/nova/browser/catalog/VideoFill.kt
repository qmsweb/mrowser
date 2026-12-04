package com.nova.browser.catalog

/**
 * How a channel's picture is scaled to the screen, chosen in the lineup file:
 *
 * ```json
 * "fill": "stretch"      // fit | fill | zoom | stretch | width | height
 * ```
 *
 * `fit` keeps the picture whole with bands, `fill` zooms it until the bands are gone while keeping
 * its shape, `stretch` ignores the shape and fills the screen, `width`/`height` fix one dimension.
 * Pure: the player maps these onto media3's own resize modes.
 */
enum class VideoFill(val key: String) {
    FIT("fit"),
    FILL("fill"),
    ZOOM("zoom"),
    STRETCH("stretch"),
    FIXED_WIDTH("width"),
    FIXED_HEIGHT("height");

    companion object {
        fun of(value: String?): VideoFill? {
            val v = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.key == v }
                ?: when (v) {
                    "stretch_to_fill", "stretch-to-fill", "stretchtofill" -> STRETCH
                    "crop", "cover" -> FILL
                    else -> null
                }
        }
    }
}
