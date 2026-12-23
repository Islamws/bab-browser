package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class BackBounceTest {

    private val trap = "https://ads.example/landing"
    private val page = "https://news.example/story"

    @Test
    fun anOrdinaryBackIsOneStep() {
        assertEquals(1, BackBounce.steps(page, null, 0L, 10_000L, 5))
        assertEquals(1, BackBounce.steps(page, trap, 9_000L, 10_000L, 5))
    }

    @Test
    fun thrownForwardAgainTheNextBackSkipsTheTrap() {
        // He pressed Back from the trap page a second ago and is on it again.
        assertEquals(2, BackBounce.steps(trap, trap, 9_000L, 10_000L, 5))
    }

    @Test
    fun comingBackLaterIsHisOwnChoice() {
        val later = 9_000L + BackBounce.WINDOW_MS + 1
        assertEquals(1, BackBounce.steps(trap, trap, 9_000L, later, 5))
    }

    @Test
    fun neverMoreStepsThanTheHistoryHas() {
        assertEquals(0, BackBounce.steps(trap, trap, 9_000L, 10_000L, 0))
        assertEquals(1, BackBounce.steps(trap, trap, 9_000L, 10_000L, 1))
        assertEquals(1, BackBounce.steps(null, null, 9_000L, 10_000L, 5))
        assertEquals(1, BackBounce.steps("", "", 9_000L, 10_000L, 5))
    }
}
