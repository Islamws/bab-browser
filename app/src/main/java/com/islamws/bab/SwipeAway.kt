package com.islamws.bab

/**
 * A sideways swipe on a tab card, told apart from the two gestures it shares the
 * screen with: the tap that opens a tab and the vertical drag that scrolls the
 * list or pulls the sheet down.
 *
 * The rule is decided here, on its own, so it can be checked without a finger.
 */
object SwipeAway {

    /** How far a finger must travel sideways before it is a swipe at all. */
    const val START = 24f

    /** How far across the card it must go before letting go closes it. */
    const val CLOSE_AT = 0.35f

    enum class Move { NOTHING, DRAG, CLOSE }

    /**
     * What a gesture so far means. A drag only counts when it is more sideways
     * than up and down, so scrolling the list never closes a tab.
     */
    fun decide(dx: Float, dy: Float, width: Int, released: Boolean): Move {
        if (width <= 0) return Move.NOTHING
        val sideways = kotlin.math.abs(dx)
        if (sideways < START || sideways <= kotlin.math.abs(dy)) return Move.NOTHING
        if (!released) return Move.DRAG
        return if (sideways / width >= CLOSE_AT) Move.CLOSE else Move.NOTHING
    }
}
