package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A link shared into Bab is found wherever it sits in the text, and a share that
 * carries no link is not mistaken for one.
 */
class SharedLinkTest {

    @Test
    fun aLinkOnItsOwnIsTheWholeText() {
        assertEquals("https://mycima.fly/watch/123", SharedLink.from("https://mycima.fly/watch/123"))
    }

    @Test
    fun aLinkInsideASentenceIsFound() {
        val shared = "شوف الفيلم ده https://mycima.fly/watch/9 حلو أوي"
        assertEquals("https://mycima.fly/watch/9", SharedLink.from(shared))
    }

    @Test
    fun punctuationGluedToTheEndIsDropped() {
        assertEquals("https://host.example/a.zip", SharedLink.from("Download it here: https://host.example/a.zip."))
        assertEquals("https://host.example/a", SharedLink.from("(https://host.example/a)"))
        assertEquals("https://host.example/a?x=1", SharedLink.from("\"https://host.example/a?x=1\""))
    }

    @Test
    fun theFirstOfSeveralLinksIsTheOneHeMeant() {
        val shared = "https://one.example/a and https://two.example/b"
        assertEquals("https://one.example/a", SharedLink.from(shared))
    }

    @Test
    fun aShareWithNoLinkIsNothing() {
        assertNull(SharedLink.from(null))
        assertNull(SharedLink.from(""))
        assertNull(SharedLink.from("شوف ده"))
        assertNull(SharedLink.from("example.com without a scheme"))
        assertNull(SharedLink.from("https://"))
    }
}
