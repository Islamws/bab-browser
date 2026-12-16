package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabsTest {

    @Test
    fun aBlankAddressIsAnEmptyTab() {
        assertTrue(Tabs.isBlank(null))
        assertTrue(Tabs.isBlank(""))
        assertTrue(Tabs.isBlank("   "))
        assertTrue(Tabs.isBlank("about:blank"))
    }

    @Test
    fun aPageIsNotAnEmptyTab() {
        assertFalse(Tabs.isBlank("https://accounts.google.com/signin"))
        assertFalse(Tabs.isBlank("about:blank?x=1"))
    }

    @Test
    fun aSweepKeepsTheTabHeIsOn() {
        val urls = listOf(
            "https://youtube.com/watch",
            "about:blank",
            "about:blank",
            "about:blank"
        )
        assertEquals(1, Tabs.remainingAfterEmptySweep(urls, 0))
        assertEquals(2, Tabs.remainingAfterEmptySweep(urls, 1))
    }

    @Test
    fun aSweepOverNothingLeavesNothing() {
        assertEquals(0, Tabs.remainingAfterEmptySweep(emptyList(), 0))
    }

    @Test
    fun pagesAreNeverSwept() {
        val urls = listOf("https://a.example", "https://b.example")
        assertEquals(2, Tabs.remainingAfterEmptySweep(urls, 0))
    }
}
