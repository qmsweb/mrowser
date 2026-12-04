package com.nova.browser.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingPageTest {

    @Test
    fun `page is mobile-first, branded and points at the bundled assets`() {
        val page = PairingPage.page("http://192.168.1.20:8899/", emptyList())

        assertTrue("RTL Arabic document", page.contains("dir=\"rtl\"") && page.contains("lang=\"ar\""))
        assertTrue("viewport-fit for the safe areas", page.contains("viewport-fit=cover"))
        assertTrue("the bundled font", page.contains("url(/a/ar-400.woff2)"))
        assertTrue("the wordmark", page.contains("src=\"/a/logo.png\""))
        assertTrue("the field", page.contains("name=\"url\""))
        assertTrue("the promise the feature makes", page.contains("يستخرج NOVA"))
        assertTrue("the address it was reached on", page.contains("192.168.1.20:8899"))
        assertFalse("no saved sites, no section", page.contains("مواقعك المحفوظة"))
    }

    @Test
    fun `saved sites and the address are escaped`() {
        val page = PairingPage.page(
            "http://10.0.0.2:8899/?a=<b>",
            listOf("<script>x</script>" to "https://x.net/?q=\"1\"&r=2")
        )

        assertTrue(page.contains("&lt;script&gt;x&lt;/script&gt;"))
        assertFalse(page.contains("<script>x</script>"))
        assertTrue(page.contains("q=&quot;1&quot;&amp;r=2"))
        assertFalse("the address is escaped too", page.contains("?a=<b>"))
    }

    @Test
    fun `the confirmation says what the TV is doing`() {
        val page = PairingPage.sent(true, "shahid.mbc.net", direct = false)
        assertTrue(page.contains("تم الإرسال"))
        assertTrue(page.contains("يستخرج NOVA الفيديو"))
        assertTrue("the host that was sent", page.contains("shahid.mbc.net"))
        assertTrue("a way back", page.contains("إرسال رابط آخر"))

        assertTrue(
            "a direct media link is already playing",
            PairingPage.sent(true, "cdn.example.com", direct = true).contains("يفتح المشغّل")
        )

        val failed = PairingPage.sent(false)
        assertTrue(failed.contains("لم يتم الإرسال"))
        assertFalse("the host is only shown for a link that arrived", failed.contains("class=\"src\""))
    }
}
