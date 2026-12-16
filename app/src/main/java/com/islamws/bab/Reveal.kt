package com.islamws.bab

/**
 * One reveal, one animation. Something that can be opened by a tap and by a
 * finished drag has two ways in, and both of them land here: the first call
 * starts the motion and any call that arrives while it is running or while it
 * is already open is refused, so the thing cannot open twice in a row.
 */
class Reveal {

    private var open = false
    private var moving = false

    /** True when this call should start the one animation. */
    fun start(): Boolean {
        if (open || moving) return false
        moving = true
        return true
    }

    /** The animation finished: it is open now. */
    fun done() {
        moving = false
        open = true
    }

    /** Closed, ready to be opened again. */
    fun close() {
        moving = false
        open = false
    }

    fun isOpen(): Boolean = open

    fun isMoving(): Boolean = moving
}
