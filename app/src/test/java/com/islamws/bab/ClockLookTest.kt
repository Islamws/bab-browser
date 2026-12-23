package com.islamws.bab

import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockLookTest {

    private fun at(hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
        }

    @Test
    fun twelveHoursWithTheZeroTheDesignHas() {
        val t = ClockLook.time(at(16, 13), twentyFour = false, leadingZero = true, locale = Locale.US)
        assertEquals("04", t.hours)
        assertEquals("13", t.minutes)
        assertEquals("PM", t.half)
    }

    @Test
    fun midnightAndNoonAreTwelve() {
        assertEquals("12", ClockLook.time(at(0, 5), false, true, Locale.US).hours)
        assertEquals("AM", ClockLook.time(at(0, 5), false, true, Locale.US).half)
        assertEquals("12", ClockLook.time(at(12, 0), false, true, Locale.US).hours)
        assertEquals("PM", ClockLook.time(at(12, 0), false, true, Locale.US).half)
    }

    @Test
    fun withoutTheZeroAndInTwentyFour() {
        assertEquals("4", ClockLook.time(at(16, 7), false, false, Locale.US).hours)
        assertEquals("07", ClockLook.time(at(16, 7), false, false, Locale.US).minutes)
        val t = ClockLook.time(at(16, 7), true, true, Locale.US)
        assertEquals("16", t.hours)
        assertNull(t.half)
    }

    @Test
    fun stylesAndTheirChoices() {
        assertEquals("stacked", ClockLook.THEMES.first().first)
        assertTrue(ClockLook.stacked("stacked"))
        assertFalse(ClockLook.stacked("line"))
        assertTrue(ClockLook.ownLook("line"))
        assertFalse(ClockLook.ownLook("playful"))
        assertEquals("line", ClockLook.next(ClockLook.THEMES, "stacked"))
        assertEquals("stacked", ClockLook.next(ClockLook.THEMES, "italic"))
        assertEquals("round", ClockLook.next(ClockLook.FACES, "no such face"))
        assertTrue(ClockLook.textSize(128, "stacked") < 128f)
    }

    @Test
    fun theDefaultColoursAreTheBluesOfTheDesign() {
        assertArrayEquals(ClockLook.OCEAN, ClockLook.colours("ocean", 16, true))
        assertArrayEquals(ClockLook.OCEAN, ClockLook.colours("unknown", 3, false))
        assertArrayEquals(SkyClock.colours(9), ClockLook.colours("sky", 9, true))
        assertEquals(0xFFFFFFFF.toInt(), ClockLook.colours("plain", 9, false)[0])
    }
}
