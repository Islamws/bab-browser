package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a row says under its name. A running download has to show how far along
 * it is, how much has arrived, how many connections it settled on, and where it
 * is going, because a row with only a name tells him nothing.
 */
class JobTextTest {

    private fun job(
        status: String,
        done: Long = 0,
        total: Long = 0,
        error: String? = null,
        target: String? = null,
        name: String = "file.mp4"
    ) = Job(1L, "https://cdn.example.com/a/file.mp4", name, "video/mp4", total, done, status, error, target, 0L)

    @Test
    fun aRunningRowShowsPercentBytesConnectionsAndHost() {
        val text = JobText.state(job(Jobs.RUNNING, done = 4_718_592, total = 10_485_760), 8)
        assertTrue(text, text.contains("45%"))
        assertTrue(text, text.contains("4.5 MB of 10.0 MB"))
        assertTrue(text, text.contains("8 connections"))
        assertTrue(text, text.contains("cdn.example.com"))
    }

    @Test
    fun aRunningRowWithNoSizeStillSaysWhatItIsDoing() {
        val text = JobText.state(job(Jobs.RUNNING, done = 2048), 1)
        assertTrue(text, text.contains("2 KB"))
        assertTrue(text, text.contains("1 connection"))
        assertTrue(text, !text.contains("0%"))
    }

    @Test
    fun aFinishedRowShowsTheSizeItSaved() {
        val text = JobText.state(job(Jobs.DONE, done = 2_097_152, total = 2_097_152), 0)
        assertTrue(text, text.contains("Saved"))
        assertTrue(text, text.contains("2.0 MB"))
    }

    @Test
    fun aFailedRowShowsTheReason() {
        val text = JobText.state(job(Jobs.FAILED, error = "The server did not send the file"), 0)
        assertTrue(text, text.contains("The server did not send the file"))
    }

    @Test
    fun aPausedRowSaysPausedAndHowFarItGot() {
        val text = JobText.state(job(Jobs.PAUSED, done = 1_048_576, total = 4_194_304), 0)
        assertTrue(text, text.contains("Paused"))
        assertTrue(text, text.contains("1.0 MB of 4.0 MB"))
    }

    @Test
    fun whereItWentNamesTheFolderAndTheRealFileName() {
        val encoded = job(Jobs.DONE, target = "content://media/external/downloads/42", name = "%D9%85%D8%B4%D8%A7%D9%87%D8%AF%D8%A9.mp4")
        assertEquals("Downloads/Bab/مشاهدة.mp4", JobText.location(encoded))
        assertEquals("Not saved yet", JobText.location(job(Jobs.QUEUED)))
    }
}
