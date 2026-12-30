package com.islamws.bab

/**
 * "Reduce motion": with it on, Bab's own slides, fades and springs finish at
 * once and the bar stops buzzing under the finger. Off, every length is the
 * one it always had.
 */
object Motion {
    fun ms(duration: Long): Long = if (Prefs.reduceMotionSafe()) 0L else duration
    fun ms(duration: Int): Long = ms(duration.toLong())
    fun haptics(): Boolean = !Prefs.reduceMotionSafe()
}
