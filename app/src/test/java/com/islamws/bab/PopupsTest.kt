package com.islamws.bab

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A tap is a tap: a window that follows a touch on the page is his, and a
 * window with no touch behind it is the page's own.
 */
class PopupsTest {

    @Test
    fun aWindowRightAfterATouchIsHis() {
        assertTrue(Popups.isHis(0L))
        assertTrue(Popups.isHis(1500L))
        assertTrue(Popups.isHis(Popups.HIS_FOR_MS))
    }

    @Test
    fun aWindowLongAfterATouchIsNotHis() {
        assertTrue(!Popups.isHis(Popups.HIS_FOR_MS + 1))
        assertTrue(!Popups.isHis(600_000L))
    }

    @Test
    fun aPageThatWasNeverTouchedKeepsNothing() {
        // No touch ever recorded: the age is the whole uptime, far past the window.
        assertTrue(!Popups.isHis(Long.MAX_VALUE / 2))
    }
}
