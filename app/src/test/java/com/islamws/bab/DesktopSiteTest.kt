package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A desktop choice belongs to the whole site, so a site that sends a desktop
 * browser from m.example.com to www.example.com does not bounce back.
 */
class DesktopSiteTest {

    @Test
    fun mobileAndPlainHostsAreOneSite() {
        assertEquals("youtube.com", DesktopSite.key("m.youtube.com"))
        assertEquals("youtube.com", DesktopSite.key("www.youtube.com"))
        assertEquals("youtube.com", DesktopSite.key("youtube.com"))
        assertEquals("facebook.com", DesktopSite.key("mbasic.facebook.com"))
        assertEquals("en.wikipedia.org", DesktopSite.key("en.m.wikipedia.org"))
        assertEquals("en.wikipedia.org", DesktopSite.key("en.wikipedia.org"))
        assertEquals("google.com.eg", DesktopSite.key("www.google.com.eg"))
        assertEquals("mail.google.com", DesktopSite.key("mail.google.com"))
    }

    @Test
    fun theMostParticularChoiceIsAskedFirst() {
        assertEquals(listOf("consent.youtube.com", "youtube.com"), DesktopSite.lookups("consent.youtube.com"))
        assertEquals(listOf("youtube.com"), DesktopSite.lookups("m.youtube.com"))
        assertEquals(listOf("en.wikipedia.org", "wikipedia.org"), DesktopSite.lookups("en.m.wikipedia.org"))
        assertEquals(listOf("localhost"), DesktopSite.lookups("localhost"))
        assertEquals(emptyList<String>(), DesktopSite.lookups(""))
    }
}
