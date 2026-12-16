package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picking downloads: one at a time, all at once, and surviving a refresh. */
class SelectionTest {

    @Test
    fun aTapPicksAndASecondTapLetsGo() {
        val s = Selection()
        assertFalse(s.active)
        s.toggle(3)
        assertTrue(s.active)
        assertTrue(s.contains(3))
        s.toggle(3)
        assertFalse(s.active)
    }

    @Test
    fun allPicksWhatIsShownThenLetsGoOfIt() {
        val s = Selection()
        s.toggle(1)
        s.toggleAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), s.ids)
        assertTrue(s.allOf(listOf(1, 2, 3)))
        s.toggleAll(listOf(1, 2, 3))
        assertFalse(s.active)
    }

    @Test
    fun allInOneFilterKeepsPicksFromAnother() {
        val s = Selection()
        s.toggle(9)
        s.toggleAll(listOf(1, 2))
        s.toggleAll(listOf(1, 2))
        assertEquals(setOf(9L), s.ids)
    }

    @Test
    fun rowsThatAreGoneLeaveThePick() {
        val s = Selection()
        s.toggleAll(listOf(1, 2, 3))
        s.keepOnly(listOf(2, 3, 4))
        assertEquals(setOf(2L, 3L), s.ids)
        assertFalse(s.allOf(emptyList()))
    }
}
