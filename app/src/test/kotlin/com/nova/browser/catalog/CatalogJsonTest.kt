package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogJsonTest {

    @Test fun `parses valid sites and keeps the catalog metadata`() {
        val catalog = CatalogJson.parse(
            """{"version":2,"updated":"2026-12-02","sites":[
                {"name":"ابن فارس","url":"https://ibnfaris.com","icon":""},
                {"name":"Example","url":"http://example.com","icon":"https://cdn.test/i.png"}]}"""
        )!!

        assertEquals(2, catalog.version)
        assertEquals("2026-12-02", catalog.updated)
        assertEquals(2, catalog.sites.size)
        assertEquals(CatalogSite("ابن فارس", "https://ibnfaris.com", ""), catalog.sites[0])
        assertEquals(CatalogSite("Example", "http://example.com", "https://cdn.test/i.png"), catalog.sites[1])
    }

    @Test fun `skips invalid entries without dropping the good ones`() {
        val catalog = CatalogJson.parse(
            """{"sites":[
                {"name":"","url":"https://a.test"},
                {"name":"No scheme","url":"a.test"},
                {"name":"File","url":"file:///etc/passwd"},
                {"name":"Bad icon","url":"https://b.test","icon":"javascript:alert(1)"},
                {"name":"Good","url":"https://c.test"}]}"""
        )!!

        assertEquals(listOf("Bad icon", "Good"), catalog.sites.map { it.name })
        assertEquals("", catalog.sites[0].icon)
    }

    @Test fun `caps the list at 24`() {
        val sites = (1..30).joinToString(",") { """{"name":"Site $it","url":"https://s$it.test"}""" }
        val catalog = CatalogJson.parse("""{"sites":[$sites]}""")!!
        assertEquals(CatalogJson.MAX_SITES, catalog.sites.size)
        assertEquals("Site 1", catalog.sites.first().name)
        assertEquals("Site 24", catalog.sites.last().name)
    }

    @Test fun `an invalid document is null`() {
        assertNull(CatalogJson.parse(""))
        assertNull(CatalogJson.parse("""{"sites":["""))
        assertNull(CatalogJson.parse("""{"version":1}"""))
    }

    @Test fun `a cached catalog round-trips`() {
        val original = Catalog(
            version = 1,
            updated = "2026-12-02",
            sites = listOf(CatalogSite("Example", "https://example.com", "https://example.com/i.png"))
        )
        assertEquals(original, CatalogJson.parse(CatalogJson.toJson(original)))
    }
}
