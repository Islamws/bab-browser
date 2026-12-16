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

    @Test
    fun anEndingTheServerPutInFrontGoesToTheBack() {
        val arabic = "مشاهدة مسلسل عالم افتراضي الحلقة 7"
        val name = Urls.diskName("mp4." + arabic, "https://ednlink.cdn.space/x/stream", "video/mp4")
        assertEquals(arabic + ".mp4", name)
        assertFalse("the ending must not stay in front", name.startsWith("mp4."))
        assertEquals("فلم.rar", Urls.endingToTheBack("rar.فلم"))
        assertEquals("اسم.mp4", Urls.endingToTheBack("اسم.mp4"))
        assertEquals("report.pdf", Urls.endingToTheBack("report.pdf"))
    }

    @Test
    fun directionMarksAndControlCharactersAreDroppedFromNames() {
        val withMarks = "\u200Fمشاهدة مسلسل\u200E عالم\u0000"
        val name = Urls.diskName(withMarks, "https://host.example/f", "video/mp4")
        assertFalse("a direction mark shows as a box on the phone", name.contains('\u200F'))
        assertFalse(name.contains('\u200E'))
        assertFalse(name.contains('\u0000'))
        assertTrue(name.contains("مشاهدة"))
        assertTrue(name.endsWith(".mp4"))
    }

    @Test
    fun theRepairOnlyAppendsAnEndingAndKeepsTheCharacters() {
        val arabic = "مشاهدة مسلسل عالم افتراضي"
        // With nothing to go on it still only appends, and the name is untouched.
        assertEquals(arabic + ".bin", Urls.withEnding(arabic, null, "https://host.example/x"))
        assertEquals(arabic + ".mp4", Urls.withEnding(arabic, "video/mp4", "https://host.example/x"))
        assertEquals("ملف.mp4", Urls.withEnding("ملف.mp4", "video/mp4", "https://host.example/x"))
        // A name that already carries an ending is returned untouched.
        assertEquals("Already Named.MKV", Urls.withEnding("Already Named.MKV", "video/mp4", "https://h.example/a"))
        // A name that already ends with an ending from the address is not doubled.
        assertEquals("film.mp4", Urls.withEnding("film", null, "https://h.example/film.mp4"))
    }

    @Test
    fun aNameEncodedTwiceIsDecodedAllTheWay() {
        val arabic = "مشاهدة مسلسل"
        val once = java.net.URLEncoder.encode(arabic, "UTF-8")
        val twice = java.net.URLEncoder.encode(once, "UTF-8")
        assertEquals(arabic, Urls.readableName(twice))
        assertEquals(arabic, Urls.readableName(once))
        assertEquals(arabic, Urls.readableName(arabic))
        // A plain percent that is not an escape is left alone.
        assertEquals("100% done", Urls.readableName("100% done"))
    }

    @Test
    fun onlySoundAnMp4CanCarryIsJoined() {
        assertTrue(Muxer.canCarrySound("audio/mp4a-latm"))
        assertTrue(Muxer.canCarrySound("audio/mpeg"))
        assertTrue(Muxer.canCarrySound("audio/opus"))
        assertFalse("an ac3 track in an mp4 is what plays as an audio error", Muxer.canCarrySound("audio/ac3"))
        assertFalse(Muxer.canCarrySound("audio/eac3"))
        assertFalse(Muxer.canCarrySound(""))
        assertFalse(Muxer.canCarrySound(null))
    }

    @Test
    fun squareBracketsInAPathAreEncodedForTheRequestAndKeptInTheName() {
        val raw = "https://cdn.example/v/03/00009/[SHOOF.VIP]_Mehmed_Sultan%C4%B1_95._B%C3%B6l%C3%BCm.mp4"
        val encoded = Urls.encodedRequest(raw)
        assertEquals(
            "https://cdn.example/v/03/00009/%5BSHOOF.VIP%5D_Mehmed_Sultan%C4%B1_95._B%C3%B6l%C3%BCm.mp4",
            encoded
        )
        // An address that is already clean is not touched.
        assertEquals(
            "https://cdn.example/a/b.mp4?x=1&y=2",
            Urls.encodedRequest("https://cdn.example/a/b.mp4?x=1&y=2")
        )
        // And the name he reads keeps the brackets.
        assertTrue(Urls.diskName(null, raw, "video/mp4").contains("[SHOOF.VIP]"))
    }
}

class StreamEndingTest {

    @org.junit.Test
    fun aStreamIsSavedAsAVideo() {
        org.junit.Assert.assertEquals("index.ts", Urls.withEnding("index.m3u8", "ts"))
        org.junit.Assert.assertEquals("index.mp4", Urls.withEnding("index.m3u8", "mp4"))
        org.junit.Assert.assertEquals("episode 95.mp4", Urls.withEnding("episode 95.m3u8", ".mp4"))
    }

    @org.junit.Test
    fun aNameWithoutAnEndingGetsOne() {
        org.junit.Assert.assertEquals("stream.ts", Urls.withEnding("stream", "ts"))
    }

    @org.junit.Test
    fun dotsInsideTheNameAreKept() {
        org.junit.Assert.assertEquals("Bab 1.0.65.ts", Urls.withEnding("Bab 1.0.65.m3u8", "ts"))
    }
}

class NamesStillEncodedTest {

    @org.junit.Test
    fun arabicNameArrivesReadable() {
        org.junit.Assert.assertEquals(
            "ترجمة فيلم",
            Urls.readableName("%D8%AA%D8%B1%D8%AC%D9%85%D8%A9%20%D9%81%D9%8A%D9%84%D9%85")
        )
    }

    @org.junit.Test
    fun aNameThatLostItsFirstEscapeIsStillDecoded() {
        org.junit.Assert.assertEquals("ترج", Urls.readableName("D8%AA%D8%B1%D8%AC"))
    }

    @org.junit.Test
    fun aNameEncodedTwiceIsDecodedAllTheWay() {
        org.junit.Assert.assertEquals("ترج", Urls.readableName("%25D8%25AA%25D8%25B1%25D8%25AC"))
    }

    @org.junit.Test
    fun aSpaceEscapeBecomesASpace() {
        org.junit.Assert.assertEquals("report final.pdf", Urls.readableName("report%20final.pdf"))
    }

    @org.junit.Test
    fun aRealPercentIsLeftAlone() {
        org.junit.Assert.assertEquals("50%off.txt", Urls.readableName("50%off.txt"))
    }

    @org.junit.Test
    fun plainNamesAreUntouched() {
        org.junit.Assert.assertEquals("Bab 1.0.59.zip", Urls.readableName("Bab 1.0.59.zip"))
    }
}
