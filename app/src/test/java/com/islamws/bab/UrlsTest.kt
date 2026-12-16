package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlsTest {

    @Test
    fun plainHostBecomesHttps() {
        assertEquals("https://example.com", Urls.normalize("example.com", Prefs.ENGINE_GOOGLE))
        assertEquals("https://news.example.co.uk", Urls.normalize("news.example.co.uk", Prefs.ENGINE_GOOGLE))
    }

    @Test
    fun fullAddressIsKept() {
        val url = "https://example.com/a/b?c=d"
        assertEquals(url, Urls.normalize(url, Prefs.ENGINE_GOOGLE))
    }

    @Test
    fun wordsBecomeASearch() {
        val url = Urls.normalize("weather in cairo", Prefs.ENGINE_GOOGLE)
        assertTrue(url.startsWith("https://www.google.com/search?q="))
        assertTrue(url.contains("weather"))
    }

    @Test
    fun duckDuckGoAndBingAreUsedWhenChosen() {
        assertTrue(Urls.normalize("hello world", Prefs.ENGINE_DUCK).startsWith("https://duckduckgo.com/?q="))
        assertTrue(Urls.normalize("hello world", Prefs.ENGINE_BING).startsWith("https://www.bing.com/search?q="))
    }

    @Test
    fun aSingleWordIsNotAnAddress() {
        assertFalse(Urls.looksLikeUrl("hello"))
        assertFalse(Urls.looksLikeUrl("what is bab"))
    }

    @Test
    fun ipAddressIsAnAddress() {
        assertTrue(Urls.looksLikeUrl("192.168.1.1"))
        assertEquals("https://192.168.1.1", Urls.normalize("192.168.1.1", Prefs.ENGINE_GOOGLE))
    }

    @Test
    fun hostStripsWwwAndKeepsNothingElse() {
        assertEquals("example.com", Urls.host("https://www.example.com/a/b"))
        assertEquals("example.com", Urls.host("https://example.com"))
        assertEquals("", Urls.host("about:blank"))
        assertEquals("", Urls.host(null))
    }

    @Test
    fun prettyKeepsHostAndPath() {
        assertEquals("example.com/a/b", Urls.pretty("https://www.example.com/a/b/"))
        assertEquals("example.com", Urls.pretty("https://example.com/"))
    }

    @Test
    fun fileNameComesFromTheHeaderFirst() {
        val name = Urls.fileNameFrom(
            "https://example.com/get?id=7",
            "attachment; filename=\"holiday photo.jpg\"",
            "image/jpeg"
        )
        assertEquals("holiday photo.jpg", name)
    }

    @Test
    fun encodedFileNameIsDecoded() {
        val name = Urls.fileNameFrom(
            "https://example.com/get?id=7",
            "attachment; filename*=UTF-8''my%20file.pdf",
            "application/pdf"
        )
        assertEquals("my file.pdf", name)
    }

    @Test
    fun fileNameFallsBackToThePath() {
        assertEquals(
            "clip.mp4",
            Urls.fileNameFrom("https://cdn.example.com/media/clip.mp4?token=1", null, "video/mp4")
        )
    }

    @Test
    fun fileNameFallsBackToHostAndType() {
        assertEquals(
            "example.com-download.pdf",
            Urls.fileNameFrom("https://example.com/download/7", null, "application/pdf")
        )
        assertEquals(
            "example.com-download.bin",
            Urls.fileNameFrom("https://example.com/download/7", null, null)
        )
    }

    @Test
    fun pathWithoutExtensionGetsOne() {
        assertEquals(
            "video.mp4",
            Urls.fileNameFrom("https://example.com/video", null, "video/mp4")
        )
    }

    @Test
    fun dangerousCharactersAreReplaced() {
        val name = Urls.fileNameFrom("https://example.com/a", "attachment; filename=\"a/b:c?.txt\"", "text/plain")
        assertEquals("a_b_c_.txt", name)
    }

    @Test
    fun playlistsAreRecognised() {
        assertTrue(Urls.isPlaylist(null, "https://example.com/live/index.m3u8"))
        assertTrue(Urls.isPlaylist("application/x-mpegURL", "https://example.com/live"))
        assertTrue(Urls.isPlaylist(null, "https://example.com/manifest.mpd"))
        assertFalse(Urls.isPlaylist("video/mp4", "https://example.com/clip.mp4"))
    }

    @Test
    fun extensionsFollowTheType() {
        assertEquals(".mp4", Urls.extensionFor("video/mp4"))
        assertEquals(".m3u8", Urls.extensionFor("application/x-mpegURL"))
        assertNull(Urls.extensionFor(null))
    }

    @Test
    fun anEncodedArabicNameIsDecodedForDisplayAndForDisk() {
        val encoded = "%D9%85%D8%B4%D8%A7%D9%87%D8%AF%D8%A9-%D9%85%D8%B3%D9%84%D8%B3%D9%84.mp4"
        val expected = "مشاهدة-مسلسل.mp4"
        assertEquals(expected, Urls.readableName(encoded))
        assertEquals(expected, Urls.fileNameFrom("https://cdn.example.com/a/" + encoded + "?x=1", null, "video/mp4"))
    }

    @Test
    fun aPlainNameIsLeftAlone() {
        assertEquals("file.zip", Urls.readableName("file.zip"))
        assertEquals("", Urls.readableName(null))
    }

    @Test
    fun aSlugReadsLikeATitleOnScreen() {
        val slug = "%D9%85%D8%B4%D8%A7%D9%87%D8%AF%D8%A9-%D9%85%D8%B3%D9%84%D8%B3%D9%84-%D8%B9%D8%A7%D9%84%D9%85-%D8%A7%D9%81%D8%AA%D8%B1%D8%A7%D8%B6%D9%89-%D8%A7%D9%84%D8%AD%D9%84%D9%82%D8%A9-15-%D9%85%D8%AA%D8%B1%D8%AC%D9%85%D8%A9-mycima.cx.mp4"
        val shown = Urls.displayName(slug, "mycima.cx")
        assertEquals("مشاهدة مسلسل عالم افتراضى الحلقة 15 مترجمة.mp4", shown)
    }

    @Test
    fun aCleanNameIsLeftAsItIs() {
        assertEquals("file.zip", Urls.displayName("file.zip", "example.com"))
        assertEquals("Episode 15.mp4", Urls.displayName("Episode-15.mp4", "example.com"))
    }

    @Test
    fun theSiteNameIsDroppedEvenWhenItIsGluedTogether() {
        val shown = Urls.displayName("episode-15-myciimacx.mp4", "myciima.cx")
        assertTrue(shown, !shown.contains("myciima"))
        assertTrue(shown, shown.contains("episode 15"))
    }
}
