package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The name a file from a page is saved under, and how big it may be. */
class BlobSaverTest {

    @Test
    fun thePagesOwnNameIsUsedWhenItHasOne() {
        assertEquals("report.pdf", BlobSaver.name("report.pdf", "application/pdf"))
        assertEquals("clip.mp4", BlobSaver.name("clip.mp4", null))
    }

    @Test
    fun aNameWithoutAnEndingTakesOneFromTheType() {
        assertEquals("report.pdf", BlobSaver.name("report", "application/pdf"))
        assertEquals("song.mp3", BlobSaver.name("song", "audio/mpeg"))
        assertEquals("sheet.csv", BlobSaver.name("sheet", "text/csv"))
        assertEquals("file.bin", BlobSaver.name("file", null))
    }

    @Test
    fun aNameWithNothingInItStillGetsOne() {
        assertEquals("download.pdf", BlobSaver.name("", "application/pdf"))
        assertEquals("download.bin", BlobSaver.name(null, null))
    }

    @Test
    fun aNameCannotWalkOutOfTheFolder() {
        assertEquals("passwd.bin", BlobSaver.name("../../etc/passwd", null))
        assertFalse(BlobSaver.name("a/b/../c.pdf", null).contains("/"))
    }

    @Test
    fun aBlobPastTheLimitIsRefusedWithAReason() {
        assertTrue(BlobSaver.fits(1024))
        assertTrue(BlobSaver.fits(0))
        assertTrue(BlobSaver.fits(BlobSaver.MAX_BYTES))
        assertFalse(BlobSaver.fits(BlobSaver.MAX_BYTES + 1))
        assertTrue(BlobSaver.tooBigNote(900L * 1024 * 1024).contains("Too large"))
    }
}
