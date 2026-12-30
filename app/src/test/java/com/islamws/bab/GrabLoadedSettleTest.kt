package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrabLoadedSettleTest {

    @Test
    fun grabMediaAlsoReadsWhatThePageFetched() {
        val js = MediaGrabber.COLLECT_JS
        assertTrue(js.contains("performance.getEntriesByType('resource')"))
        // Stream pieces stay out of the list.
        assertTrue(js.contains("ts|m4s"))
    }

    @Test
    fun aFetchedSongOrVideoIsOfferedButAScriptIsNot() {
        val items = MediaGrabber.fromRaw(
            listOf(
                MediaGrabber.Raw("https://cdn.x.org/track.mp3?sig=1", ""),
                MediaGrabber.Raw("https://cdn.x.org/live/master.m3u8", ""),
                MediaGrabber.Raw("https://cdn.x.org/app.js", ""),
                MediaGrabber.Raw("https://cdn.x.org/api/feed.json", "")
            ),
            "https://x.org/page"
        )
        assertEquals(listOf(MediaGrabber.Kind.AUDIO, MediaGrabber.Kind.STREAM), items.map { it.kind })
    }

    @Test
    fun aBusyReadingIsReadBack() {
        assertEquals(PageTools.Busy(42, 3, true), PageTools.parseBusy("\"42,3,1\""))
        assertEquals(PageTools.Busy(5, 0, false), PageTools.parseBusy("5,0,0"))
        assertNull(PageTools.parseBusy("null"))
        assertNull(PageTools.parseBusy(null))
    }

    @Test
    fun quietMeansLoadedNothingComingAndNothingNew() {
        val a = PageTools.Busy(40, 0, true)
        assertTrue(PageTools.quiet(a, PageTools.Busy(40, 0, true)))
        assertFalse(PageTools.quiet(null, a))
        assertFalse(PageTools.quiet(a, PageTools.Busy(41, 0, true)))
        assertFalse(PageTools.quiet(a, PageTools.Busy(40, 2, true)))
        assertFalse(PageTools.quiet(a, PageTools.Busy(40, 0, false)))
    }
}
