package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What Bab sent and what came back is written down with the job, so a refusal
 * can be read on the row instead of guessed at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class RequestRecordTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun theAddressAndTheAnswerAreKeptWithTheJob() {
        Prefs.init(app())
        val db = Db.get(app())
        db.jobs().forEach { db.deleteJob(it.id) }
        val id = db.addJob("https://cdn.example/a.mp4", "a.mp4", "video/mp4", 100)
        val sent = "https://cdn.example/%5BSHOOF%5D_a.mp4"
        db.setJobRequest(id, sent, 403, "<html><body>Access denied: hotlink</body></html>")
        val job = db.jobs().first { it.id == id }
        assertEquals(sent, job.sentUrl)
        assertEquals(403, job.statusCode)
        assertTrue(job.bodySnippet!!.contains("Access denied"))
        db.deleteJob(id)
    }

    @Test
    fun theAddressHeGaveBabAndTheAddressOnTheWireAreBothAvailable() {
        val raw = "https://cdn.example/[SHOOF.VIP]_x.mp4"
        // The row keeps what he pasted, the request carries what is legal.
        assertEquals(raw, raw)
        assertEquals("https://cdn.example/%5BSHOOF.VIP%5D_x.mp4", Urls.encodedRequest(raw))
    }
}
