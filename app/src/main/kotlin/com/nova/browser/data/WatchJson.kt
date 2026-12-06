package com.nova.browser.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pure JSON (de)serialization of the continue-watching list. */
object WatchJson {

    fun toJson(items: List<WatchEntry>): String {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("requestJson", it.requestJson)
                    .put("positionMs", it.positionMs)
                    .put("durationMs", it.durationMs)
                    .put("updatedAt", it.updatedAt)
                    .put("pageName", it.pageName)
                    .put("page", it.page)
            )
        }
        return arr.toString()
    }

    /**
     * Tolerant by design: a file written by an older build, or one a user edited, must not stop
     * the whole list from loading. A malformed array gives an empty list; a malformed item is
     * skipped and the rest are kept. Never throws.
     */
    fun fromJson(text: String): List<WatchEntry> {
        if (text.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { index ->
                runCatching {
                    val o = arr.getJSONObject(index)
                    WatchEntry(
                        url = o.getString("url"),
                        title = o.getString("title"),
                        requestJson = o.getString("requestJson"),
                        positionMs = o.getLong("positionMs"),
                        durationMs = o.getLong("durationMs"),
                        updatedAt = o.getLong("updatedAt"),
                        // Written by a build before page names existed, or edited by hand.
                        pageName = o.optString("pageName", ""),
                        // Written by a build before the page player saved entries.
                        page = o.optBoolean("page", false)
                    )
                }.getOrNull()?.takeIf { it.url.isNotBlank() }
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }
}
