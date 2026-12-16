package com.islamws.bab

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A link he has already downloaded is not offered again as if it were new: the
 * finished row is found and the prompt opens it instead. A link still in the
 * list, or one that failed, is not "already downloaded".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class SavedFileTest {

    private fun job(url: String, status: String, id: Long = 1L) = Job(
        id = id,
        url = url,
        name = "bab apk.zip",
        mime = "application/zip",
        total = 2400,
        done = 2400,
        status = status,
        error = null,
        target = "content://downloads/1",
        created = 0L
    )

    @Test
    fun aFinishedDownloadOfTheSameLinkIsFound() {
        val jobs = listOf(job("https://host.example/bab.apk.zip", Jobs.DONE))
        assertEquals(1L, SavedFile.finishedFor(jobs, "https://host.example/bab.apk.zip")?.id)
        // A fragment never changes which file a link points at.
        assertEquals(1L, SavedFile.finishedFor(jobs, "https://host.example/bab.apk.zip#top")?.id)
    }

    @Test
    fun onlyAFinishedOneCounts() {
        listOf(Jobs.QUEUED, Jobs.RUNNING, Jobs.PAUSED, Jobs.FAILED).forEach { status ->
            val jobs = listOf(job("https://host.example/a.zip", status))
            assertNull("a " + status + " download is not already downloaded", SavedFile.finishedFor(jobs, "https://host.example/a.zip"))
        }
    }

    @Test
    fun anotherLinkIsAnotherFile() {
        val jobs = listOf(job("https://host.example/a.zip", Jobs.DONE))
        assertNull(SavedFile.finishedFor(jobs, "https://host.example/b.zip"))
        // The query is part of the address on these sites, so it is not ignored.
        assertNull(SavedFile.finishedFor(jobs, "https://host.example/a.zip?token=2"))
        assertNull(SavedFile.finishedFor(emptyList(), "https://host.example/a.zip"))
        assertNull(SavedFile.finishedFor(jobs, ""))
    }

    @Test
    fun theAddressesAreComparedTheSameWayTwice() {
        assertEquals("https://h.example/a.zip", SavedFile.comparable("  https://H.example/a.zip#x "))
        assertEquals("", SavedFile.comparable(""))
    }

    @Test
    fun aPromptLeftBehindByAnOlderBuildIsCleared() {
        val app: Application = ApplicationProvider.getApplicationContext()
        Prefs.init(app)
        val sp = app.getSharedPreferences("bab", Context.MODE_PRIVATE)
        sp.edit().putString("pending_download", "https://host.example/a.zip").apply()
        sp.edit().putString("prompt_url", "https://host.example/a.zip").apply()
        Prefs.clearStoredPrompt(app)
        assertNull(sp.getString("pending_download", null))
        assertNull(sp.getString("prompt_url", null))
    }
}
