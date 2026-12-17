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
        error: String? = null,
        updated: Long = 0
    ) = Job(id, "https://a.example/x", name, "video/mp4", total, done, status, error, null, 0, updated = updated)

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
    fun aFinishedLineNeverReadsZero() {
        // The row was left holding a zero counter when the file was handed on;
        // a whole file must not be called 0%.
        val right = ShadeLines.right(job(6, "bab-1.0.84.zip", Jobs.DONE, 0, 2_700_000))
        assertTrue(right, right.contains("100%"))
        assertTrue(right, !right.startsWith("0%"))
        assertTrue(right, right.contains("Completed"))
        // A finished job with no size at all says nothing about a percentage
        // rather than inventing one.
        val unknown = ShadeLines.right(job(7, "mystery", Jobs.DONE, 0, 0))
        assertTrue(unknown, !unknown.contains("%"))
        assertTrue(unknown, unknown.contains("Completed"))
    }

    @Test
    fun onlyTheLastFinishedDownloadIsShown() {
        val jobs = (1..6).map { job(it.toLong(), "file" + it + ".zip", Jobs.DONE, 100, 100, updated = it * 1000L) }
        val shown = ShadeLines.shown(jobs)
        assertEquals(1, shown.size)
        assertEquals("file6.zip", shown.single().name)
        val (lines, more) = ShadeLines.lines(jobs)
        assertEquals(1, lines.size)
        assertEquals(0, more)
        assertEquals("One download finished", ShadeLines.title(jobs))
    }

    @Test
    fun failuresAndWhatIsMovingAreAllKept() {
        val jobs = listOf(
            job(1, "moving.mp4", Jobs.RUNNING, 5, 10, updated = 10),
            job(2, "failed-a.mp4", Jobs.FAILED, 5, 10, "404", updated = 20),
            job(3, "failed-b.mp4", Jobs.FAILED, 5, 10, "403", updated = 30),
            job(4, "old-done.zip", Jobs.DONE, 100, 100, updated = 40),
            job(5, "new-done.zip", Jobs.DONE, 100, 100, updated = 50)
        )
        val shown = ShadeLines.shown(jobs)
        assertEquals(4, shown.size)
        assertTrue(shown.any { it.name == "moving.mp4" })
        assertTrue(shown.any { it.name == "failed-a.mp4" })
        assertTrue(shown.any { it.name == "failed-b.mp4" })
        assertTrue(shown.any { it.name == "new-done.zip" })
        assertTrue(shown.none { it.name == "old-done.zip" })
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
