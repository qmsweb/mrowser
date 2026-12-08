package com.nova.browser.channels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeChipTest {

    @Test fun `a channel that did not ask for the chip never shows it`() {
        assertNull(EpisodeChip.text(enabled = false, title = "الحلقة 17"))
        assertNull(EpisodeChip.text(enabled = false, title = ""))
    }

    @Test fun `an unnamed slot hides the chip even when the channel asked for it`() {
        assertNull(EpisodeChip.text(enabled = true, title = null))
        assertNull(EpisodeChip.text(enabled = true, title = ""))
        assertNull(EpisodeChip.text(enabled = true, title = "   "))
    }

    @Test fun `the on-air slot's own title is the chip's text`() {
        assertEquals("الحلقة 17", EpisodeChip.text(enabled = true, title = "الحلقة 17"))
        assertEquals("الحلقة 17", EpisodeChip.text(enabled = true, title = "  الحلقة 17  "))
    }
}
