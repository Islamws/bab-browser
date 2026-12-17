package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamPlaylistTest {

    @org.junit.Test
    fun theInitSegmentOfAnFmp4StreamComesFirst() {
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            part1.m4s
            #EXTINF:4.0,
            part2.m4s
        """.trimIndent()
        val parts = StreamPlaylist.segments(playlist)
        org.junit.Assert.assertEquals("init.mp4", parts.first())
        org.junit.Assert.assertEquals(3, parts.size)
    }

    @org.junit.Test
    fun aTsStreamHasNoInitSegment() {
        val playlist = "#EXTM3U\n#EXTINF:4.0,\npart1.ts\n#EXTINF:4.0,\npart2.ts"
        val parts = StreamPlaylist.segments(playlist)
        org.junit.Assert.assertEquals(2, parts.size)
        org.junit.Assert.assertEquals("part1.ts", parts.first())
    }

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
    fun aPlainAesKeyIsOpenedAndNothingElseIs() {
        assertNull(StreamPlaylist.block("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\"\n"))
        assertNull(StreamPlaylist.block("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key\",KEYFORMAT=\"identity\"\n"))
        assertNull(StreamPlaylist.block("#EXTM3U\n#EXT-X-KEY:METHOD=NONE\n"))
        assertNull(StreamPlaylist.block("#EXTM3U\n#EXTINF:10,\na.ts\n"))
    }

    @Test
    fun aKeyOnlyTheSitesPlayerCanAskForIsNamedDrm() {
        // FairPlay, Widevine and PlayReady all keep the key behind their own player.
        val fairplay = "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://abc\"," +
            "KEYFORMAT=\"com.apple.streamingkeydelivery\",KEYFORMATVERSIONS=\"1\"\n#EXTINF:4,\na.ts\n"
        assertEquals(StreamPlaylist.Block.DRM, StreamPlaylist.block(fairplay))
        val widevine = "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"data:text/plain;base64,AAAA\"," +
            "KEYFORMAT=\"urn:uuid:edef8ba9-79ec-483f-9f5f-a1b3c4b5d6e7\"\n#EXTINF:4,\na.ts\n"
        assertEquals(StreamPlaylist.Block.DRM, StreamPlaylist.block(widevine))
        val session = "#EXTM3U\n#EXT-X-SESSION-KEY:METHOD=SAMPLE-AES,URI=\"skd://x\"," +
            "KEYFORMAT=\"com.apple.streamingkeydelivery\"\n#EXT-X-STREAM-INF:BANDWIDTH=800000\nv.m3u8\n"
        assertEquals(StreamPlaylist.Block.DRM, StreamPlaylist.block(session))
    }

    @Test
    fun anEncryptionBabDoesNotOpenIsSaidPlainlyAndNotCalledDrm() {
        val sample = "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"key\"\n#EXTINF:4,\na.ts\n"
        assertEquals(StreamPlaylist.Block.OTHER, StreamPlaylist.block(sample))
        val unknown = "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES-CTR,URI=\"key\"\n#EXTINF:4,\na.ts\n"
        assertEquals(StreamPlaylist.Block.OTHER, StreamPlaylist.block(unknown))
    }

    @Test
    fun aPartCarriesTheKeyAboveItAndItsOwnNumber() {
        val playlist = """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:41
            #EXT-X-KEY:METHOD=AES-128,URI="k1"
            #EXTINF:4,
            a.ts
            #EXTINF:4,
            b.ts
            #EXT-X-KEY:METHOD=AES-128,URI="k2",IV=0x0102
            #EXTINF:4,
            c.ts
        """.trimIndent()
        val parts = StreamPlaylist.parts(playlist)
        assertEquals(listOf("a.ts", "b.ts", "c.ts"), parts.map { it.uri })
        assertEquals(listOf(41L, 42L, 43L), parts.map { it.sequence })
        assertEquals("k1", parts[0].key?.uri)
        assertEquals("k1", parts[1].key?.uri)
        assertEquals("k2", parts[2].key?.uri)
        assertNull(parts[0].key?.iv)
        assertEquals(16, parts[2].key?.iv?.size)
        assertEquals(2, parts[2].key?.iv?.last()?.toInt())
    }

    @Test
    fun segmentAddressesAreRead() {
        val segments = StreamPlaylist.segments("#EXTM3U\n#EXTINF:10,\na.ts\n#EXTINF:9,\nb.ts\n")
        assertEquals(listOf("a.ts", "b.ts"), segments)
    }
}
