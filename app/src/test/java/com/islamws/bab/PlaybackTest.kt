package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTest {

    @Test
    fun aManifestIsPlayback() {
        assertTrue(Playback.isPlayback("https://cdn.example/x/master.m3u8", "xmlhttprequest"))
        assertTrue(Playback.isPlayback("https://cdn.example/x/stream.mpd", "xmlhttprequest"))
    }

    @Test
    fun aSegmentIsPlayback() {
        assertTrue(Playback.isPlayback("https://cdn.example/x/seg-12.ts", "xmlhttprequest"))
        assertTrue(Playback.isPlayback("https://cdn.example/x/seg-12.m4s", "xmlhttprequest"))
    }

    @Test
    fun aMediaFileIsPlayback() {
        assertTrue(Playback.isPlayback("https://cdn.example/movie.mp4", "media"))
        assertTrue(Playback.isPlayback("https://cdn.example/song.m4a", "media"))
    }

    @Test
    fun aScriptOrAnImageIsNot() {
        assertFalse(Playback.isPlayback("https://cdn.example/ads.js", "script"))
        assertFalse(Playback.isPlayback("https://cdn.example/pixel.png", "image"))
    }

    @Test
    fun aPopupIsRememberedWithWhoAskedForIt() {
        Playback.popup("https://ads.example/x", false)
        assertTrue(Playback.lastPopup()!!.contains("the page opened"))
        assertTrue(Playback.lastPopup()!!.contains("ads.example"))
        Playback.popup("https://site.example/page", true)
        assertTrue(Playback.lastPopup()!!.contains("his tap"))
    }

    @Test
    fun onlyRealComplaintsAreKept() {
        Playback.console("all good here")
        val before = Playback.lastPageError()
        Playback.console("Uncaught TypeError: player is not a function")
        assertTrue(Playback.lastPageError() != null)
        assertTrue(Playback.lastPageError()!!.contains("TypeError"))
        assertTrue(before == null || before != Playback.lastPageError())
    }

    @Test
    fun onlyPlaybackRequestsAreRemembered() {
        Playback.note("https://cdn.example/ads.js", "script", true)
        assertNull(Playback.last())
        Playback.note("https://cdn.example/movie.mp4", "media", false)
        assertTrue(Playback.last() != null)
        assertFalse(Playback.last()!!.blocked)
        assertTrue(Playback.line()!!.contains("cdn.example"))
        assertTrue(Playback.line()!!.contains("passed through"))
    }
}
