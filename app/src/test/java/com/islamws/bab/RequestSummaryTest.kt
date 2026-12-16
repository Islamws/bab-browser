package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestSummaryTest {

    @Test
    fun saysPlainlyWhenNoRefererWasSent() {
        val text = RequestSummary.of(null, null, null, null)
        assertTrue(text.contains("Referer: none"))
        assertTrue(text.contains("User-Agent: none (a plain request)"))
        assertTrue(text.contains("Cookie: none"))
        assertTrue(text.contains("no Range"))
    }

    @Test
    fun showsTheRefererAgentAndRangeThatWereSent() {
        val text = RequestSummary.of(
            "https://shoof.vip/movie/107", "Mozilla/5.0 (Linux; Android 11) Chrome/120",
            "sid=abc", "bytes=0-1048575", "first try"
        )
        assertTrue(text.contains("Referer: https://shoof.vip/movie/107"))
        assertTrue(text.contains("User-Agent: Mozilla/5.0 (Linux; Android 11) Chrome/120"))
        assertTrue(text.contains("Range: bytes=0-1048575"))
        assertTrue(text.contains("first try"))
    }

    @Test
    fun neverWritesTheCookieItself() {
        val text = RequestSummary.of(null, null, "sid=SECRETVALUE", null)
        assertFalse(text.contains("SECRETVALUE"))
        assertTrue(text.contains("attached (15 characters)"))
    }

    @Test
    fun namesTheOneConnectionRetry() {
        val text = RequestSummary.of(
            "https://a.example/p", null, null, null,
            "one connection, after the server refused the pieces"
        )
        assertTrue(text.contains("one connection"))
        assertTrue(text.contains("no Range"))
    }
}
