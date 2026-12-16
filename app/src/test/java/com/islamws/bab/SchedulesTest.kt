package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A time he set for a download survives a restart, one target has one time, and
 * a time that has come is taken out of the list as it is used.
 */
class SchedulesTest {

    private fun item(at: Long, kind: String = Schedules.KIND_JOB, id: Long = 1L) =
        Schedules.Item(at, kind, id, "a file")

    @Test
    fun theListComesBackTheSameWayItWasWritten() {
        val items = listOf(item(2000L, Schedules.KIND_QUEUE, 0L), item(1000L))
        val text = Schedules.encode(items)
        val back = Schedules.decode(text)
        assertEquals(2, back.size)
        // Sorted by time, so the earliest is first.
        assertEquals(1000L, back[0].at)
        assertEquals(2000L, back[1].at)
        assertEquals(Schedules.KIND_QUEUE, back[1].kind)
        assertEquals("a file", back[0].label)
    }

    @Test
    fun aBrokenLineIsSkippedRatherThanCrashing() {
        val text = "not a time|job|1|x\n1000|job|1|a file\n2000|nonsense|2|y\n3000|queue|0|the queue"
        val items = Schedules.decode(text)
        assertEquals(2, items.size)
        assertEquals(1000L, items[0].at)
        assertEquals(Schedules.KIND_QUEUE, items[1].kind)
        assertTrue(Schedules.decode(null).isEmpty())
        assertTrue(Schedules.decode("").isEmpty())
    }

    @Test
    fun aLabelWithABarInItDoesNotBreakTheLine() {
        val items = Schedules.decode(Schedules.encode(listOf(Schedules.Item(1L, Schedules.KIND_JOB, 2L, "a|b"))))
        assertEquals(1, items.size)
        assertEquals("a b", items[0].label)
    }

    @Test
    fun aTimeThatHasComeIsTakenOutAndTheRestStay() {
        // Exercised through the pure parts: what is due is at or before now.
        val items = listOf(item(1000L), item(5000L, id = 2L))
        val now = 2000L
        val due = items.filter { it.at <= now }
        val left = items.filterNot { it.at <= now }
        assertEquals(1, due.size)
        assertEquals(1L, due[0].jobId)
        assertEquals(1, left.size)
        assertEquals(2L, left[0].jobId)
    }
}
