package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A job left in the running state by a process that died must not hold the
 * active slot for ever: it goes back in the queue, and the row says what it is
 * waiting for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class StaleJobTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun job(status: String, done: Long = 0L) = Job(
        1L, "https://cdn.example/film.mp4", "film.mp4", "video/mp4", 100L, done, status, null, null, 0L
    )

    @Test
    fun aRunningJobThatHasNotMovedGoesBackInTheQueue() {
        Prefs.init(app())
        val db = Db.get(app())
        db.jobs().forEach { db.deleteJob(it.id) }
        val id = db.addJob("https://cdn.example/a.mp4", "a.mp4", "video/mp4", 100)
        db.setJobStatus(id, Jobs.RUNNING)

        // Let a moment pass so the row is older than a one millisecond threshold.
        Thread.sleep(5)
        assertEquals(1, db.resetStaleRunning(1L))
        assertEquals(Jobs.QUEUED, db.jobs().first { it.id == id }.status)

        // And a job that is really running is left alone.
        db.setJobStatus(id, Jobs.RUNNING)
        assertEquals(0, db.resetStaleRunning(10 * 60_000L))
        assertEquals(Jobs.RUNNING, db.jobs().first { it.id == id }.status)
        db.deleteJob(id)
    }

    @Test
    fun aWaitingRowSaysWhatItIsWaitingFor() {
        val text = JobText.state(job(Jobs.QUEUED), 0, ahead = 2)
        assertEquals(true, text.contains("2 ahead of it"))
        assertEquals(true, JobText.state(job(Jobs.QUEUED), 0, ahead = 1).contains("one ahead of it"))
        assertEquals(true, JobText.state(job(Jobs.QUEUED), 0, ahead = 0).contains("next free slot"))
    }

    @Test
    fun aRunningRowWithNothingYetSaysItIsConnecting() {
        val text = JobText.state(job(Jobs.RUNNING, done = 0L), 4)
        assertEquals(true, text.contains("connecting"))
        val moving = JobText.state(job(Jobs.RUNNING, done = 50L), 4)
        assertEquals(false, moving.contains("connecting"))
    }
}
