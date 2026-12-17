package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeAwayTest {

    @Test
    fun aSmallMoveIsNotASwipe() {
        assertEquals(SwipeAway.Move.NOTHING, SwipeAway.decide(10f, 2f, 1000, false))
    }

    @Test
    fun aSidewaysMoveIsADrag() {
        assertEquals(SwipeAway.Move.DRAG, SwipeAway.decide(120f, 10f, 1000, false))
    }

    @Test
    fun lettingGoFarEnoughClosesIt() {
        assertEquals(SwipeAway.Move.CLOSE, SwipeAway.decide(500f, 20f, 1000, true))
        assertEquals(SwipeAway.Move.CLOSE, SwipeAway.decide(-500f, 20f, 1000, true))
    }

    @Test
    fun lettingGoTooSoonDoesNot() {
        assertEquals(SwipeAway.Move.NOTHING, SwipeAway.decide(120f, 20f, 1000, true))
    }

    @Test
    fun aVerticalDragIsNeverASwipe() {
        assertEquals(SwipeAway.Move.NOTHING, SwipeAway.decide(60f, 300f, 1000, true))
    }

    @Test
    fun aCardWithNoWidthIsLeftAlone() {
        assertEquals(SwipeAway.Move.NOTHING, SwipeAway.decide(500f, 0f, 0, true))
    }
}
