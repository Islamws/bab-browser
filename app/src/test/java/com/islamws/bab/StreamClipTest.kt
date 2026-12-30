package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamClipTest {

    private val playlist = """#EXTM3U
#EXT-X-TARGETDURATION:10
#EXT-X-MAP:URI="init.mp4"
#EXTINF:10.0,
a.m4s
#EXTINF:10.0,
b.m4s
#EXTINF:10.0,
c.m4s
#EXTINF:6.5,
d.m4s
#EXT-X-ENDLIST"""

    @Test
    fun partsKnowHowLongTheyPlay() {
        val parts = StreamPlaylist.parts(playlist)
        assertEquals(36.5, StreamClip.length(parts), 0.001)
        assertTrue(parts.first().init)
    }

    @Test
    fun onlyThePartsCoveringTheTimeAreKeptWithTheSetupFirst() {
        val parts = StreamPlaylist.parts(playlist)
        assertEquals(listOf("init.mp4", "b.m4s", "c.m4s"), StreamClip.pick(parts, StreamClip.Span(12.0, 25.0)).map { it.uri })
        assertEquals(listOf("init.mp4", "a.m4s"), StreamClip.pick(parts, StreamClip.Span(0.0, 10.0)).map { it.uri })
        assertEquals(listOf("init.mp4", "d.m4s"), StreamClip.pick(parts, StreamClip.Span(31.0, 999.0)).map { it.uri })
        assertEquals(listOf("init.mp4"), StreamClip.pick(parts, StreamClip.Span(50.0, 60.0)).map { it.uri })
    }

    @Test
    fun timesAreReadTheWayHeTypesThem() {
        assertEquals(90.0, StreamClip.seconds("1:30")!!, 0.0)
        assertEquals(3750.0, StreamClip.seconds("1:02:30")!!, 0.0)
        assertEquals(45.0, StreamClip.seconds("45")!!, 0.0)
        assertNull(StreamClip.seconds("1:75"))
        assertNull(StreamClip.seconds("x"))
        assertEquals(StreamClip.Span(90.0, 240.0), StreamClip.span("1:30 - 4:00"))
        assertEquals(StreamClip.Span(90.0, 240.0), StreamClip.span("1:30 to 4:00"))
        assertEquals(StreamClip.Span(90.0, 240.0), StreamClip.span("1:30 إلى 4:00"))
        assertNull(StreamClip.span("4:00 - 1:30"))
        assertNull(StreamClip.span("1:30"))
        assertEquals("1:02:30", StreamClip.format(3750.0))
        assertEquals("0:05", StreamClip.format(5.0))
    }
}
