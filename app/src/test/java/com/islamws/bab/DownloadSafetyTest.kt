package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A program must be called a program before it is saved, however it is
 * dressed up, and an ordinary file must never be frightened about.
 */
class DownloadSafetyTest {

    @Test
    fun anApkIsAnAndroidPackage() {
        val verdict = DownloadSafety.check("bab.apk", "https://example.com/bab.apk", null)
        assertEquals(DownloadSafety.Kind.ANDROID_PACKAGE, verdict?.kind)
        assertEquals("apk", verdict?.extension)
        assertTrue(DownloadSafety.isDangerous("app.XAPK", null, null))
        assertTrue(DownloadSafety.isDangerous("bundle.aab", null, null))
    }

    @Test
    fun programsAndScriptsAreNamed() {
        assertEquals(
            DownloadSafety.Kind.PROGRAM,
            DownloadSafety.check("setup.exe", null, null)?.kind
        )
        assertEquals(
            DownloadSafety.Kind.PROGRAM,
            DownloadSafety.check("tool.jar", null, null)?.kind
        )
        assertEquals(
            DownloadSafety.Kind.SCRIPT,
            DownloadSafety.check("run.ps1", null, null)?.kind
        )
        assertEquals(
            DownloadSafety.Kind.SCRIPT,
            DownloadSafety.check("install.sh", null, null)?.kind
        )
    }

    @Test
    fun ordinaryFilesAreLeftAlone() {
        assertNull(DownloadSafety.check("episode.mp4", "https://example.com/episode.mp4", "video/mp4"))
        assertNull(DownloadSafety.check("book.pdf", null, "application/pdf"))
        assertNull(DownloadSafety.check("photos.zip", null, "application/zip"))
        assertNull(DownloadSafety.check("notes", "https://example.com/notes", null))
        assertNull(DownloadSafety.check(null, null, null))
        assertFalse(DownloadSafety.isDangerous("song.mp3", null, "audio/mpeg"))
    }

    @Test
    fun theLastEndingIsTheOneThatCounts() {
        // A picture's name on a program is still a program, and the other
        // way round is still a picture.
        assertTrue(DownloadSafety.isDangerous("photo.jpg.apk", null, null))
        assertNull(DownloadSafety.check("app.apk.jpg", null, "image/jpeg"))
    }

    @Test
    fun theAddressIsReadPastItsQuestion() {
        assertTrue(
            DownloadSafety.isDangerous(
                "download",
                "https://example.com/files/app.apk?token=abc#part",
                null
            )
        )
        assertTrue(
            DownloadSafety.isDangerous(null, "https://example.com/app%2Eapk", null)
        )
        assertNull(
            DownloadSafety.check(null, "https://example.com/watch?v=app.apk", null)
        )
    }

    @Test
    fun aProgramRenamedAsAPictureIsCaughtByItsType() {
        val verdict = DownloadSafety.check(
            "photo.jpg",
            "https://example.com/photo.jpg",
            "application/vnd.android.package-archive"
        )
        assertEquals(DownloadSafety.Kind.ANDROID_PACKAGE, verdict?.kind)
        assertEquals(
            DownloadSafety.Kind.PROGRAM,
            DownloadSafety.check("file.bin.txt", null, "application/x-msdownload")?.kind
        )
    }

    @Test
    fun theWarningSpeaksBothLanguages() {
        val verdict = DownloadSafety.check("app.apk", null, null)!!
        val warning = DownloadSafety.warning(verdict)
        assertTrue(warning, warning.contains("Android app"))
        assertTrue(warning, warning.contains("تطبيق أندرويد"))
        assertTrue(warning, warning.contains(".apk"))
    }
}
