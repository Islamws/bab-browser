package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The old form of a desktop choice, which is honoured while the choices are
 * being moved to their site's own key.
 */
class DesktopLegacyTest {

    @Test
    fun anOldChoiceIsLookedForWhereItWasKept() {
        assertEquals(
            listOf("www.youtube.com", "m.youtube.com", "mobile.youtube.com", "touch.youtube.com", "mbasic.youtube.com"),
            DesktopSite.legacy("m.youtube.com")
        )
        // The site's own key is looked up first and is never one of these.
        assertFalse(DesktopSite.legacy("www.youtube.com").contains("youtube.com"))
    }

    @Test
    fun aHostWithNothingToMoveHasNoOldForm() {
        assertEquals(emptyList<String>(), DesktopSite.legacy(""))
    }
}
