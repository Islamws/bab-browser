package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StackShiftTest {

    /** One card is 250 dp tall with 14 dp under it: the arithmetic below uses
     *  plain numbers, because the plan only ever deals in pixels. */
    private val card = 264

    @Test
    fun closingAMiddleCardLiftsTheOnesUnderIt() {
        val before = mapOf(1 to 0, 2 to card, 3 to card * 2, -1 to card * 3)
        val after = mapOf(1 to 0, 3 to card, -1 to card * 2)
        val plan = StackShift.plan(before, after, 2000)
        // The card above the closed one stays exactly where it was.
        assertFalse(plan.slide.containsKey(1))
        // The two under it rise by one card each, so the gap closes.
        assertEquals(card, plan.slide[3])
        assertEquals(card, plan.slide[-1])
        assertEquals(setOf(2), plan.leaving)
        assertTrue(plan.arriving.isEmpty())
    }

    @Test
    fun closingTheLastCardMovesNothing() {
        val before = mapOf(1 to 0, 2 to card, -1 to card * 2)
        val after = mapOf(1 to 0, -1 to card)
        val plan = StackShift.plan(before, after, 2000)
        assertEquals(card, plan.slide[-1])
        assertEquals(setOf(2), plan.leaving)
    }

    @Test
    fun aNewTabEasesInAndTheNewTabCardMakesRoom() {
        val before = mapOf(1 to 0, 2 to card, -1 to card * 2)
        val after = mapOf(1 to 0, 2 to card, 3 to card * 2, -1 to card * 3)
        val plan = StackShift.plan(before, after, 2000)
        assertEquals(setOf(3), plan.arriving)
        // It arrives at its place rather than sliding into it.
        assertFalse(plan.slide.containsKey(3))
        // The new-tab card under it slides down out of the way.
        assertEquals(-card, plan.slide[-1])
        assertTrue(plan.leaving.isEmpty())
    }

    @Test
    fun aStackThatDidNotChangeDoesNothing() {
        val same = mapOf(1 to 0, 2 to card, -1 to card * 2)
        val plan = StackShift.plan(same, same, 2000)
        assertTrue(plan.slide.isEmpty())
        assertTrue(plan.arriving.isEmpty())
        assertTrue(plan.leaving.isEmpty())
    }

    @Test
    fun aLongSweepSlidesOnlySoFar() {
        val before = mapOf(1 to 0, 2 to card * 10)
        val after = mapOf(2 to 0)
        val plan = StackShift.plan(before, after, 600)
        // It would have travelled ten cards; it starts one screen's worth away.
        assertEquals(600, plan.slide[2])
        assertEquals(setOf(1), plan.leaving)
    }

    @Test
    fun aCardIsNeverBothArrivingAndLeaving() {
        val plan = StackShift.plan(mapOf(1 to 0), mapOf(2 to 0), 2000)
        assertEquals(setOf(2), plan.arriving)
        assertEquals(setOf(1), plan.leaving)
        assertTrue(plan.arriving.intersect(plan.leaving).isEmpty())
    }

    @Test
    fun noRoomToSlideMeansNoSlide() {
        val plan = StackShift.plan(mapOf(1 to 0, 2 to card), mapOf(2 to 0), 0)
        assertTrue(plan.slide.isEmpty())
        assertEquals(setOf(1), plan.leaving)
    }
}
