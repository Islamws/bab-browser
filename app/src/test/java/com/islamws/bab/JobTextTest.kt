package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun aRowSaysWhatItIsDoingInOneWord() {
        assertEquals("Downloading", JobText.stateWord(job(Jobs.RUNNING)))
        assertEquals("Paused", JobText.stateWord(job(Jobs.PAUSED)))
        assertEquals("Finished", JobText.stateWord(job(Jobs.DONE)))
        assertEquals("Error", JobText.stateWord(job(Jobs.FAILED)))
        assertEquals("Queued", JobText.stateWord(job(Jobs.QUEUED)))
    }

    @Test
    fun aRunningRowCountsTheTimeAndAFinishedOneSaysHowLongAgo() {
        val started = 1_000_000L
        val running = Job(1L, "https://a/b.mp4", "b.mp4", "video/mp4", 100, 10, Jobs.RUNNING, null, null, started)
        assertEquals("1:05", JobText.timeText(running, started + 65_000))
        val done = Job(2L, "https://a/b.mp4", "b.mp4", "video/mp4", 100, 100, Jobs.DONE, null, "content://x", started)
        assertEquals("just now", JobText.timeText(done, started + 60_000))
        assertEquals("3h ago", JobText.timeText(done, started + 3 * 3_600_000))
        assertEquals("2d ago", JobText.timeText(done, started + 50 * 3_600_000))
    }

    private fun named(name: String, mime: String?) =
        Job(9L, "https://a/" + name, name, mime, 1, 1, Jobs.DONE, null, null, 0L)

    @Test
    fun theRowKnowsWhatKindOfFileItIs() {
        val video = JobText.iconFor(named("episode.mp4", null))
        val audio = JobText.iconFor(named("song.mp3", null))
        val image = JobText.iconFor(named("poster.jpg", null))
        val archive = JobText.iconFor(named("pack.zip", null))
        val document = JobText.iconFor(named("paper.pdf", null))
        val other = JobText.iconFor(named("unknown", null))
        val kinds = listOf(video, audio, image, archive, document)
        assertEquals("two kinds share a picture", kinds.size, kinds.toSet().size)
        assertTrue("an unknown file should fall back to the plain one", other != video && other != audio)
        assertEquals("a name with no extension falls back too", other, JobText.iconFor(named("noextension", null)))
        assertEquals(
            "the mime type counts even when the name says nothing",
            video,
            JobText.iconFor(named("stream", "video/mp4"))
        )
    }

    @Test
    fun aStreamBabLeavesAloneSaysWhyInPlainWords() {
        val drm = JobText.closedStream(StreamPlaylist.Block.DRM)
        val other = JobText.closedStream(StreamPlaylist.Block.OTHER)
        assertTrue("DRM has to be named as DRM: " + drm, drm.contains("DRM"))
        assertFalse("plain encryption is not DRM: " + other, other.contains("DRM"))
        assertTrue(other, other.contains("encrypted"))
        assertTrue(drm, drm.contains("leaves it alone"))
        assertTrue(other, other.contains("leaves it alone"))
        assertTrue(JobText.closedSound(StreamPlaylist.Block.DRM).contains("DRM"))
        assertFalse(JobText.closedSound(StreamPlaylist.Block.OTHER).contains("DRM"))
    }

    @Test
    fun everyFileLandsInTheKindHeWouldLookUnder() {
        fun job(name: String, mime: String?) = Job(
            1L, "https://host.example/" + name, name, mime, 100L, 100L, Jobs.DONE, null, "content://x", 0L
        )
        assertEquals("Video", JobText.category(job("مشاهدة مسلسل.mp4", null)))
        assertEquals("Video", JobText.category(job("clip", "video/mp4")))
        assertEquals("Audio", JobText.category(job("song.mp3", null)))
        assertEquals("Pictures", JobText.category(job("photo.JPG", null)))
        assertEquals("Archives", JobText.category(job("bab apk.zip", null)))
        assertEquals("Apps", JobText.category(job("bab.apk", "application/vnd.android.package-archive")))
        assertEquals("Documents", JobText.category(job("notes.pdf", null)))
        assertEquals("Other", JobText.category(job("mystery", null)))
    }

    @Test
    fun oneConnectionSaysWhyWhenTheServerOrTheSettingDecided() {
        val running = job(Jobs.RUNNING, done = 4_718_592, total = 10_485_760)
        assertTrue(JobText.state(running, 1, 0, JobText.OneWhy.NO_PIECES)
            .contains("1 connection: the server won't send it in pieces"))
        assertTrue(JobText.state(running, 1, 0, JobText.OneWhy.REFUSED).contains("1 connection: the server refused more"))
        // No reason known: the card reads as before.
        assertTrue(JobText.state(running, 1).contains("1 connection"))
        assertTrue(!JobText.state(running, 1).contains("1 connection:"))
        // Once it grows, the reason is gone from the card.
        assertTrue(!JobText.state(running, 6, 0, JobText.OneWhy.REFUSED).contains("refused"))
    }
}
