package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeamsTest {

    @Test
    fun aDownloadKeepsItsColour() {
        assertEquals(Beams.color(7), Beams.color(7))
        assertEquals(Beams.color(1), Beams.color(7))
        assertTrue(Beams.color(1) != Beams.color(2))
        assertEquals(Beams.COLORS[0], Beams.color(0))
    }

    @Test
    fun theLineUnderTheNumber() {
        assertEquals("1 download · Wi-Fi", Beams.line(1, "Wi-Fi"))
        assertEquals("3 downloads", Beams.line(3, null))
    }

    @Test
    fun speedIsSoftened() {
        assertEquals(1000L, Beams.smooth(0, 0, 1000, 1000))
        assertEquals(1400L, Beams.smooth(1000, 0, 2000, 1000))
        assertEquals(500L, Beams.smooth(500, 0, 100, 0))
    }

    @Test
    fun onlyPhonesWithTheirOwnSwitchGetTheCard() {
        assertTrue(MakerStop.strictMaker("Xiaomi"))
        assertTrue(MakerStop.strictMaker("OnePlus"))
        assertFalse(MakerStop.strictMaker("Google"))
        assertTrue(MakerStop.isXiaomi("POCO"))
    }
}
