package com.islamws.bab

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * A stream encrypted the plain way, made here out of known bytes with a known
 * key and a known IV, then opened by the same code the service uses. What comes
 * back is compared with what went in, so the day the two stop matching is the
 * day this fails rather than the day he opens a file that will not play.
 */
class EncryptedStreamTest {

    private val key1 = ByteArray(16) { (it + 1).toByte() }
    private val key2 = ByteArray(16) { (it + 101).toByte() }

    private fun plain(size: Int, seed: Int) = ByteArray(size) { ((it * 7 + seed) and 0xFF).toByte() }

    private fun sealed(clear: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(clear)
    }

    /** What the service does with one part: the key over it, its IV, then the bytes. */
    private fun opened(part: StreamPlaylist.Part, body: ByteArray, keys: Map<String, ByteArray>): ByteArray? {
        val key = part.key ?: return body
        val secret = keys[key.uri] ?: return null
        return HlsAes.decrypt(body, secret, key.iv ?: HlsAes.ivFor(part.sequence))
    }

    @Test
    fun anIvThePlaylistGivesIsTheOneUsed() {
        val clear = plain(1000, 3)
        val iv = HlsAes.ivFrom("0x000102030405060708090A0B0C0D0E0F")!!
        val playlist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.bin",IV=0x000102030405060708090A0B0C0D0E0F
            #EXTINF:4.0,
            part1.ts
        """.trimIndent()

        val part = StreamPlaylist.parts(playlist).single()
        assertEquals("keys/k1.bin", part.key?.uri)
        assertArrayEquals(iv, part.key?.iv)

        val joined = opened(part, sealed(clear, key1, iv), mapOf("keys/k1.bin" to key1))
        assertArrayEquals(clear, joined)
    }

    @Test
    fun withNoIvOfItsOwnAPartIsOpenedWithItsNumber() {
        val first = plain(700, 11)
        val second = plain(512, 29)
        val playlist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-MEDIA-SEQUENCE:7
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.bin"
            #EXTINF:4.0,
            part7.ts
            #EXTINF:4.0,
            part8.ts
        """.trimIndent()

        val parts = StreamPlaylist.parts(playlist)
        assertEquals(2, parts.size)
        assertEquals(7L, parts[0].sequence)
        assertEquals(8L, parts[1].sequence)
        assertNull(parts[0].key?.iv)

        // The specification's own rule: the part's number, big-endian, is its IV.
        val keys = mapOf("keys/k1.bin" to key1)
        val joined = opened(parts[0], sealed(first, key1, HlsAes.ivFor(7)), keys)!! +
            opened(parts[1], sealed(second, key1, HlsAes.ivFor(8)), keys)!!
        assertArrayEquals(first + second, joined)

        // A part opened with the neighbouring part's IV is not the same bytes,
        // which is what makes the number the thing that matters.
        val wrongIv = HlsAes.decrypt(sealed(second, key1, HlsAes.ivFor(8)), key1, HlsAes.ivFor(9))
        assertFalse(second.contentEquals(wrongIv ?: ByteArray(0)))
    }

