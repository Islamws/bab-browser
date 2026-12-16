package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PiecesTest {

    @Test
    fun aPieceAsksForTheRestFromWhereItStopped() {
        val piece = Piece(0, 1_000, 9_000_000, 3_000_000)
        assertEquals(3_001_000, piece.from)
        assertEquals(9_000_000 - 1_000 + 1, piece.length)
        assertTrue(!piece.finished)
    }

    @Test
    fun aFinishedPieceSaysSo() {
        assertTrue(Piece(0, 0, 99, 100).finished)
        assertTrue(!Piece(0, 0, 99, 99).finished)
    }

    @Test
    fun cuttingKeepsEveryByteExactlyOnce() {
        val piece = Piece(0, 0, 9_999_999, 2_000_000)
        val cut = Pieces.split(piece, 7)!!
        val head = cut.first
        val tail = cut.second
        assertEquals(piece.start, head.start)
        assertEquals(head.end + 1, tail.start)
        assertEquals(piece.end, tail.end)
        assertEquals(piece.done, head.done)
        assertEquals(0, tail.done)
        assertEquals(7, tail.idx)
        assertEquals(piece.idx, head.idx)
        assertEquals(piece.length, head.length + tail.length)
    }

    @Test
    fun theHeadKeepsTheBytesAlreadyWritten() {
        val piece = Piece(3, 1_000, 9_000_000, 4_500_000)
        val cut = Pieces.split(piece, 9)!!
        assertEquals(4_501_000, cut.first.from)
        assertEquals(6_750_501, cut.second.start)
        assertTrue(cut.first.length > Pieces.MIN_PIECE)
    }

    @Test
    fun aPieceAtTheFloorIsNotCut() {
        assertNull(Pieces.split(Piece(0, 0, Pieces.MIN_PIECE - 1, 0), 1))
        assertNull(Pieces.split(Piece(0, 0, Pieces.MIN_PIECE, 0), 1))
    }

    @Test
    fun aPieceThatCanBeCutInTwoRealHalvesIsCut() {
        val cut = Pieces.split(Piece(0, 0, Pieces.MIN_PIECE * 2 - 1, 0), 1)
        assertTrue(cut != null)
        assertEquals(Pieces.MIN_PIECE * 2, cut!!.first.length + cut.second.length)
        assertTrue(cut.first.length >= Pieces.MIN_PIECE)
        assertTrue(cut.second.length >= Pieces.MIN_PIECE)
    }

    @Test
    fun aTinyRemainderIsNotCut() {
        val nearlyDone = Piece(0, 0, 20_000_000, 20_000_000 - 1_000)
        assertNull(Pieces.split(nearlyDone, 1))
    }

    @Test
    fun aLargePieceIsCutInHalf() {
        val piece = Piece(0, 0, 8_000_000, 0)
        val cut = Pieces.split(piece, 1)!!
        assertEquals(4_000_001, cut.first.length)
        assertEquals(4_000_000, cut.second.length)
        assertEquals(piece.length, cut.first.length + cut.second.length)
    }

    @Test
    fun theRestOfAFileIsHandedOutInSlices() {
        val whole = Piece(0, 0, 100_000_000, 1_048_576)
        val cut = Pieces.cutRest(whole, 4, 10)!!
        val head = cut.first
        assertEquals(1_048_576, head.length)
        assertTrue(head.finished)
        assertEquals(4, cut.second.size)
        var expected = head.end + 1
        cut.second.forEach { piece ->
            assertEquals(expected, piece.start)
            expected = piece.end + 1
        }
        assertEquals(whole.end, cut.second.last().end)
        assertEquals(whole.length, head.length + cut.second.sumOf { it.length })
        assertEquals(10, cut.second.first().idx)
    }

    @Test
    fun aSmallFileKeepsOneConnection() {
        val whole = Piece(0, 0, 3_000_000, 1_048_576)
        assertNull(Pieces.cutRest(whole, 16, 1))
    }

    @Test
    fun nothingReadYetStillCutsCleanly() {
        val whole = Piece(0, 0, 50_000_000, 0)
        val cut = Pieces.cutRest(whole, 2, 1)!!
        assertEquals(0, cut.first.length)
        assertEquals(0, cut.first.start)
        assertEquals(0, cut.second.first().start)
    }

    @Test
    fun cuttingIsBounded() {
        assertTrue(Pieces.MAX_SPLITS in 1..64)
        assertTrue(Pieces.SPLIT_AFTER < Pieces.GIVE_UP_AFTER)
        assertTrue(Pieces.SILENCE_MS >= 60_000L)
    }
}
