package com.nova.browser.web

import org.junit.Assert.assertEquals
import org.junit.Test

class PageNameTest {

    @Test fun `the page's own title is the name`() {
        assertEquals("شاهدون — أفلام", PageName.display("شاهدون — أفلام", "https://site.net/watch/12"))
    }

    @Test fun `a title that is really the address is ignored`() {
        assertEquals("solaris 1972", PageName.display("https://site.net/watch/solaris-1972", "https://site.net/watch/solaris-1972"))
    }

    @Test fun `the last path segment opens dashes and underscores up`() {
        assertEquals("the last of us", PageName.display(null, "https://site.net/series/the_last-of-us"))
    }

    @Test fun `a web page extension is dropped`() {
        assertEquals("movie page", PageName.display(null, "https://site.net/movie-page.html"))
    }

    @Test fun `a generic segment falls back to the host`() {
        assertEquals("site.net", PageName.display(null, "https://www.site.net/watch/index.php"))
    }

    @Test fun `a segment with no letters falls back to the host`() {
        assertEquals("site.net", PageName.display(null, "https://site.net/12345"))
    }

    @Test fun `a root page is its host without www`() {
        assertEquals("site.net", PageName.display(null, "https://www.site.net/"))
    }

    @Test fun `an encoded segment is decoded`() {
        assertEquals("فيلم الأمس", PageName.display(null, "https://site.net/%D9%81%D9%8A%D9%84%D9%85-%D8%A7%D9%84%D8%A3%D9%85%D8%B3"))
    }

    @Test fun `query and fragment are not part of the name`() {
        assertEquals("movie", PageName.display(null, "https://site.net/movie?t=1#top"))
    }

    @Test fun `the address stands in when nothing else is known`() {
        assertEquals("custom:thing", PageName.display(null, "custom:thing"))
    }
}
