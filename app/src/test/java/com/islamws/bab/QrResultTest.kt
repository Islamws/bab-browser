package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

/** A scanned link opens; anything else is shown to copy or search. */
class QrResultTest {

    @Test
    fun linksOpenAndTheRestIsShown() {
        assertEquals(QrResult.Kind.ADDRESS, QrResult.kindOf("https://example.com/menu"))
        assertEquals(QrResult.Kind.ADDRESS, QrResult.kindOf("example.com/menu"))
        assertEquals(QrResult.Kind.TEXT, QrResult.kindOf("WIFI:T:WPA;S:Home;P:secret;;"))
        assertEquals(QrResult.Kind.TEXT, QrResult.kindOf("tel:+201000000000"))
        assertEquals(QrResult.Kind.TEXT, QrResult.kindOf("Hello there"))
        assertEquals(QrResult.Kind.TEXT, QrResult.kindOf(""))
    }

    @Test
    fun aBareAddressGetsHttps() {
        assertEquals("https://example.com/menu", QrResult.addressFor("example.com/menu"))
        assertEquals("http://example.com", QrResult.addressFor("http://example.com"))
    }
}
