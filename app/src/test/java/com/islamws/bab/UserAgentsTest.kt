package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentsTest {

    private val android =
        "Mozilla/5.0 (Linux; Android 11; MTN-N21; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/126.0.6478.122 Mobile Safari/537.36"

    @Test
    fun theDesktopAgentLooksLikeARealLaptop() {
        val desktop = UserAgents.desktop(android)
        assertTrue(desktop.contains("Windows NT 10.0"))
        assertTrue(desktop.contains("Win64"))
        assertTrue(desktop.contains("Chrome/126.0.6478.122"))
        assertFalse(desktop.contains("Android"))
        assertFalse(desktop.contains("Mobile"))
    }

    @Test
    fun theDesktopAgentKeepsThePhonesChromeVersion() {
        assertTrue(UserAgents.desktop(android).contains("Chrome/126.0.6478.122"))
        assertTrue(UserAgents.desktop("no chrome here").contains("Chrome/120.0.0.0"))
    }

    @Test
    fun theTwoAgentsAreToldApart() {
        assertTrue(UserAgents.isDesktop(UserAgents.desktop(android)))
        assertFalse(UserAgents.isDesktop(android))
    }

    @Test
    fun thePlainNameIsChromesOwnWithoutTheWebViewMarks() {
        val webView = "Mozilla/5.0 (Linux; Android 17; MTN-NX1 Build/HONORMTN-NXX; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/159.0.8154.58 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17; MTN-NX1 Build/HONORMTN-NXX) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/159.0.8154.58 Mobile Safari/537.36",
            UserAgents.plainBrowser(webView)
        )
        val chrome = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        assertEquals(chrome, UserAgents.plainBrowser(chrome))
    }

    @Test
    fun theClientHintsSayWhatTheNameSays() {
        val windows = UserAgents.clientHints(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            true, "15.0.0", "Pixel"
        )
        assertTrue(windows.contains("platform:'Windows'"))
        assertTrue(windows.contains("mobile:false"))
        assertTrue(windows.contains("version:'131'"))
        assertTrue(windows.contains("uaFullVersion:'131.0.0.0'"))
        // The phone's model has no place in a desktop hint.
        assertTrue(windows.contains("model:''"))
        val phone = UserAgents.clientHints("Mozilla/5.0 (Linux; Android 11) Chrome/131.0.0.0", false, "11", "MTN-N21")
        assertTrue(phone.contains("platform:'Android'"))
        assertTrue(phone.contains("mobile:true"))
        assertTrue(phone.contains("model:'MTN-N21'"))
    }
}
