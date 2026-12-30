package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PillWarpTest {

    @Test
    fun theSpringStartsAtZeroEndsAtOneAndWobblesWhenLoose() {
        assertEquals(0f, PillWarp.spring(0f, 0.3f, 15f), 0f)
        assertEquals(1f, PillWarp.spring(1f, 0.3f, 15f), 0f)
        // Nearly settled just before the end, so the jump to 1 cannot be seen.
        assertEquals(1f, PillWarp.spring(0.99f, 0.32f, 15f), 0.02f)
        assertEquals(1f, PillWarp.spring(0.99f, 0.78f, 13f), 0.01f)
        val loose = (1..99).map { PillWarp.spring(it / 100f, 0.32f, 15f) }
        assertTrue("a loose spring goes past 1", loose.any { it > 1.05f })
        val firm = (1..99).map { PillWarp.spring(it / 100f, 0.78f, 13f) }
        assertTrue("a firm one barely does", firm.all { it < 1.03f })
    }

    @Test
    fun theBarRisesFreelyThenHarderAndNeverPastItsMost() {
        assertEquals(0f, PillWarp.lift(-10f, 64f), 0f)
        val small = PillWarp.lift(10f, 64f)
        assertTrue(small > 8f && small < 10f)
        assertTrue(PillWarp.lift(2000f, 64f) <= 64f)
        assertTrue(PillWarp.lift(200f, 64f) > PillWarp.lift(100f, 64f))
    }

    @Test
    fun theBendIsHighestUnderTheFinger() {
        assertEquals(1f, PillWarp.bump(50f, 50f, 30f), 0f)
        assertTrue(PillWarp.bump(80f, 50f, 30f) < 1f)
        assertTrue(PillWarp.bump(200f, 50f, 30f) < 0.01f)
        assertEquals(PillWarp.bump(20f, 50f, 30f), PillWarp.bump(80f, 50f, 30f), 0.0001f)
    }

    @Test
    fun theBubbleIsHitWithinItsRadius() {
        assertTrue(PillWarp.onBubble(100f, 100f, 110f, 110f, 46f))
        assertFalse(PillWarp.onBubble(200f, 100f, 110f, 110f, 46f))
    }
}
