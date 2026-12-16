package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** The tap's own answer is handed over once, closed when replaced, and let go when stale. */
class HandoffTest {

    private class Fake : HttpURLConnection(URL("https://files.test/a.mp4")) {
        var closed = false
        override fun disconnect() { closed = true }
        override fun usingProxy() = false
        override fun connect() {}
    }

    private fun live(url: String, at: Long = System.currentTimeMillis(), connection: Fake = Fake()) =
        Handoff.Live(url, connection, 200, "video/mp4", 100L, null, at)

    @Test
    fun anAnswerIsTakenOnce() {
        val first = live("https://files.test/one.mp4")
        Handoff.keep(first)
        assertTrue(Handoff.isHeld(first.url))
        assertSame(first, Handoff.take(first.url))
        assertNull(Handoff.take(first.url))
    }

    @Test
    fun aNewAnswerForTheSameAddressClosesTheOld() {
        val oldConnection = Fake()
        Handoff.keep(live("https://files.test/two.mp4", connection = oldConnection))
        val newer = live("https://files.test/two.mp4")
        Handoff.keep(newer)
        assertTrue(oldConnection.closed)
        assertSame(newer, Handoff.take(newer.url))
    }

    @Test
    fun aStaleAnswerIsNotUsed() {
        val connection = Fake()
        Handoff.keep(live("https://files.test/three.mp4", at = System.currentTimeMillis() - 10 * 60 * 1000L, connection = connection))
        assertNull(Handoff.take("https://files.test/three.mp4"))
        assertTrue(connection.closed)
    }

    @Test
    fun droppingClosesIt() {
        val connection = Fake()
        Handoff.keep(live("https://files.test/four.mp4", connection = connection))
        Handoff.drop("https://files.test/four.mp4")
        assertTrue(connection.closed)
        assertFalse(Handoff.isHeld("https://files.test/four.mp4"))
    }
}
