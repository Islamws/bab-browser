package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A download that failed because the server was busy deserves another try; one
 * that failed because the file is not there does not, and he is told why instead
 * of watching it try for ever.
 */
class RetryTest {

    @Test
    fun aBusyServerOrADroppedConnectionIsWorthAnotherTry() {
        assertTrue(Retry.isTransient("HTTP 503 Service Unavailable"))
        assertTrue(Retry.isTransient("Connection reset by peer"))
        assertTrue(Retry.isTransient("Read timed out"))
        assertTrue(Retry.isTransient("Unable to resolve host \"cdn.example.com\""))
    }

    @Test
    fun aFileThatIsNotThereIsNotWorthAnotherTry() {
        assertFalse(Retry.isTransient("HTTP 404 Not Found"))
        assertFalse(Retry.isTransient("HTTP 403 Forbidden"))
        assertFalse(Retry.isTransient("HTTP 410 Gone"))
    }

    @Test
    fun thereIsACapOnTheTries() {
        assertTrue(Retry.shouldTryAgain("HTTP 503", 0))
        assertTrue(Retry.shouldTryAgain("HTTP 503", Retry.MAX_ATTEMPTS - 1))
        assertFalse(Retry.shouldTryAgain("HTTP 503", Retry.MAX_ATTEMPTS))
        assertFalse(Retry.shouldTryAgain("HTTP 404", 0))
    }

    @Test
    fun theSpeedCeilingMeansWhatItSays() {
        assertEquals(1000L, SpeedLimit.millisFor(1024 * 1024, 1024 * 1024))
        assertEquals(0L, SpeedLimit.millisFor(1024 * 1024, 0))
        assertEquals(500L, SpeedLimit.millisFor(512 * 1024, 1024 * 1024))
    }
}
