package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupTest {

    @Test
    fun aNormalStartBringsHisTabsBack() {
        val plan = Startup.plan(listOf("https://a.example", "https://b.example"), false)
        assertEquals(2, plan.tabs.size)
        assertFalse(plan.recoveredFromCrash)
    }

    @Test
    fun theStartAfterACrashOpensNothing() {
        val plan = Startup.plan(listOf("https://bad.example"), true)
        assertTrue(plan.tabs.isEmpty())
        assertTrue(plan.recoveredFromCrash)
    }

    @Test
    fun emptyEntriesAreDropped() {
        val plan = Startup.plan(listOf("", "  ", "https://a.example"), false)
        assertEquals(listOf("https://a.example"), plan.tabs)
    }

    @Test
    fun aGooglesignInPageIsNeverRestored() {
        val plan = Startup.plan(
            listOf("https://accounts.google.com/v3/signin/identifier", "https://a.example"),
            false
        )
        org.junit.Assert.assertEquals(listOf("https://a.example"), plan.tabs)
    }

    @Test
    fun aStoredDataUrlIsNotRestored() {
        val plan = Startup.plan(listOf("data:text/html,boom"), false)
        assertTrue(plan.tabs.isEmpty())
        assertFalse(plan.recoveredFromCrash)
    }
}
