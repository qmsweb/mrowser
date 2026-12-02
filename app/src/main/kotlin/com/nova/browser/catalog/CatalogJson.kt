package com.nova.browser.catalog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Pure parse/serialize of the repo's `catalog/sites.json`.
 *
 * The document is untrusted input: a malformed body is `null` (the caller keeps its cached
 * list), and an individual entry is skipped when its name is blank or its URL is not
 * `http`/`https`. Only the first [MAX_SITES] valid entries are kept.
 */
object CatalogJson {

    /** The catalog is a home-screen row, not a directory; more than this is not shown. */
    const val MAX_SITES = 24

    fun parse(body: String): Catalog? = try {
        val root = JSONObject(body)
        val array = root.optJSONArray("sites") ?: return null
        val sites = ArrayList<CatalogSite>(minOf(array.length(), MAX_SITES))
        for (i in 0 until array.length()) {
            if (sites.size >= MAX_SITES) break
            val entry = array.optJSONObject(i) ?: continue
            val name = (entry.opt("name") as? String)?.trim() ?: continue
            val url = (entry.opt("url") as? String)?.trim() ?: continue
            if (name.isEmpty() || !isWebUrl(url)) continue
            val icon = (entry.opt("icon") as? String)?.trim()?.takeIf(::isWebUrl).orEmpty()
            sites += CatalogSite(name = name, url = url, icon = icon)
        }
        Catalog(
            version = root.optInt("version", 1),
            updated = root.optString("updated"),
            sites = sites
        )
    } catch (e: JSONException) {
        null
    }

    fun toJson(catalog: Catalog): String {
        val array = JSONArray()
        catalog.sites.forEach { site ->
            array.put(
                JSONObject()
                    .put("name", site.name)
                    .put("url", site.url)
                    .put("icon", site.icon)
            )
        }
        return JSONObject()
            .put("version", catalog.version)
            .put("updated", catalog.updated)
            .put("sites", array)
            .toString()
    }

    /** Same rule as [com.nova.browser.web.IncomingUrl]: only a web URL can become a tile. */
    private fun isWebUrl(url: String): Boolean {
        val scheme = url.substringBefore("://", "").lowercase()
        return (scheme == "http" || scheme == "https") &&
            url.substringAfter("://", "").isNotBlank()
    }
}
