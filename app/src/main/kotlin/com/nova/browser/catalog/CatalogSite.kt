package com.nova.browser.catalog

/**
 * Pure: one pinned site from the project catalog.
 *
 * [icon] is an explicit icon URL when the catalog supplies one; empty means "use the site's
 * favicon". The catalog is the only source of quick sites — the app never ships its own list.
 */
data class CatalogSite(
    val name: String,
    val url: String,
    val icon: String = ""
)

/** The parsed catalog document, keeping the metadata so the local cache round-trips. */
data class Catalog(
    val version: Int,
    val updated: String,
    val sites: List<CatalogSite>
)
