package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch

/**
 * Two downloads may run at once, and no file may be taken by two threads. The
 * queue hands each job to exactly one of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DownloadQueueTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    private fun db(): Db {
        Prefs.init(app())
        val database = Db.get(app())
        database.jobs().forEach { database.deleteJob(it.id) }
        return database
    }

    @Test
    fun theSameFileIsNeverTakenTwice() {
        val database = db()
        repeat(6) { index -> database.addJob("https://host.example/$index.zip", "$index.zip", "application/zip", 100) }

        val taken = CopyOnWriteArrayList<Long>()
        val start = CountDownLatch(1)
        val done = CountDownLatch(3)
        repeat(3) {
            Thread {
                start.await()
                while (true) {
                    val job = DownloadQueue.claim(database) ?: break
                    taken.add(job.id)
                }
                done.countDown()
            }.start()
        }
        start.countDown()
        done.await()

        assertEquals(6, taken.size)
        assertEquals("a job was handed to two threads", taken.size, taken.toSet().size)
        assertTrue("everything left running", database.jobs().all { it.status == Jobs.RUNNING })
        database.jobs().forEach { database.deleteJob(it.id) }
    }

    @Test
    fun anEmptyQueueHandsOutNothing() {
        val database = db()
        assertNull(DownloadQueue.claim(database))
    }

    @Test
    fun theNumberOfThreadsNeverPassesWhatHeAllowed() {
        assertEquals(0, DownloadQueue.threadsFor(2, 0))
        assertEquals(1, DownloadQueue.threadsFor(2, 1))
        assertEquals(2, DownloadQueue.threadsFor(2, 5))
        assertEquals(4, DownloadQueue.threadsFor(9, 5))
        assertEquals(1, DownloadQueue.threadsFor(0, 5))
    }

    @Test
    fun theSettingHoldsBetweenOneAndFour() {
        Prefs.init(app())
        Prefs.maxConcurrent = 3
        assertEquals(3, Prefs.maxConcurrent)
        Prefs.maxConcurrent = 9
        assertEquals(4, Prefs.maxConcurrent)
        Prefs.maxConcurrent = 0
        assertEquals(1, Prefs.maxConcurrent)
        Prefs.maxConcurrent = 2
    }

    private fun job(id: Long, created: Long, priority: Long = 0, wifiOnly: Boolean = false) = Job(
        id = id, url = "https://host.example/$id.zip", name = "$id.zip",
        mime = "application/zip", total = 100, done = 0,
        status = Jobs.QUEUED, error = null, target = null, created = created,
        priority = priority, wifiOnly = wifiOnly
    )

    @Test
    fun downloadThisFirstGoesAheadOfTheQueue() {
        val jobs = listOf(job(1, created = 300), job(2, created = 100, priority = 5), job(3, created = 200))
        assertEquals(2L, DownloadQueue.next(jobs)?.id)
        // Among equals the newest still goes first, as before.
        assertEquals(1L, DownloadQueue.next(listOf(job(1, 300), job(3, 200)))?.id)
    }

    @Test
    fun aWifiOnlyFileWaitsWithoutHoldingTheQueue() {
        val jobs = listOf(job(1, created = 300, wifiOnly = true), job(2, created = 100))
        assertEquals(2L, DownloadQueue.next(jobs, onWifi = false)?.id)
        assertEquals(1L, DownloadQueue.next(jobs, onWifi = true)?.id)
        assertNull(DownloadQueue.next(listOf(job(1, 300, wifiOnly = true)), onWifi = false))
    }
}
