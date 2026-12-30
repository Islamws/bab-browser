package com.islamws.bab

import org.junit.Assert.assertEquals
import org.junit.Test

class ShadeCardTest {

    @Test
    fun aBarPerConnectionInFileOrder() {
        val pieces = listOf(
            ShadeCard.Bit(500, 500, 250),
            ShadeCard.Bit(0, 500, 500),
            ShadeCard.Bit(1000, 500, 0)
        )
        assertEquals(listOf(1000, 500, 0), ShadeCard.bars(pieces))
    }

    @Test
    fun manyPiecesAreGatheredIntoAtMostEightBars() {
        val pieces = (0 until 20).map { ShadeCard.Bit(it * 100L, 100L, if (it < 10) 100L else 0L) }
        val bars = ShadeCard.bars(pieces)
        assertEquals(8, bars.size)
        assertEquals(1000, bars.first())
        assertEquals(0, bars.last())
    }

    @Test
    fun theRingNeverRunsOver() {
        assertEquals(270, ShadeCard.permille(270, 1000))
        assertEquals(1000, ShadeCard.permille(2000, 1000))
        assertEquals(0, ShadeCard.permille(10, 0))
        assertEquals(listOf<Int>(), ShadeCard.bars(emptyList()))
    }
}
