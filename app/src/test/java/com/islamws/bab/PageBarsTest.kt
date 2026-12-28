package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBarsTest {
    @Test
    fun readsTheTopAndBottomColours() {
        val (top, bottom) = PageBars.parse("rgb(26, 32, 80)|rgb(255, 255, 255)")
        assertEquals(0xFF1A2050.toInt(), top)
        assertEquals(0xFFFFFFFF.toInt(), bottom)
    }

    @Test
    fun anythingUnreadableLeavesTheBarsAsTheyWere() {
        assertEquals(null to null, PageBars.parse(""))
        assertEquals(null to null, PageBars.parse(null))
        assertNull(PageBars.parse("rgba(0, 0, 0, 0)|rgb(1, 2, 3)").first)
    }

    @Test
    fun iconsFollowHowLightTheColourIs() {
        assertTrue(PageBars.isLight(0xFFFFFFFF.toInt()))
        assertFalse(PageBars.isLight(0xFF1A2050.toInt()))
    }
}
