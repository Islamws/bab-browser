package com.islamws.bab

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsirisRestTest {

    @Test
    fun theSkyFollowsTheHour() {
        assertArrayEquals(SkyClock.DAWN, SkyClock.colours(6))
        assertArrayEquals(SkyClock.DAY, SkyClock.colours(12))
        assertArrayEquals(SkyClock.SUNSET, SkyClock.colours(17))
        assertArrayEquals(SkyClock.EVENING, SkyClock.colours(20))
        assertArrayEquals(SkyClock.NIGHT, SkyClock.colours(2))
        assertArrayEquals(SkyClock.NIGHT, SkyClock.colours(23))
    }

    @Test
    fun aBarColourIsReadFromTheCssTheEngineGives() {
        assertEquals(0xFF202C33.toInt(), BottomStrip.parse("rgb(32, 44, 51)"))
        assertEquals(0xFFFF0000.toInt(), BottomStrip.parse("rgb(255, 0, 0)"))
        assertEquals(0xFF0A141E.toInt(), BottomStrip.parse("rgba(10, 20, 30, 0.9)"))
        assertNull(BottomStrip.parse("rgba(0, 0, 0, 0)"))
        assertNull(BottomStrip.parse(""))
        assertNull(BottomStrip.parse(null))
        assertNull(BottomStrip.parse("transparent"))
    }

    @Test
    fun theRingFollowsTheDownloadsThatAreRunning() {
        assertNull(DownloadRing.fraction(emptyList()))
        assertEquals(-1f, DownloadRing.fraction(listOf(10L to 0L))!!, 0f)
        assertEquals(0.5f, DownloadRing.fraction(listOf(50L to 100L, 5L to 0L))!!, 0.001f)
        assertEquals(0.25f, DownloadRing.fraction(listOf(0L to 100L, 50L to 100L))!!, 0.001f)
    }

    @Test
    fun aShortDragKeepsThePreview() {
        assertFalse(PeekDrag.closes(40f, 1000f))
        assertTrue(PeekDrag.closes(260f, 1000f))
        assertFalse(PeekDrag.closes(260f, 0f))
    }

    @Test
    fun theReaderLookFollowsBabUnlessChosen() {
        assertEquals("dark", ReaderLook.colours(ReaderLook.FOLLOW, true).scheme)
        assertEquals("light", ReaderLook.colours(ReaderLook.FOLLOW, false).scheme)
        assertEquals("#f3ead7", ReaderLook.colours(ReaderLook.PAPER, true).background)
        assertEquals("Same as Bab", ReaderLook.name(42))
        val page = WebScripts.readerPage("T", "<p>x</p>", 18, ReaderLook.PAPER_COLOURS)
        assertTrue(page.contains("#f3ead7"))
        assertTrue(page.contains("feTurbulence"))
    }
}
