package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One reveal, one animation. A tap and a finished drag can both ask for the
 * address field; the second ask while it is rising, or once it is up, must do
 * nothing at all.
 */
class RevealTest {

    @Test
    fun onlyTheFirstAskStartsTheMotion() {
        val reveal = Reveal()
        assertTrue(reveal.start())
        assertFalse("a second ask during the motion must do nothing", reveal.start())
        assertFalse(reveal.start())
        assertTrue(reveal.isMoving())
        assertFalse(reveal.isOpen())
    }

    @Test
    fun anOpenThingCannotBeOpenedAgain() {
        val reveal = Reveal()
        reveal.start()
        reveal.done()
        assertTrue(reveal.isOpen())
        assertFalse(reveal.isMoving())
        assertFalse("it is already open", reveal.start())
    }

    @Test
    fun closingLetsItOpenAgain() {
        val reveal = Reveal()
        reveal.start()
        reveal.done()
        reveal.close()
        assertFalse(reveal.isOpen())
        assertTrue(reveal.start())
    }

    @Test
    fun closingDuringTheMotionStopsTheNextAskFromBeingSwallowed() {
        val reveal = Reveal()
        reveal.start()
        reveal.close()
        assertFalse(reveal.isMoving())
        assertTrue(reveal.start())
    }
}
