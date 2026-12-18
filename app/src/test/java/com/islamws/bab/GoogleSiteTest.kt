package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSiteTest {

    @Test
    fun googleAndYouTubeAreKnown() {
        listOf(
            "accounts.google.com", "www.google.com", "google.com.eg", "accounts.google.de",
            "m.youtube.com", "youtube.com", "youtu.be", "mail.google.com"
        ).forEach { assertTrue(it, UserAgents.isGoogleSite(it)) }
    }

    @Test
    fun otherSitesAreNot() {
        listOf("example.com", "notgoogle.com", "google.evil.com", "youtube.com.evil.net", "")
            .forEach { assertFalse(it, UserAgents.isGoogleSite(it)) }
    }

    @Test
    fun theNameGoogleGetsIsChromesOwn() {
        val wv = "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/131.0.6778.39 Mobile Safari/537.36",
            UserAgents.plainBrowser(wv)
        )
    }
}
