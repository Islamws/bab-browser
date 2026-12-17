package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class FoldersTest {

    @Test
    fun videoGoesToVideos() {
        assertEquals(Folders.VIDEOS, Folders.folder("episode.mp4", "video/mp4"))
        assertEquals(Folders.VIDEOS, Folders.folder("episode.mkv", null))
        assertEquals(Folders.VIDEOS, Folders.folder("joined.ts", "video/mp2t"))
    }

    @Test
    fun soundGoesToMusic() {
        assertEquals(Folders.MUSIC, Folders.folder("song.mp3", null))
        assertEquals(Folders.MUSIC, Folders.folder("x", "audio/mpeg"))
    }

    @Test
    fun picturesGoToPhotos() {
        assertEquals(Folders.PHOTOS, Folders.folder("shot.jpg", null))
        assertEquals(Folders.PHOTOS, Folders.folder("x", "image/webp"))
    }

    @Test
    fun archivesGoToCompressed() {
        assertEquals(Folders.COMPRESSED, Folders.folder("bab-1.0.77.zip", null))
        assertEquals(Folders.COMPRESSED, Folders.folder("x.rar", null))
        assertEquals(Folders.COMPRESSED, Folders.folder("x", "application/zip"))
    }

    @Test
    fun appsGoToPrograms() {
        assertEquals(Folders.PROGRAMS, Folders.folder("bab.apk", null))
        assertEquals(Folders.PROGRAMS, Folders.folder("x", "application/vnd.android.package-archive"))
    }

    @Test
    fun documentsGoToDocuments() {
        assertEquals(Folders.DOCUMENTS, Folders.folder("lease.pdf", null))
        assertEquals(Folders.DOCUMENTS, Folders.folder("notes.docx", null))
        assertEquals(Folders.DOCUMENTS, Folders.folder("x.srt", null))
        assertEquals(Folders.DOCUMENTS, Folders.folder("x", "text/plain"))
    }

    @Test
    fun anythingUnrecognisedGoesToOthers() {
        assertEquals(Folders.OTHERS, Folders.folder("data.bin", null))
        assertEquals(Folders.OTHERS, Folders.folder("noending", null))
        assertEquals(Folders.OTHERS, Folders.folder(null, null))
    }

    @Test
    fun theTypeWinsOverTheName() {
        assertEquals(Folders.VIDEOS, Folders.folder("something.zip", "video/mp4"))
    }

    @Test
    fun anAddressIsTheLastResort() {
        assertEquals(Folders.VIDEOS, Folders.folder(null, null, "https://a.example/x.mp4?sig=1"))
    }

    @Test
    fun theFolderIsAlwaysOneOfSeven() {
        val all = setOf(
            Folders.VIDEOS, Folders.MUSIC, Folders.PHOTOS, Folders.DOCUMENTS,
            Folders.COMPRESSED, Folders.PROGRAMS, Folders.OTHERS
        )
        listOf("a.mp4", "a.mp3", "a.jpg", "a.pdf", "a.zip", "a.apk", "a.bin", "").forEach {
            org.junit.Assert.assertTrue(all.contains(Folders.folder(it, null)))
        }
    }
}
