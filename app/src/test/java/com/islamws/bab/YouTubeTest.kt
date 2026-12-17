package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What Bab reads off a YouTube address, and what it names the sound.
 *
 * The point of these is that a link he pastes is recognised as a video - or
 * left alone as a page - without a device, and that the file it lands as is a
 * name a phone can hold.
 */
class YouTubeTest {

    @Test
    fun aWatchAddressCarriesItsVideo() {
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://youtube.com/watch?v=dQw4w9WgXcQ&list=PL123"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://m.youtube.com/watch?app=desktop&v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun aShortAddressCarriesItsVideo() {
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://youtu.be/dQw4w9WgXcQ?si=abc123"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("youtu.be/dQw4w9WgXcQ"))
    }

    @Test
    fun aShortOrEmbeddedOrLiveAddressCarriesItsVideo() {
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://www.youtube.com/live/dQw4w9WgXcQ"))
    }

    @Test
    fun aListOrAChannelIsNotAVideo() {
        assertNull(YouTube.videoId("https://www.youtube.com/playlist?list=PL1234567890"))
        assertNull(YouTube.videoId("https://www.youtube.com/@somechannel"))
        assertNull(YouTube.videoId("https://www.youtube.com/"))
        assertNull(YouTube.videoId("https://www.youtube.com/watch?v=short"))
        assertNull(YouTube.videoId("https://www.youtube.com/watch"))
    }

    @Test
    fun anotherSiteIsNotAVideo() {
        assertNull(YouTube.videoId("https://vimeo.com/123456789"))
        assertNull(YouTube.videoId("https://notyoutube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YouTube.videoId(""))
        assertFalse(YouTube.isVideo("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTube.isVideo("https://youtu.be/dQw4w9WgXcQ"))
    }

    @Test
    fun theFileIsNamedAfterTheVideo() {
        assertEquals("Never Gonna Give You Up.m4a", YouTube.fileName("Never Gonna Give You Up", "dQw4w9WgXcQ"))
        assertEquals("A B C.m4a", YouTube.fileName("A/B\\C", "dQw4w9WgXcQ"))
        assertEquals("what now.m4a", YouTube.fileName("  what   now  ", "dQw4w9WgXcQ"))
        assertEquals("dots.m4a", YouTube.fileName("dots...", "dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ.m4a", YouTube.fileName("", "dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ.m4a", YouTube.fileName(null, "dQw4w9WgXcQ"))
    }

    @Test
    fun aVeryLongTitleIsCutToSomethingAPhoneCanHold() {
        val name = YouTube.fileName("x".repeat(300), "dQw4w9WgXcQ")
        assertEquals(80 + ".m4a".length, name.length)
        assertTrue(name.endsWith(".m4a"))
    }

    @Test
    fun whatTheSoundIsReadsAsOneLine() {
        val sound = YouTube.Sound("https://x/y", "audio/mp4; codecs=\"mp4a.40.2\"", 309288, "t", "a", 213)
        assertEquals("m4a · 302 KB · 3:33", YouTube.detail(sound))
        assertEquals("m4a", YouTube.detail(YouTube.Sound("u", "audio/mp4", 0, "", "", 0)))
        assertEquals("0:00", YouTube.clock(0))
        assertEquals("1:02:03", YouTube.clock(3723))
    }

    @Test
    fun aRefusalSaysWhatThePlayersSaid() {
        val refused = YouTubeWeb.Look(
            null, "players", "This video is not available",
            "Matensaneesh - YouTube",
            listOf(
                YouTubeWeb.Attempt("ANDROID_TESTSUITE", "UNPLAYABLE", "This video is not available"),
                YouTubeWeb.Attempt("TVHTML5", "LOGIN_REQUIRED", "Sign in to confirm you're not a bot")
            )
        )
        val said = YouTubeAsk.why(refused)
        assertTrue(said, said.startsWith("YouTube says this video is not available"))
        assertTrue(said, said.contains("2 players tried"))
    }

    @Test
    fun aRobotCheckReadsAsOne() {
        val look = YouTubeWeb.Look(
            null, "players", "Sign in to confirm you're not a bot", "",
            listOf(YouTubeWeb.Attempt("TVHTML5", "LOGIN_REQUIRED", "Sign in to confirm you're not a bot"))
        )
        assertEquals("YouTube asked Bab to prove it is not a robot (1 player tried)", YouTubeAsk.why(look))
    }

    @Test
    fun aPageThatNeverLoadedSaysSoRatherThanBlamingTheVideo() {
        val look = YouTubeWeb.Look(null, "page", "the page would not load", "")
        assertEquals("The YouTube page did not load, so the video could not be read", YouTubeAsk.why(look))
    }

    @Test
    fun theRecordKeepsEveryPlayersAnswer() {
        val look = YouTubeWeb.Look(
            YouTube.Sound("https://x/y", "audio/mp4", 309288, "Matensaneesh", "Bahaa Sultan", 259),
            "done", null, "Matensaneesh - YouTube",
            listOf(YouTubeWeb.Attempt("ANDROID_TESTSUITE", "UNPLAYABLE", "This video is not available"),
                YouTubeWeb.Attempt("TVHTML5", "OK", "a sound with an address"))
        )
        val record = YouTube.record("tLLh5y7yUek", look)
        assertTrue(record, record.contains("video: tLLh5y7yUek"))
        assertTrue(record, record.contains("player ANDROID_TESTSUITE: UNPLAYABLE - This video is not available"))
        assertTrue(record, record.contains("player TVHTML5: OK - a sound with an address"))
        assertTrue(record, record.contains("sound: audio/mp4, 309288 bytes"))
        assertEquals("Last YouTube video read: the sound was found", YouTube.summary(record))
    }

    @Test
    fun theSettingsRowShowsTheFirstThingAPlayerSaid() {
        val record = YouTube.record(
            "tLLh5y7yUek",
            YouTubeWeb.Look(null, "players", "This video is not available", "",
                listOf(YouTubeWeb.Attempt("ANDROID_TESTSUITE", "UNPLAYABLE", "This video is not available")))
        )
        assertEquals(
            "Last YouTube video read: ANDROID_TESTSUITE: UNPLAYABLE - This video is not available",
            YouTube.summary(record)
        )
        assertNull(YouTube.summary(null))
        assertNull(YouTube.summary("  "))
    }
}
