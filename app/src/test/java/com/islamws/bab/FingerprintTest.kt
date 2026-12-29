package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class FingerprintTest {

    @Test
    fun theFingerprintIsTheRealSha256() {
        // The well-known SHA-256 of "abc".
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Fingerprint.sha256(ByteArrayInputStream("abc".toByteArray()))
        )
    }

    @Test
    fun thePieceMapWeightsAndFillsEachPiece() {
        val segments = PieceMap.segments(
            listOf(
                Part(0, 0, 999, 1000),
                Part(1, 1000, 2999, 1000),
                Part(2, 3000, 3999, 0)
            ),
            total = 4000
        )
        assertEquals(3, segments.size)
        assertEquals(0.25f, segments[0].weight, 0.001f)
        assertEquals(1f, segments[0].fraction, 0.001f)
        assertEquals(0.5f, segments[1].weight, 0.001f)
        assertEquals(0.5f, segments[1].fraction, 0.001f)
        assertEquals(0f, segments[2].fraction, 0.001f)
        assertEquals(0, PieceMap.segments(emptyList(), 4000).size)
    }
}
