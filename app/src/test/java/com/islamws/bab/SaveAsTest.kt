package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The name typed in the Add link sheet, as it lands on disk. */
class SaveAsTest {

    @Test
    fun theExtensionIsItsOwnField() {
        assertEquals("episode.mp4", SaveAs.name("episode", "mp4"))
        assertEquals("episode.mp4", SaveAs.name("episode", ".mp4"))
        assertEquals("episode", SaveAs.name("episode", ""))
        assertEquals("episode", SaveAs.name("episode", "   "))
        assertEquals("my film.mp4", SaveAs.name("  my film  ", " mp4 "))
    }

    @Test
    fun anEmptyNameFallsBackToTheAddressRatherThanADot() {
        assertNull(SaveAs.name("", "mp4"))
        assertNull(SaveAs.name(null, "mp4"))
        assertNull(SaveAs.name("   ", null))
    }
}
