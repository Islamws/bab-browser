package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IslandTest {

    @Test
    fun arcsShowOnlyWhereThereIsATab() {
        assertEquals(null to null, Neighbors.of(0, 1))
        assertEquals(null to 1, Neighbors.of(0, 3))
        assertEquals(0 to 2, Neighbors.of(1, 3))
        assertEquals(1 to null, Neighbors.of(2, 3))
        assertEquals(null to null, Neighbors.of(-1, 3))
    }

    @Test
    fun readingRunsFromTopToBottom() {
        assertEquals(0f, ReadProgress.of(0, 3000, 1000), 0.001f)
        assertEquals(0.5f, ReadProgress.of(1000, 3000, 1000), 0.001f)
        assertEquals(1f, ReadProgress.of(2000, 3000, 1000), 0.001f)
        assertEquals(1f, ReadProgress.of(2600, 3000, 1000), 0.001f)
    }

    @Test
    fun aPageThatDoesNotScrollShowsNoLine() {
        assertEquals(0f, ReadProgress.of(0, 800, 1000), 0.001f)
        assertEquals(0f, ReadProgress.of(0, 0, 0), 0.001f)
    }

    @Test
    fun theTintIsTheIconsColourNotItsBackground() {
        val red = 0xFFE53935.toInt()
        val white = 0xFFFFFFFF.toInt()
        val clear = 0x00000000
        val pixels = intArrayOf(red, red, white, white, clear, clear)
        assertEquals(red, TabTint.average(pixels))
    }

    @Test
    fun anIconOfOnlyWhiteAndBlackHasNoTint() {
        assertNull(TabTint.average(intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt())))
    }
}
