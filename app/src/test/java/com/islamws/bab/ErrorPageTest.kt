package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorPageTest {

    @Test
    fun onlyItsOwnTwoAddressesAreActions() {
        assertEquals(ErrorPage.Action.RETRY, ErrorPage.actionOf("bab-error:retry"))
        assertEquals(ErrorPage.Action.FRESH, ErrorPage.actionOf("bab-error:fresh"))
        assertNull(ErrorPage.actionOf("https://www.google.com/"))
        assertNull(ErrorPage.actionOf("bab-error:fresh?u=https://bank.example"))
    }

    @Test
    fun clearingCoversTheSiteWithAndWithoutWww() {
        val origins = ErrorPage.originsFor("https://www.google.com/search?q=x")
        assertTrue("https://www.google.com" in origins)
        assertTrue("https://google.com" in origins)
        assertFalse(origins.any { it.contains("search") })
        assertTrue(ErrorPage.originsFor("about:blank").isEmpty())
    }

    @Test
    fun theAddressCannotWriteIntoThePage() {
        val page = ErrorPage.html("https://x.example/<script>alert(1)</script>", "net::ERR_FAILED")
        assertFalse(page.contains("<script>"))
        assertTrue(page.contains("net::ERR_FAILED"))
    }
}
