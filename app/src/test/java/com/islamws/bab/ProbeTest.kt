package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gate that keeps a wrong offer away from him: a candidate is only offered
 * when the server confirmed it is a real file.
 */
class ProbeTest {

    @Test
    fun aNormalFileIsConfirmed() {
        assertTrue(LinkSniffer.confirmed(LinkSniffer.Probe(true, 4_000_000, "video/mp4"), "video/mp4"))
    }

    @Test
    fun aWebPageIsNotAFile() {
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(true, 90_000, "text/html; charset=utf-8"), null))
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(true, 90_000, "application/json"), null))
    }

    @Test
    fun aFailedAnswerIsNeverOffered() {
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(false, 0, null), "video/mp4"))
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(false, 0, "video/mp4"), "video/mp4"))
    }

    @Test
    fun somethingTinyIsNotAFile() {
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(true, 640, "image/gif"), "image/gif"))
    }

    @Test
    fun unknownSizeIsFineWhenTheTypeIsKnown() {
        assertTrue(LinkSniffer.confirmed(LinkSniffer.Probe(true, 0, "application/pdf"), "application/pdf"))
        assertFalse(LinkSniffer.confirmed(LinkSniffer.Probe(true, 0, null), null))
    }

    @Test
    fun theTypeBabKnowsFromTheAddressCounts() {
        assertTrue(LinkSniffer.confirmed(LinkSniffer.Probe(true, 0, null), "video/mp4"))
    }
}
