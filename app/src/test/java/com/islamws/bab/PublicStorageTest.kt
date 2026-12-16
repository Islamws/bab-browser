package com.islamws.bab

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A download has to end up where other apps can see it, and the app has to be
 * able to tell whether a file is somewhere only Bab can reach.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class PublicStorageTest {

    private fun app(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun aFileInBabsOwnFolderIsRecognisedAsHidden() {
        val folder = app().getExternalFilesDir(null)!!.absolutePath
        assertTrue(PublicStorage.isPrivatePath(app(), folder + "/downloads/7-film.mp4"))
        assertFalse(PublicStorage.isPrivatePath(app(), "content://media/external/downloads/42"))
        assertFalse(PublicStorage.isPrivatePath(app(), "/storage/emulated/0/Download/Bab/film.mp4"))
        assertFalse(PublicStorage.isPrivatePath(app(), null))
    }

    @Test
    fun theDownloadsFolderIsNamedPlainly() {
        assertEquals("Downloads/Bab", PublicStorage.where())
    }

    @Test
    fun theKindOfFileIsGuessedFromTheNameSoItLandsInTheRightCollection() {
        assertEquals("video/mp4", PublicStorage.guessMime("episode.mp4"))
        assertEquals("audio/mpeg", PublicStorage.guessMime("song.mp3"))
        assertEquals("image/jpeg", PublicStorage.guessMime("poster.jpg"))
        assertEquals("application/pdf", PublicStorage.guessMime("paper.pdf"))
        assertEquals("application/octet-stream", PublicStorage.guessMime("mystery"))
    }

    @Test
    fun aHiddenFileIsSaidSoInTheRow() {
        val job = Job(
            1L, "https://a/b.mp4", "b.mp4", "video/mp4", 1, 1, Jobs.DONE, null,
            "/storage/emulated/0/Android/data/com.islamws.bab/files/downloads/1-b.mp4", 0L
        )
        assertTrue(JobText.location(job).startsWith("Bab's own folder"))
        val published = job.copy(target = "content://media/external/downloads/9")
        assertEquals("Downloads/Bab/b.mp4", JobText.location(published))
    }
}
