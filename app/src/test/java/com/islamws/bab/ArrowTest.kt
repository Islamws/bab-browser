package com.islamws.bab

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The download arrow at the right end of the pill. A tap goes to the manager,
 * a hold offers the links on the page, and the colour says which of the two is
 * worth trying without a word on the screen.
 */
class ArrowTest {

    @Test
    fun theArrowLooksDifferentWhenThePageHasLinksToOffer() {
        assertNotEquals(Arrow.tintRes(true), Arrow.tintRes(false))
    }

    @Test
    fun whatItSaysCoversBothOfItsJobs() {
        val said = Arrow.WHAT_IT_IS.lowercase()
        assertTrue(said, said.contains("downloads"))
        assertTrue("a hold still offers the page's links: " + said, said.contains("links"))
    }
}
