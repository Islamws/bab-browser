package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tap on a link that turns out to be a file has to start or ask, whatever the
 * address looks like and wherever the redirect lands.
 */
class FileNavTest {

    @Test
    fun anAddressThatNamesAFileIsAFile() {
        assertTrue(FileNav.looksLikeFile("https://github.com/Islamws/bab-browser/releases/download/apk/bab-1.0.50.zip"))
        assertTrue(FileNav.looksLikeFile("https://host.example/app.apk"))
        assertTrue(FileNav.looksLikeFile("https://host.example/film.MKV?token=1"))
        assertFalse(FileNav.looksLikeFile("https://host.example/watch"))
        assertFalse(FileNav.looksLikeFile("https://host.example/index.html"))
    }

    @Test
    fun aRedirectToAnotherHostStillEndsInTheFile() {
        // GitHub answers with a redirect to another host whose path is a long id
        // and carries the ending only in the disposition.
        val finalUrl = "https://objects.githubusercontent.com/github-production-release-asset-2e65be/123456/abcdef"
        assertTrue("an address with no ending has to be looked at", FileNav.needsProbe(finalUrl))
        assertTrue("the response settles it", FileNav.isFileResponse("application/octet-stream", "attachment; filename=bab-1.0.50.zip"))
        assertEquals("bab-1.0.50.zip", FileNav.fileName("attachment; filename=bab-1.0.50.zip", finalUrl))
    }

    @Test
    fun aFileNameOnlyInTheDispositionIsUsed() {
        assertEquals("bab apk.zip", FileNav.fileName("attachment; filename*=UTF-8''bab%20apk.zip", "https://h.example/9f8e7d"))
        assertEquals("report.pdf", FileNav.fileName("inline; filename=\"report.pdf\"", "https://h.example/9f8e7d"))
        assertEquals("9f8e7d", FileNav.fileName(null, "https://h.example/9f8e7d"))
        assertEquals("a.zip", FileNav.fileName(null, "https://h.example/a.zip?x=1"))
    }

    @Test
    fun aZipFromADifferentHostIsStillAZip() {
        assertTrue(FileNav.suspicious("https://cdn.other.example/9f8e/file", "mycima.fly"))
        assertTrue(FileNav.isFileResponse("application/zip", null))
        // A page on the same host with a normal address is left alone.
        assertFalse(FileNav.suspicious("https://mycima.fly/watch/123", "mycima.fly"))
        assertFalse(FileNav.isFileResponse("text/html; charset=utf-8", null))
    }

    @Test
    fun aPageIsNotMistakenForAFile() {
        assertFalse(FileNav.isFileResponse("text/html", null))
        assertFalse(FileNav.isFileResponse("application/xhtml+xml", null))
        assertFalse(FileNav.isFileResponse("application/json", null))
        assertFalse(FileNav.isFileResponse("image/jpeg", null))
        assertFalse(FileNav.isFileResponse(null, null))
        assertTrue(FileNav.isFileResponse("application/pdf", null))
        assertTrue(FileNav.isFileResponse("video/mp4", null))
        assertTrue(FileNav.isFileResponse("application/vnd.android.package-archive", null))
        // A disposition of attachment wins even over a type a browser can show.
        assertTrue(FileNav.isFileResponse("text/html", "attachment; filename=x.html"))
    }

    @Test
    fun anAddressHandedToBabFromOutsideGoesToTheDownloaderWhenItNamesAFile() {
        // The link he taps in another app, pasted in, or opened with: it is a file.
        assertEquals(
            FileNav.Route.DOWNLOAD,
            FileNav.route("https://github.com/Islamws/bab-browser/releases/download/apk/bab-1.0.51.zip")
        )
        assertEquals(FileNav.Route.DOWNLOAD, FileNav.route("https://host.example/app.apk"))
        // A redirect whose address says nothing is opened, and the response decides.
        assertEquals(
            FileNav.Route.PAGE,
            FileNav.route("https://objects.githubusercontent.com/github-production-release-asset-2e65be/1/abc")
        )
        assertEquals(FileNav.Route.PAGE, FileNav.route("https://mycima.fly/watch/123"))
        assertEquals(FileNav.Route.PAGE, FileNav.route("https://mycima.fly/"))
    }

    @Test
    fun signingInIsNeverFetchedOnTheSide() {
        assertFalse(FileNav.mayProbe("https://accounts.google.com/v3/signin/identifier?continue=x", "www.youtube.com"))
        assertFalse(FileNav.mayProbe("https://accounts.youtube.com/accounts/SetSID?ssdc=1&sidt=abc", "accounts.google.com"))
        assertFalse(FileNav.mayProbe("https://www.youtube.com/signin?action_handle_signin=true", "accounts.google.com"))
        assertFalse(FileNav.mayProbe("https://accounts.google.com.eg/CheckCookie", "www.google.com.eg"))
        // A link to another host that is not Google is still looked at first.
        assertTrue(FileNav.mayProbe("https://objects.githubusercontent.com/asset/123", "github.com"))
    }
}
