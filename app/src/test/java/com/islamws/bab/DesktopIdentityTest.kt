package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pointer answers are the ones a laptop gives, and the script that carries
 * them is generated from the same table, so the two cannot drift apart.
 */
class DesktopIdentityTest {

    @Test
    fun thePointerAnswersLikeALaptop() {
        assertEquals(true, DesktopIdentity.POINTER["hover:hover"])
        assertEquals(true, DesktopIdentity.POINTER["any-hover:hover"])
        assertEquals(true, DesktopIdentity.POINTER["pointer:fine"])
        assertEquals(true, DesktopIdentity.POINTER["any-pointer:fine"])
        assertEquals(false, DesktopIdentity.POINTER["hover:none"])
        assertEquals(false, DesktopIdentity.POINTER["any-hover:none"])
        assertEquals(false, DesktopIdentity.POINTER["pointer:coarse"])
        assertEquals(false, DesktopIdentity.POINTER["any-pointer:coarse"])
    }

    @Test
    fun everyQueryIsInTheScript() {
        DesktopIdentity.POINTER.forEach { (key, value) ->
            assertTrue("missing " + key, DesktopIdentity.JS.contains("\"" + key + "\":" + value))
        }
    }

    @Test
    fun thePlatformIsTheOneTheNameClaims() {
        assertTrue(DesktopIdentity.JS.contains("'" + DesktopIdentity.PLATFORM + "'"))
    }

    @Test
    fun theScreenIsReadFromTheLayoutNotWrittenDown() {
        assertTrue(DesktopIdentity.JS.contains("window.innerWidth"))
        assertTrue(DesktopIdentity.JS.contains("window.innerHeight"))
    }
}
