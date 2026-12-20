package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A link he tapped is his navigation; anything else may be an ad's. */
class AdJumpTest {

    @Test
    fun theJumpAfterATapOnALinkIsHis() {
        assertTrue(AdJump.isHis(true, 0))
        assertTrue(AdJump.isHis(true, 1_500))
        assertTrue(AdJump.isHis(true, AdJump.HIS_FOR_MS))
    }

    @Test
    fun aJumpWithNoTapBehindItIsNot() {
        assertFalse(AdJump.isHis(false, 200))
    }

    @Test
    fun aTapFromLongAgoIsNotWhatSentTheTabThere() {
        assertFalse(AdJump.isHis(true, AdJump.HIS_FOR_MS + 1))
        assertFalse(AdJump.isHis(true, 60_000))
        // A tab that has never been touched has no tap at all.
        assertFalse(AdJump.isHis(true, Long.MAX_VALUE))
        assertFalse(AdJump.isHis(true, -5))
    }
}
