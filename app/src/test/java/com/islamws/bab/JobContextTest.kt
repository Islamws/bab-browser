package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A download keeps the page it came from: the referer, the agent and the site's
 * cookies. A hotlink-protected server answers 403 without them, so they have to
 * survive being written down and read back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class JobContextTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun thePageTheDownloadCameFromIsKeptWithIt() {
        Prefs.init(app())
        val db = Db.get(app())
        db.jobs().forEach { db.deleteJob(it.id) }
        val id = db.addJob(
            "https://cdn.example/film.mp4",
            "film.mp4",
            "video/mp4",
            1024,
            "https://site.example/watch/9",
            "Mozilla/5.0 Bab",
            "session=abc; other=1"
        )
        val job = db.jobs().firstOrNull { it.id == id }
        assertEquals("https://site.example/watch/9", job?.referer)
        assertEquals("Mozilla/5.0 Bab", job?.agent)
        assertEquals("session=abc; other=1", job?.cookie)
        db.deleteJob(id)
    }

    @Test
    fun aJobWithNoContextStillReadsBack() {
        Prefs.init(app())
        val db = Db.get(app())
        db.jobs().forEach { db.deleteJob(it.id) }
        val id = db.addJob("https://cdn.example/a.zip", "a.zip", "application/zip", 10)
        val job = db.jobs().firstOrNull { it.id == id }
        assertEquals(null, job?.referer)
        assertEquals(null, job?.agent)
        assertEquals(null, job?.cookie)
        db.deleteJob(id)
    }
}
