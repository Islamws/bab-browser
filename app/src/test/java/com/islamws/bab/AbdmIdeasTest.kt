package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AbdmIdeasTest {

    @Test
    fun theLowerCeilingWinsAndOnlyWhileBrowsing() {
        assertEquals(0L, SpeedLimit.ceiling(0, 0, true))
        assertEquals(512L, SpeedLimit.ceiling(0, 512, true))
        assertEquals(0L, SpeedLimit.ceiling(0, 512, false))
        assertEquals(1024L, SpeedLimit.ceiling(1024, 0, true))
        assertEquals(512L, SpeedLimit.ceiling(1024, 512, true))
        assertEquals(256L, SpeedLimit.ceiling(256, 2048, true))
        assertEquals(1024L, SpeedLimit.ceiling(1024, 512, false))
    }

    @Test
    fun aFullOrMissingDiskIsTheStorageNotTheLine() {
        assertTrue(StorageGuard.isStorage(java.io.IOException("write failed: ENOSPC (No space left on device)")))
        assertTrue(StorageGuard.isStorage(RuntimeException(java.io.IOException("EROFS (Read-only file system)"))))
        assertTrue(StorageGuard.isStorage(StorageGuard.StorageException(java.io.IOException("x"))))
        assertFalse(StorageGuard.isStorage(java.net.SocketTimeoutException("timeout")))
        assertFalse(StorageGuard.isStorage(java.io.IOException("Connection reset")))
        assertFalse(StorageGuard.isStorage(null))
    }

    @Test
    fun timesReadAsAddedStartedFinishedAndTook() {
        val lines = JobTimes.lines(1000L, 2000L, 2000L + 192_000L, { it }) { it.toString() }
        assertEquals(listOf("Added: 1000", "Started: 2000", "Finished: 194000", "Took 3m 12s"), lines)
        assertEquals(listOf("Added: 5"), JobTimes.lines(5L, 0L, 0L, { it }) { it.toString() })
        assertEquals("1h 4m", JobTimes.took(3_840_000L))
        assertEquals("40s", JobTimes.took(40_000L))
    }
}
