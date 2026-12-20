package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The record answers "why did that link not open" with the site and the rule,
 * and it keeps nothing else: no path, no query, no fragment, no user name.
 */
class NavLogTest {

    @Test
    fun theNewestStepIsFirst() {
        NavLog.clear()
        NavLog.record("https://one.example/a", "allowed", "a page")
        NavLog.record("https://two.example/b", "stopped", "an ad jump")
        val steps = NavLog.recent()
        assertEquals("two.example", steps[0].host)
        assertEquals("stopped", steps[0].what)
        assertEquals("an ad jump", steps[0].why)
        assertEquals("one.example", steps[1].host)
    }

    @Test
    fun onlyTheSiteIsKept() {
        // A search carries what he searched for, a sign-in carries the account
        // and a redirect, a download carries a one-time token.
        assertEquals("www.google.com", NavLog.siteOf("https://www.google.com/search?q=موسيقى+Muse&hl=ar#frag"))
        assertEquals("accounts.google.com", NavLog.siteOf("https://accounts.google.com/ServiceLogin?Email=him@example.com&continue=x"))
        assertEquals("cdn.example.com", NavLog.siteOf("https://cdn.example.com/files/secret-token-abc/thing.zip"))
        // A user name in the address is not the site.
        assertEquals("example.com", NavLog.siteOf("https://him:secret@example.com:8443/a?b=c#d"))
        assertEquals("example.com", NavLog.siteOf("https://EXAMPLE.com./x"))
        assertEquals("[::1]", NavLog.siteOf("http://[::1]:8080/x"))
    }

    @Test
    fun anAddressWithNoSiteIsNotRecorded() {
        NavLog.clear()
        NavLog.record("blob:https://example.com/9f2c", "taken", "a file the page built")
        NavLog.record("data:text/html,hi", "taken", "a file the page built")
        NavLog.record("", "allowed", "a page")
        assertTrue(NavLog.recent().isEmpty())
    }

    @Test
    fun itStaysShort() {
        NavLog.clear()
        repeat(NavLog.KEEP + 12) { NavLog.record("https://site" + it + ".example/a", "allowed", "a page") }
        assertEquals(NavLog.KEEP, NavLog.recent().size)
        assertEquals("site" + (NavLog.KEEP + 11) + ".example", NavLog.recent()[0].host)
    }

    @Test
    fun aStepNeverCarriesAnAddress() {
        NavLog.clear()
        NavLog.record("https://www.google.com/search?q=secret+words", "allowed", "a page")
        val step = NavLog.recent()[0]
        assertTrue(!step.host.contains("?"))
        assertTrue(!step.host.contains("secret"))
        assertEquals("www.google.com", step.host)
    }

    @Test
    fun aPrivateTabKeepsNothing() {
        assertTrue(NavLog.keepsNothing("com.islamws.bab:private"))
        assertTrue(!NavLog.keepsNothing("com.islamws.bab"))
        assertTrue(!NavLog.keepsNothing(null))
    }
}
