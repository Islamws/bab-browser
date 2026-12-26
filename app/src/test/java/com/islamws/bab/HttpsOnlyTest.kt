package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpsOnlyTest {

    @Test
    fun `warns only when strict mode is enabled for non-local unapproved http hosts`() {
        assertFalse(HttpsFirst.needsHttpWarning("http://example.com", strictHttps = false, emptySet()))
        assertTrue(HttpsFirst.needsHttpWarning("http://example.com", strictHttps = true, emptySet()))
        assertFalse(HttpsFirst.needsHttpWarning("https://example.com", strictHttps = true, emptySet()))
        assertFalse(HttpsFirst.needsHttpWarning("http://example.com", strictHttps = true, setOf("example.com")))
    }

    @Test
    fun `leaves local network addresses and ips unblocked`() {
        assertFalse(HttpsFirst.needsHttpWarning("http://localhost:8080/app", strictHttps = true, emptySet()))
        assertFalse(HttpsFirst.needsHttpWarning("http://192.168.1.1/", strictHttps = true, emptySet()))
        assertFalse(HttpsFirst.needsHttpWarning("http://printer.local/", strictHttps = true, emptySet()))
        assertFalse(HttpsFirst.needsHttpWarning("http://nas.lan/files", strictHttps = true, emptySet()))
    }
}
