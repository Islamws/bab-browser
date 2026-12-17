package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeLinesTest {

    private fun job(
        id: Long,
        name: String,
        status: String,
        done: Long = 0,
        total: Long = 0,
        error: String? = null
    ) = Job(id, "https://a.example/x", name, "video/mp4", total, done, status, error, null, 0)

    @Test
    fun aFinishedLineReadsLikeHisReference() {
        val line = ShadeLines.Line("bab-1.0.77.zip", ShadeLines.right(job(1, "bab-1.0.77.zip", Jobs.DONE, 2_700_000, 2_700_000)), 100)
        assertTrue(line.right.contains("100%"))
        assertTrue(line.right.contains("2.6 MB") || line.right.contains("2.7 MB"))
        assertTrue(line.right.contains("Completed"))
    }

    @Test
    fun aRunningLineSaysDownloading() {
        val right = ShadeLines.right(job(2, "episode.mp4", Jobs.RUNNING, 500, 1000))
        assertTrue(right.contains("50%"))
        assertTrue(right.contains("Downloading"))
    }

    @Test
    fun aWaitingLineSaysWhyItWaits() {
        assertTrue(ShadeLines.right(job(3, "a", Jobs.QUEUED, 0, 0, Wifi.WAITING)).contains("Waiting for Wi-Fi"))
        assertTrue(ShadeLines.right(job(4, "a", Jobs.QUEUED)).contains("Waiting"))
    }

    @Test
    fun anUnknownSizeShowsTheBytesSoFar() {
        val right = ShadeLines.right(job(5, "a", Jobs.RUNNING, 3_000_000, 0))
        assertTrue(right.contains("2.9 MB") || right.contains("3.0 MB"))
        assertTrue(!right.contains("%"))
    }

    @Test
    fun aLongListShowsTheFirstFewAndCountsTheRest() {
        val jobs = (1..9).map { job(it.toLong(), "file" + it, Jobs.RUNNING, 1, 2) }
        val (lines, more) = ShadeLines.lines(jobs, 5)
        assertEquals(5, lines.size)
        assertEquals(4, more)
    }

    @Test
    fun whatIsMovingComesBeforeWhatEnded() {
        val jobs = listOf(
            job(1, "done.mp4", Jobs.DONE, 10, 10),
            job(2, "moving.mp4", Jobs.RUNNING, 5, 10),
            job(3, "failed.mp4", Jobs.FAILED, 5, 10)
        )
        val (lines, _) = ShadeLines.lines(jobs, 5)
        assertEquals("moving.mp4", lines.first().name)
        // A failure is worth seeing before a success, so it comes first of the
        // two endings.
        assertEquals("failed.mp4", lines[1].name)
        assertEquals("done.mp4", lines.last().name)
    }

    @Test
    fun theTitleCountsWhatIsHappening() {
        assertEquals("Downloading 2 files", ShadeLines.title(listOf(
            job(1, "a", Jobs.RUNNING), job(2, "b", Jobs.RUNNING)
        )))
        assertEquals("One download finished", ShadeLines.title(listOf(job(1, "a", Jobs.DONE))))
    }

    @Test
    fun theOverallBarIsOnlyThereWhenSizesAreKnown() {
        assertEquals(-1, ShadeLines.overall(listOf(job(1, "a", Jobs.RUNNING, 5, 0))))
        assertEquals(50, ShadeLines.overall(listOf(job(1, "a", Jobs.RUNNING, 50, 100))))
    }
}
