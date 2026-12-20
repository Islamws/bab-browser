package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentSwitchTest {

    private val phone = "Mozilla/5.0 (Linux; Android 14) Chrome/131 Mobile Safari/537.36"
    private val desktop = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131 Safari/537.36"

    @Test
    fun aLinkFromADesktopPageToAPhoneSiteIsLoadedFresh() {
        assertTrue(AgentSwitch.needsFreshLoad(true, desktop, phone))
        assertTrue(AgentSwitch.needsFreshLoad(true, phone, desktop))
    }

    @Test
    fun aLinkThatKeepsTheNameGoesThrough() {
        assertFalse(AgentSwitch.needsFreshLoad(true, phone, phone))
        assertFalse(AgentSwitch.needsFreshLoad(true, desktop, desktop))
    }

    @Test
    fun framesAndUnknownNamesAreLeftAlone() {
        assertFalse(AgentSwitch.needsFreshLoad(false, desktop, phone))
        assertFalse(AgentSwitch.needsFreshLoad(true, desktop, ""))
    }

    @Test
    fun theRefererIsOnlyAWebPage() {
        assertEquals(mapOf("Referer" to "https://www.google.com/search?q=x"),
            AgentSwitch.headersFrom("https://www.google.com/search?q=x"))
        assertTrue(AgentSwitch.headersFrom("about:blank").isEmpty())
        assertTrue(AgentSwitch.headersFrom(null).isEmpty())
    }
}
