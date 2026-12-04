package com.nova.browser.stream

import org.json.JSONArray
import org.json.JSONObject

data class SubtitleTrack(
    val url: String,
    val mimeType: String,
    val language: String,
    val label: String
)

data class PlaybackRequest(
    val url: String,
    val headers: Map<String, String>,
    val subtitles: List<SubtitleTrack>,
    /** The page the stream was found on, as an address — its identity, not its name. */
    val title: String,
    /** The name that page reported for itself; blank when it never reported one. */
    val pageName: String = ""
) {
    fun toJson(): String {
        val h = JSONObject()
        headers.forEach { (k, v) -> h.put(k, v) }
        val subs = JSONArray()
        subtitles.forEach {
            subs.put(
                JSONObject()
                    .put("url", it.url).put("mimeType", it.mimeType)
                    .put("language", it.language).put("label", it.label)
            )
        }
        return JSONObject()
            .put("url", url).put("headers", h).put("subtitles", subs).put("title", title)
            .put("pageName", pageName)
            .toString()
    }

    companion object {
        fun fromJson(json: String): PlaybackRequest {
            val o = JSONObject(json)
            val h = o.getJSONObject("headers")
            val headers = h.keys().asSequence().associateWith { h.getString(it) }
            val arr = o.getJSONArray("subtitles")
            val subs = (0 until arr.length()).map {
                val s = arr.getJSONObject(it)
                SubtitleTrack(s.getString("url"), s.getString("mimeType"), s.getString("language"), s.getString("label"))
            }
            return PlaybackRequest(
                o.getString("url"),
                headers,
                subs,
                o.getString("title"),
                // A request serialized before page names existed simply has none.
                o.optString("pageName", "")
            )
        }
    }
}
