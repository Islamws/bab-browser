package com.islamws.bab

/**
 * The clock in the colours of the sky outside: a pale dawn, a clear day, the
 * sunset the clock always had, a violet evening and a deep night. Each is
 * three colours, left to right.
 */
object SkyClock {

    val DAWN = intArrayOf(0xFFFFB38A.toInt(), 0xFFF78FB3.toInt(), 0xFFA88BEB.toInt())
    val DAY = intArrayOf(0xFF4FC3F7.toInt(), 0xFF2F80ED.toInt(), 0xFF5B5FEF.toInt())
    val SUNSET = intArrayOf(0xFFF2762F.toInt(), 0xFFD6417A.toInt(), 0xFF6D2FBF.toInt())
    val EVENING = intArrayOf(0xFFB06AB3.toInt(), 0xFF6D4BD8.toInt(), 0xFF3F51B5.toInt())
    val NIGHT = intArrayOf(0xFF7F8CFF.toInt(), 0xFF4A55C9.toInt(), 0xFF8E44AD.toInt())

    fun colours(hour: Int): IntArray = when (((hour % 24) + 24) % 24) {
        in 5..7 -> DAWN
        in 8..15 -> DAY
        in 16..18 -> SUNSET
        in 19..21 -> EVENING
        else -> NIGHT
    }
}
