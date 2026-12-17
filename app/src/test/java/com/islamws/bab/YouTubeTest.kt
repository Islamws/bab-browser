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
}
