package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tab shapes are a setting he picks once, so the parts that decide how they
 * look are checked here rather than by opening the app on a phone.
 */
class TabStylesTest {

    @Test
    fun thereIsARealChoiceOfShapes() {
        assertEquals(5, TabStyles.names.size)
        assertEquals("Rounded chip", TabStyles.name(TabStyles.CHIP))
        assertEquals("Square", TabStyles.name(TabStyles.SQUARE))
        assertEquals("Pill", TabStyles.name(TabStyles.PILL))
        assertEquals("Card with the site", TabStyles.name(TabStyles.CARD))
        assertEquals("Icon only", TabStyles.name(TabStyles.ICON))
    }

    @Test
    fun aSquareIsSquareAndAPillIsRound() {
        assertTrue(TabStyles.radiusDp(TabStyles.SQUARE) < TabStyles.radiusDp(TabStyles.CARD))
        assertTrue(TabStyles.radiusDp(TabStyles.CARD) < TabStyles.radiusDp(TabStyles.PILL))
    }

    @Test
    fun onlyThePillAndTheCardCarryAHairline() {
        assertTrue(TabStyles.hasStroke(TabStyles.PILL))
        assertTrue(TabStyles.hasStroke(TabStyles.CARD))
        assertFalse(TabStyles.hasStroke(TabStyles.CHIP))
        assertFalse(TabStyles.hasStroke(TabStyles.SQUARE))
        assertFalse(TabStyles.hasStroke(TabStyles.ICON))
    }

    @Test
    fun anUnknownStyleFallsBackToTheChipInsteadOfBreaking() {
        assertEquals(TabStyles.CHIP, TabStyles.clamp(-3))
        assertEquals(TabStyles.CHIP, TabStyles.clamp(99))
        assertEquals("Rounded chip", TabStyles.name(42))
    }
}
