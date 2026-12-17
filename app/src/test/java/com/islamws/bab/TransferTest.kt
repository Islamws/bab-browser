package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferTest {

    @Test
    fun aRunningJobContinues() {
        assertTrue(Transfer.continues(paused = false, cancelled = false, stopped = false))
    }

    @Test
    fun aPausedJobStops() {
        assertFalse(Transfer.continues(paused = true, cancelled = false, stopped = false))
    }

    @Test
    fun aCancelledJobStops() {
        assertFalse(Transfer.continues(paused = false, cancelled = true, stopped = false))
    }

    @Test
    fun aFailedJobStops() {
        assertFalse(Transfer.continues(paused = false, cancelled = false, stopped = true))
    }

    @Test
    fun theRowGetsTheReasonInWords() {
        assertEquals("Cancelled", Transfer.why(paused = true, cancelled = true))
        assertEquals("Paused", Transfer.why(paused = true, cancelled = false))
        assertEquals("Stopped", Transfer.why(paused = false, cancelled = false))
    }
}
