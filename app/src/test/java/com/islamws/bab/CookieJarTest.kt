package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieJarTest {

    @Test
    fun anEmptyJarSendsNothing() {
        assertNull(CookieJar().header())
        assertTrue(CookieJar(null).isEmpty())
    }

    @Test
    fun thePagesOwnCookiesAreKept() {
        val jar = CookieJar("sid=abc; theme=dark")
        assertEquals("sid=abc; theme=dark", jar.header())
    }

    @Test
    fun whatThePageSetsIsAddedToWhatWasAlreadyThere() {
        val jar = CookieJar("sid=abc")
        jar.absorb(listOf("session=xyz; Path=/; HttpOnly", "consent=1; Max-Age=3600"))
        assertEquals("sid=abc; session=xyz; consent=1", jar.header())
    }

    @Test
    fun aNewerValueReplacesTheOldOne() {
        val jar = CookieJar("session=old")
        jar.absorb(listOf("session=new; Path=/"))
        assertEquals("session=new", jar.header())
    }

    @Test
    fun aCookieThatExpiredIsGone() {
        val jar = CookieJar("session=old")
        jar.absorb(listOf("session=gone; Max-Age=0"))
        assertTrue(jar.isEmpty())
    }

    @Test
    fun theJarSurvivesBeingWrittenAndRead() {
        val jar = CookieJar("a=1")
        jar.absorb(listOf("b=2"))
        val copy = CookieJar(jar.asHeader())
        assertEquals(jar.header(), copy.header())
    }

    @Test
    fun aCookieValueWithAnEqualsSignIsKeptWhole() {
        val jar = CookieJar("token=abc==; other=1")
        assertEquals("token=abc==; other=1", jar.header())
    }
}
