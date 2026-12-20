package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The record of what Bab did with a page he asked for. */
class NavLogTest {

    @Test
    fun theNewestStepIsFirst() {
        NavLog.clear()
        NavLog.record("https://example.com/a", "allowed", "a page")
        NavLog.record("https://example.com/b", "stopped", "an ad jump")
        val steps = NavLog.recent()
        assertEquals("https://example.com/b", steps[0].url)
        assertEquals("stopped", steps[0].what)
        assertEquals("an ad jump", steps[0].why)
        assertEquals("https://example.com/a", steps[1].url)
    }

    @Test
    fun itStaysShort() {
        NavLog.clear()
        repeat(NavLog.KEEP + 12) { NavLog.record("https://example.com/" + it, "allowed", "a page") }
        assertEquals(NavLog.KEEP, NavLog.recent().size)
        // The oldest went, the newest stayed.
        assertEquals("https://example.com/" + (NavLog.KEEP + 11), NavLog.recent()[0].url)
    }

    @Test
    fun anAddressTooLongForARowIsCut() {
        val long = "https://example.com/" + "a".repeat(200)
        assertTrue(NavLog.short(long).length <= 96)
        // The query is what names the link, so it stays.
        assertEquals("https://www.google.com/url?q=https://x.test", NavLog.short("https://www.google.com/url?q=https://x.test#frag"))
    }

    @Test
    fun nothingIsRecordedForNothing() {
        NavLog.clear()
        NavLog.record("", "allowed", "a page")
        assertTrue(NavLog.recent().isEmpty())
    }
}
