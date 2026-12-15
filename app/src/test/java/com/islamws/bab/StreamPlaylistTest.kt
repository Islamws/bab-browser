package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamPlaylistTest {

    private val master = """
        #EXTM3U
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",DEFAULT=YES,URI="sound/en.m3u8"
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Arabic",DEFAULT=NO,URI="sound/ar.m3u8"
        #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360,AUDIO="aud"
        video/360.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=3200000,RESOLUTION=1280x720,AUDIO="aud"
        video/720.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480
        video/480.m3u8
    """.trimIndent()

    @Test
    fun theBestPictureIsChosen() {
        val parsed = StreamPlaylist.parseMaster(master)
        val (variant, audio) = StreamPlaylist.choose(parsed)
        assertEquals("video/720.m3u8", variant?.uri)
        assertEquals(720, variant?.height)
        assertEquals("sound/en.m3u8", audio?.uri)
    }

    @Test
    fun theDefaultSoundIsTheOnePicked() {
        val parsed = StreamPlaylist.parseMaster(master)
        assertEquals("English", StreamPlaylist.choose(parsed).second?.name)
    }

    @Test
    fun aStreamWithoutSoundHasNoAudio() {
        val silent = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=1280x720
            video/720.m3u8
        """.trimIndent()
        assertNull(StreamPlaylist.choose(StreamPlaylist.parseMaster(silent)).second)
    }

    @Test
    fun thePlaylistIsToldApartFromASegmentList() {
        assertTrue(StreamPlaylist.isMaster(master))
        assertFalse(StreamPlaylist.isMaster("#EXTM3U\n#EXTINF:10,\nseg1.ts\n"))
    }

    @Test
    fun encryptionIsNoticed() {
        assertTrue(StreamPlaylist.isEncrypted("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n"))
        assertFalse(StreamPlaylist.isEncrypted("#EXTM3U\n#EXT-X-KEY:METHOD=NONE\n"))
    }

    @Test
    fun segmentAddressesAreRead() {
        val segments = StreamPlaylist.segments("#EXTM3U\n#EXTINF:10,\na.ts\n#EXTINF:9,\nb.ts\n")
        assertEquals(listOf("a.ts", "b.ts"), segments)
    }
}
