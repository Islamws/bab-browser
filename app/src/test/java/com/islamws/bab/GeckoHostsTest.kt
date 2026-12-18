package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeckoHostsTest {

    @Test
    fun youTubeAndSignInOpenInTheGoogleTab() {
        assertTrue(GeckoHosts.opensInGoogleTab("https://m.youtube.com/watch?v=abc"))
        assertTrue(GeckoHosts.opensInGoogleTab("https://www.youtube.com/"))
        assertTrue(GeckoHosts.opensInGoogleTab("https://youtu.be/abc"))
        assertTrue(GeckoHosts.opensInGoogleTab("https://accounts.google.com/ServiceLogin"))
        assertTrue(GeckoHosts.opensInGoogleTab("https://myaccount.google.com/"))
    }

    @Test
    fun searchAndOtherSitesStayInBab() {
        assertFalse(GeckoHosts.opensInGoogleTab("https://www.google.com/search?q=bab"))
        assertFalse(GeckoHosts.opensInGoogleTab("https://example.com/youtube.com"))
        assertFalse(GeckoHosts.opensInGoogleTab("https://notyoutube.com/"))
        assertFalse(GeckoHosts.opensInGoogleTab(null))
    }

    @Test
    fun theGoogleTabKeepsGooglesPagesAndHandsOutTheRest() {
        assertTrue(GeckoHosts.staysInGoogleTab("https://www.google.com/search?q=x"))
        assertTrue(GeckoHosts.staysInGoogleTab("https://www.google.com.eg/"))
        assertTrue(GeckoHosts.staysInGoogleTab("https://consent.youtube.com/"))
        assertTrue(GeckoHosts.staysInGoogleTab("about:blank"))
        assertFalse(GeckoHosts.staysInGoogleTab("https://github.com/"))
        assertFalse(GeckoHosts.staysInGoogleTab("https://evilgoogle.com/"))
    }
}
