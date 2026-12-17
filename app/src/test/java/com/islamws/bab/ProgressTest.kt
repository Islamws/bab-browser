package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTest {

    @Test
    fun aKnownSizeGivesAPercentage() {
        assertEquals(0, Progress.percent(0, 100))
        assertEquals(50, Progress.percent(50, 100))
        assertEquals(100, Progress.percent(100, 100))
    }

    @Test
    fun anUnknownSizeGivesNoPercentageAtAll() {
        assertEquals(-1, Progress.percent(500, 0))
        assertEquals(-1, Progress.percent(500, -1))
    }

    @Test
    fun moreThanTheTotalIsStillOneHundred() {
        assertEquals(100, Progress.percent(120, 100))
    }

    @Test
    fun theLabelIsHonest() {
        assertEquals("50%", Progress.label(50, 100))
        assertEquals("2.0 MB", Progress.label(2 * 1024 * 1024, 0))
    }
}
