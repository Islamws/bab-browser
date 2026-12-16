package com.islamws.bab

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun anUnfinishedCopyIsFoundByLinkOrByName() {
        val jobs = listOf(
            job("https://host.example/a?t=1", Jobs.FAILED, id = 1L),
            job("https://other.example/b", Jobs.RUNNING, id = 2L),
            job("https://host.example/c", Jobs.DONE, id = 3L)
        )
        // A fresh token for the same file still finds both unfinished rows by name.
        assertEquals(listOf(1L, 2L), SavedFile.unfinishedFor(jobs, "https://host.example/a?t=2", "Bab APK.zip").map { it.id })
        // The same link with another name is still the same download.
        assertEquals(listOf(1L), SavedFile.unfinishedFor(jobs, "https://host.example/a?t=1", "other.zip").map { it.id })
        // A finished one is not "unfinished".
        assertTrue(SavedFile.unfinishedFor(jobs, "https://host.example/c", "c.zip").isEmpty())
    }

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

    @Test
    fun hisTapAlwaysDoesSomething() {
        // Already downloaded or not, his tap asks, or starts when the question is off.
        assertEquals(DownloadAsk.Choice.ASK, DownloadAsk.decide(true, true, true))
        assertEquals(DownloadAsk.Choice.ASK, DownloadAsk.decide(false, true, true))
        assertEquals(DownloadAsk.Choice.START, DownloadAsk.decide(true, false, true))
        assertEquals(DownloadAsk.Choice.START, DownloadAsk.decide(false, false, true))
    }

    @Test
    fun aDownloadThePageStartedByItselfIsSilent() {
        assertEquals(DownloadAsk.Choice.SKIP, DownloadAsk.decide(false, true, false))
        assertEquals(DownloadAsk.Choice.SKIP, DownloadAsk.decide(true, true, false))
        // Unless he turned the question off: then the page's own download runs.
        assertEquals(DownloadAsk.Choice.START, DownloadAsk.decide(false, false, false))
    }

    @Test
    fun aTapIsNeverSwallowed() {
        // The rule that matters: no combination of the other two makes his tap silent.
        listOf(true, false).forEach { already ->
            listOf(true, false).forEach { ask ->
                assertTrue(
                    "his tap was swallowed: already=" + already + " ask=" + ask,
                    DownloadAsk.decide(already, ask, true) != DownloadAsk.Choice.SKIP
                )
            }
        }
    }

    @Test
    fun aFinishedAddressIsRememberedAcrossRestarts() {
        val app: Application = ApplicationProvider.getApplicationContext()
        Prefs.init(app)
        Prefs.rememberFinished("https://host.example/bab.apk.zip#top")
        assertTrue(Prefs.finishedBefore("https://host.example/bab.apk.zip"))
        assertTrue(Prefs.finishedBefore("https://host.example/bab.apk.zip?again=1") == false)
        assertFalse(Prefs.finishedBefore("https://host.example/other.zip"))
        assertFalse(Prefs.finishedBefore(""))
        Prefs.rememberFinished("")
    }
}
