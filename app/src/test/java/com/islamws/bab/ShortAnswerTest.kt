package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortAnswerTest {

    private fun bytes(text: String) = text.toByteArray()

    @Test
    fun theFirstShortAnswerWaitsAndTheSameMessageTwiceIsAMessage() {
        val msg = bytes("Too many connections")
        assertEquals(ShortAnswer.Verdict.WAIT, ShortAnswer.judge(null, msg))
        assertEquals(ShortAnswer.Verdict.MESSAGE, ShortAnswer.judge(msg, msg.copyOf()))
        assertEquals(ShortAnswer.Verdict.MESSAGE, ShortAnswer.judge(msg, bytes("Server busy, try later")))
    }

    @Test
    fun aLineThatDropsEarlyStillGetsItsFileWritten() {
        val file = ByteArray(20_000) { (it % 251).toByte() }
        val first = file.copyOf(12_000)
        val second = file.copyOf(15_000)
        assertEquals(ShortAnswer.Verdict.FILE, ShortAnswer.judge(first, second))
        // The same long piece of the file twice is still the file.
        assertFalse(ShortAnswer.isMessage(file.copyOf(9_000), file.copyOf(9_000)))
        assertTrue(ShortAnswer.isMessage(file.copyOf(100), file.copyOf(100)))
    }

    @Test
    fun aConnectionThatWorkedIsAskedAgainBeforeItCountsAsALimit() {
        assertTrue(ShortAnswer.countsAsLimit(worked = false, inRow = 1))
        assertFalse(ShortAnswer.countsAsLimit(worked = true, inRow = 1))
        assertFalse(ShortAnswer.countsAsLimit(worked = true, inRow = 3))
        assertTrue(ShortAnswer.countsAsLimit(worked = true, inRow = 4))
        assertEquals("identity;q=1, *;q=0", ShortAnswer.ENCODING)
    }
}
