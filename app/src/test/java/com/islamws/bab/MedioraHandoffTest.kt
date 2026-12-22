package com.islamws.bab

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MedioraHandoffTest {

    @Test
    fun `matches media pdf and archive mime types`() {
        assertTrue(MedioraHandoff.canHandle("file.bin", "audio/mpeg"))
        assertTrue(MedioraHandoff.canHandle("clip", "video/mp4; codecs=avc1"))
        assertTrue(MedioraHandoff.canHandle("shot", "image/webp"))
        assertTrue(MedioraHandoff.canHandle("doc", "application/pdf"))
        assertTrue(MedioraHandoff.canHandle("bundle", "application/zip"))
        assertTrue(MedioraHandoff.canHandle("bundle", "application/x-7z-compressed"))
        assertTrue(MedioraHandoff.canHandle("bundle", "application/vnd.rar"))
    }

    @Test
    fun `falls back to known extensions when mime is generic`() {
        assertTrue(MedioraHandoff.canHandle("song.MP3", "application/octet-stream"))
        assertTrue(MedioraHandoff.canHandle("movie.mkv", null))
        assertTrue(MedioraHandoff.canHandle("photo.heic", "application/octet-stream"))
        assertTrue(MedioraHandoff.canHandle("book.pdf", null))
        assertTrue(MedioraHandoff.canHandle("backup.tar.gz", "application/octet-stream"))
    }

    @Test
    fun `rejects unsupported types like apks and web pages`() {
        assertFalse(MedioraHandoff.canHandle("bab.apk", "application/vnd.android.package-archive"))
        assertFalse(MedioraHandoff.canHandle("page.html", "text/html"))
        assertFalse(MedioraHandoff.canHandle("notes.txt", "text/plain"))
        assertFalse(MedioraHandoff.canHandle("noext", null))
    }

    @Test
    fun `builds scoped ACTION_VIEW intent for content uris`() {
        val context = RuntimeEnvironment.getApplication()
        val intent = MedioraHandoff.viewIntent(
            context,
            "com.islamws.all_in_one",
            "content://media/external/video/media/42",
            "video/mp4; codecs=avc1"
        )
        assertNotNull(intent)
        assertEquals(Intent.ACTION_VIEW, intent!!.action)
        assertEquals("com.islamws.all_in_one", intent.`package`)
        assertEquals("video/mp4", intent.type)
        assertEquals("content://media/external/video/media/42", intent.data.toString())
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    @Test
    fun `returns null for blank target`() {
        val context = RuntimeEnvironment.getApplication()
        assertNull(MedioraHandoff.viewIntent(context, "com.islamws.all_in_one", "  ", "video/mp4"))
    }

    @Test
    fun `package list starts with primary Mediora package`() {
        assertEquals("com.islamws.all_in_one", MedioraHandoff.PACKAGES.first())
    }

    @Test
    fun `a plain file in Downloads goes over as a content link, not a file link`() {
        val context = RuntimeEnvironment.getApplication()
        @Suppress("DEPRECATION")
        // On a phone the public Downloads folder is Download/ under external
        // storage; Robolectric keeps the two apart, so the path is built here.
        val folder = java.io.File(
            android.os.Environment.getExternalStorageDirectory(),
            android.os.Environment.DIRECTORY_DOWNLOADS + "/Bab"
        )
        folder.mkdirs()
        val file = java.io.File(folder, "song.mp3").apply { writeText("x") }
        val intent = MedioraHandoff.viewIntent(context, "com.islamws.all_in_one", file.path, "audio/mpeg")
        assertNotNull(intent)
        assertEquals("content", intent!!.data!!.scheme)
    }
}