    @Test
    fun aPlaylistThatChangesKeyUsesEachKeyOnItsOwnParts() {
        val clear = listOf(plain(300, 1), plain(400, 2), plain(500, 3), plain(600, 4))
        val playlist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXT-X-MEDIA-SEQUENCE:0
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.bin"
            #EXTINF:4.0,
            a.ts
            #EXTINF:4.0,
            b.ts
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k2.bin"
            #EXTINF:4.0,
            c.ts
            #EXTINF:4.0,
            d.ts
        """.trimIndent()

        val parts = StreamPlaylist.parts(playlist)
        assertEquals(4, parts.size)
        assertEquals("keys/k1.bin", parts[0].key?.uri)
        assertEquals("keys/k1.bin", parts[1].key?.uri)
        assertEquals("keys/k2.bin", parts[2].key?.uri)
        assertEquals("keys/k2.bin", parts[3].key?.uri)
        assertEquals(listOf(0L, 1L, 2L, 3L), parts.map { it.sequence })

        val keys = mapOf("keys/k1.bin" to key1, "keys/k2.bin" to key2)
        val bodies = listOf(
            sealed(clear[0], key1, HlsAes.ivFor(0)),
            sealed(clear[1], key1, HlsAes.ivFor(1)),
            sealed(clear[2], key2, HlsAes.ivFor(2)),
            sealed(clear[3], key2, HlsAes.ivFor(3))
        )
        val joined = parts.indices.fold(ByteArray(0)) { whole, index ->
            whole + opened(parts[index], bodies[index], keys)!!
        }
        assertArrayEquals(clear[0] + clear[1] + clear[2] + clear[3], joined)

        // The first key does not open the part that belongs to the second.
        val wrong = HlsAes.decrypt(bodies[2], key1, HlsAes.ivFor(2))
        assertFalse(wrong != null && clear[2].contentEquals(wrong))
    }

    @Test
    fun aKeyThatDoesNotFitLeavesThePartClosed() {
        val clear = plain(320, 5)
        val iv = HlsAes.ivFor(0)
        val body = sealed(clear, key1, iv)
        val wrong = HlsAes.decrypt(body, key2, iv)
        assertFalse(wrong != null && clear.contentEquals(wrong))
        assertNull(HlsAes.decrypt(body, ByteArray(15), iv))
        assertNull(HlsAes.decrypt(body, key1, ByteArray(8)))
        assertNull(HlsAes.decrypt(ByteArray(0), key1, iv))
    }

    @Test
    fun theInitSectionIsOpenedWithTheKeyOverIt() {
        val clear = initSection()
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.bin"
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            part1.m4s
        """.trimIndent()

        val parts = StreamPlaylist.parts(playlist)
        assertEquals(2, parts.size)
        assertEquals("init.mp4", parts[0].uri)
        assertEquals("keys/k1.bin", parts[0].key?.uri)
        assertEquals("part1.m4s", parts[1].uri)

        assertTrue(parts[0].init)
        assertFalse(parts[1].init)
        val joined = HlsAes.initBytes(sealed(clear, key1, HlsAes.ivFor(0)), key1, HlsAes.ivFor(0))
        assertArrayEquals(clear, joined)
    }

    /** An init section that starts like one: a box size, then ftyp. */
    private fun initSection(): ByteArray =
        byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray() + ByteArray(8) { it.toByte() }

    @Test
    fun anInitSectionLeftClearUnderAKeyIsKeptAsItCame() {
        val clear = initSection()
        assertArrayEquals(clear, HlsAes.initBytes(clear, key1, HlsAes.ivFor(0)))
        // and a key that opens something which is not an init box changes nothing:
        // the bytes that came off the wire are the bytes that are written
        val notAnInit = plain(48, 13)
        val wire = sealed(notAnInit, key1, HlsAes.ivFor(0))
        assertArrayEquals(wire, HlsAes.initBytes(wire, key1, HlsAes.ivFor(0)))
    }

    @Test
    fun anEncryptedInitSectionIsOpened() {
        val clear = initSection()
        val opened = HlsAes.initBytes(sealed(clear, key1, HlsAes.ivFor(3)), key1, HlsAes.ivFor(3))
        assertArrayEquals(clear, opened)
        assertTrue(HlsAes.looksLikeInit(opened))
    }

    @Test
    fun aKeyThatTurnsEncryptionOffLeavesThePartsPlain() {
        val playlist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="keys/k1.bin"
            #EXTINF:4.0,
            a.ts
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:4.0,
            b.ts
        """.trimIndent()

        val parts = StreamPlaylist.parts(playlist)
        assertEquals("keys/k1.bin", parts[0].key?.uri)
        assertNull(parts[1].key)
        assertNull(StreamPlaylist.block(playlist))
    }

    @Test
    fun theIvFromASequenceIsSixteenBytesBigEndian() {
        assertArrayEquals(ByteArray(16), HlsAes.ivFor(0))
        assertArrayEquals(
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 7),
            HlsAes.ivFor(7)
        )
        // 65536 is 0x010000, which sits in the last four bytes, big-endian.
        assertArrayEquals(
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0),
            HlsAes.ivFor(65536)
        )
        assertNull(HlsAes.ivFrom("not hex"))
        assertNull(HlsAes.ivFrom(""))
        assertTrue(HlsAes.ivFrom("0A")!!.contentEquals(byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10)))
    }
}
