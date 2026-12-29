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

    @Test
    fun aFileGetsTheConnectionsItsSizeIsWorth() {
        // A small file on one connection: splitting it costs more than it saves.
        assertEquals(1, Pieces.connectionsFor(0, 300_000))
        assertEquals(1, Pieces.connectionsFor(0, 0))
        // Half a megabyte a piece, so a file is never cut into scraps.
        assertEquals(2, Pieces.connectionsFor(0, 1024L * 1024))
        assertEquals(4, Pieces.connectionsFor(0, 3_000_000))
        assertEquals(8, Pieces.connectionsFor(0, 6_000_000))
        // The ceiling is eight by itself; sixteen and thirty-two are his to pin.
        assertEquals(8, Pieces.connectionsFor(0, 20_000_000))
    }

    @Test
    fun hisOwnChoiceWins() {
        assertEquals(1, Pieces.connectionsFor(1, 20_000_000))
        assertEquals(6, Pieces.connectionsFor(6, 20_000_000))
        // Never more connections than there is work for, whatever he asked:
        // two megabytes is three pieces of half a megabyte each, not four.
        assertEquals(3, Pieces.connectionsFor(8, 2_000_000))
        assertEquals(32, Pieces.connectionsFor(64, 400_000_000))
    }

    @Test
    fun whatIsLeftDecidesHowManyPiecesItCanBe() {
        // A 2.7 MB file after its first megabyte: 1.7 MB left, so three pieces
        // of half a megabyte each - not the four the whole file was worth,
        // which is why it used to stay on one connection.
        assertEquals(3, Pieces.piecesFor(1_700_000, 4))
        assertEquals(1, Pieces.piecesFor(400_000, 4))
        assertEquals(2, Pieces.piecesFor(1_100_000, 8))
        assertEquals(8, Pieces.piecesFor(30_000_000, 8))
    }

    @Test
    fun aSmallFileProvesItselfInAQuarterOfItself() {
        // A 2.8 MB file: a whole megabyte would be a third of it, and the cut
        // would arrive with almost nothing left to cut. An eighth of it is
        // below one piece, so one piece is the floor.
        assertEquals(Pieces.MIN_PIECE, Pieces.firstSlice(2_800_000))
        assertEquals(Pieces.FIRST_SLICE, Pieces.firstSlice(30_000_000))
        assertEquals(Pieces.MIN_PIECE, Pieces.firstSlice(300_000))
    }

    @Test
    fun aQuietPatchIsNotADeadOneForAFewMinutes() {
        // A phone changes network and a tunnel eats a link. Two minutes was
        // killing transfers that were still receiving; ten is the floor now.
        assertTrue(Pieces.SILENCE_MS >= 10 * 60 * 1000L)
    }

    @Test
    fun anIdleWorkerStealsHalfOfWhatIsLeft() {
        val piece = Piece(0, 0, 20_000_000, 4_000_000)
        val tail = Pieces.steal(piece, 5)!!
        // The victim keeps its written bytes and stops at the new end; the
        // thief starts right after it. Every byte is owned exactly once.
        assertEquals(4_000_000, piece.done)
        assertEquals(piece.end + 1, tail.start)
        assertEquals(20_000_000, tail.end)
        assertEquals(0, tail.done)
        assertEquals(5, tail.idx)
        assertTrue(piece.remaining >= Pieces.MIN_PIECE)
        assertTrue(tail.length >= Pieces.MIN_PIECE)
    }

    @Test
    fun aPieceNearlyDoneIsNotStolenFrom() {
        val nearlyDone = Piece(0, 0, 20_000_000, 20_000_000 - 1_000)
        assertNull(Pieces.steal(nearlyDone, 1))
        assertNull(Pieces.largestStealable(listOf(nearlyDone)))
    }

    @Test
    fun theLargestRemainingPieceIsTheVictim() {
        val small = Piece(0, 0, 4_000_000, 0)
        val large = Piece(1, 4_000_001, 30_000_000, 1_000_000)
        val finished = Piece(2, 30_000_001, 40_000_000, 9_999_999)
        assertEquals(large, Pieces.largestStealable(listOf(small, large, finished)))
        assertTrue(Pieces.MAX_STEALS in 1..128)
    }
}
