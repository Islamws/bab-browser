package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What Bab reads from one answer before any of the file is kept: the size, and
 * whether the server will serve the file in pieces.
 *
 * This is the rule that decides whether a file is fetched on one connection or
 * several, so it is worth pinning down: a server that answers 200 to a range
 * request is telling Bab it will send the whole file either way.
 */
class RangesTest {

    @Test
    fun aPieceAnswerCarriesTheSizeAfterTheSlash() {
        val sized = Ranges.read(206, "bytes 0-0/75244576", 1)
        assertEquals(75244576L, sized.total)
        assertTrue(sized.pieces)
    }

    @Test
    fun aPieceAnswerWithoutASizeIsStillAPieceAnswer() {
        val sized = Ranges.read(206, "bytes 0-0/*", 0)
        assertEquals(0L, sized.total)
        assertTrue(sized.pieces)
    }

    @Test
    fun aWholeAnswerMeansNoPieces() {
        val sized = Ranges.read(200, null, 309288)
        assertEquals(309288L, sized.total)
        assertFalse(sized.pieces)
    }

    @Test
    fun aWholeAnswerThatNamesNoLengthSaysNothing() {
        val sized = Ranges.read(200, null, -1)
        assertEquals(0L, sized.total)
        assertFalse(sized.pieces)
    }

    @Test
    fun aRefusalSaysNothing() {
        for (code in listOf(403, 404, 416, 429, 500)) {
            val sized = Ranges.read(code, "bytes 0-0/1234", 0)
            assertEquals(0L, sized.total)
            assertFalse(sized.pieces)
        }
    }

    @Test
    fun theSizeIsReadFromTheRangeWhateverElseItCarries() {
        assertEquals(1234L, Ranges.totalOf("bytes 0-0/1234"))
        assertEquals(1234L, Ranges.totalOf("bytes 100-200/1234"))
        assertEquals(0L, Ranges.totalOf("bytes 0-0/*"))
        assertEquals(0L, Ranges.totalOf(null))
    }
}
