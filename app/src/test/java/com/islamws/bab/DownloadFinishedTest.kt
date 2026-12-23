package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A 1.7 GB download was called finished halfway: the wait on its connections
 * ran out 150 seconds after the start, and the file's length (set to the full
 * size up front) passed for proof. Only pieces that cover every byte do now,
 * and the wait is counted from the last byte.
 */
class DownloadFinishedTest {

    private val total = 1_000L

    @Test
    fun `every byte covered and finished is a finished file`() {
        val pieces = listOf(Piece(0, 0, 499, 500), Piece(1, 500, 999, 500))
        assertTrue(Pieces.allArrived(pieces, total))
    }

    @Test
    fun `a piece cut short is not finished, whatever the file length says`() {
        val pieces = listOf(Piece(0, 0, 499, 500), Piece(1, 500, 999, 120))
        assertFalse(Pieces.allArrived(pieces, total))
    }

    @Test
    fun `a gap between pieces is not finished`() {
        val pieces = listOf(Piece(0, 0, 399, 400), Piece(1, 500, 999, 500))
        assertFalse(Pieces.allArrived(pieces, total))
    }

    @Test
    fun `pieces that stop before the end are not finished`() {
        assertFalse(Pieces.allArrived(listOf(Piece(0, 0, 799, 800)), total))
        assertFalse(Pieces.allArrived(emptyList(), total))
    }

    @Test
    fun `the order the pieces were cut in does not matter`() {
        val pieces = listOf(Piece(2, 700, 999, 300), Piece(0, 0, 349, 350), Piece(1, 350, 699, 350))
        assertTrue(Pieces.allArrived(pieces, total))
    }

    @Test
    fun `a long download that is still receiving is never given up on`() {
        val start = 0L
        // Twenty minutes in, the last byte a second ago: still alive.
        assertFalse(Pieces.hung(lastByteAt = start + 1_199_000L, now = start + 1_200_000L))
        // Nothing for longer than the limit: hung.
        assertTrue(Pieces.hung(lastByteAt = start, now = start + Pieces.HUNG_MS + 1))
    }

    @Test
    fun `the service waits on every worker and checks the pieces, not the length`() {
        val src = File("src/main/java/com/islamws/bab/DownloadService.kt").readText()
        assertTrue(src.contains("val latch = CountDownLatch(workers)"))
        assertFalse(src.contains("latch.await(150, java.util.concurrent.TimeUnit.SECONDS)"))
        assertTrue(src.contains("Pieces.hung(activity.get(), System.currentTimeMillis())"))
        assertTrue(src.contains("Pieces.allArrived("))
        assertFalse(src.contains("temp.length() < total * 95 / 100"))
    }
}
