package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageMimeTest {

    private val byEnding = mapOf("txt" to "text/plain", "zip" to "application/zip",
        "apk" to "application/vnd.android.package-archive", "jpeg" to "image/jpeg", "jpg" to "image/jpeg", "mp4" to "video/mp4")
    private val byMime = mapOf("text/plain" to "txt", "application/zip" to "zip", "image/jpeg" to "jpg", "video/mp4" to "mp4")

    private fun pick(name: String, server: String) = StorageMime.pick(name, server, byEnding::get, byMime::get)

    @Test
    fun theNameWinsWhenTheServerDisagrees() {
        assertEquals(StorageMime.BYTES, pick("README.md", "text/plain; charset=utf-8"))
        assertEquals(StorageMime.BYTES, pick("ci.yml", "text/plain"))
        assertEquals("application/vnd.android.package-archive", pick("app.apk", "application/zip"))
    }

    @Test
    fun nothingChangesWhenTheyAgree() {
        assertEquals("text/plain", pick("notes.txt", "text/plain"))
        assertEquals("image/jpeg", pick("photo.jpeg", "image/jpeg"))
        assertEquals("video/mp4", pick("clip.mp4", "video/mp4"))
        assertEquals(StorageMime.BYTES, pick("app.apk", StorageMime.BYTES))
        assertEquals("text/plain", pick("README", "text/plain"))
    }
}
