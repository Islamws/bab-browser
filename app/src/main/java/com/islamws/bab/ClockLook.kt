package com.islamws.bab

import java.util.Calendar
import java.util.Locale

/**
 * How the clock on the new-tab page looks: hours over minutes or on one line,
 * 12 or 24 hours, the face, the colours, and what is written under it. Plain
 * rules, kept apart from the page so they can be checked.
 */
object ClockLook {

    /**
     * The looks the clock comes in. Stacked and one line take the face and
     * the colours he picks; the others are whole looks of their own.
     */
    val THEMES = listOf(
        "stacked" to "Stacked",
        "line" to "One line",
        "playful" to "Playful",
        "split" to "Bold and thin",
        "lines" to "Lines",
        "classic" to "Classic",
        "italic" to "Italic"
    )

    /** Whether the face and the colours he picks apply to this look. */
    fun ownLook(theme: String): Boolean = theme == "stacked" || theme == "line"

    /** Hours over minutes. */
    fun stacked(theme: String): Boolean = theme == "stacked"

    /** One colour for each digit of the playful clock, round again after four. */
    val PLAYFUL = intArrayOf(0xFFF2547D.toInt(), 0xFFF9A12E.toInt(), 0xFF22B573.toInt(), 0xFF3D7BF5.toInt())

    /** The blue the two-tone looks write their minutes in. */
    const val BLUE = 0xFF3D6DF2.toInt()

    const val CENTRE = 0
    const val START = 1

    /** The faces, in the order the settings offer them, with their names. */
    val FACES = listOf(
        "round" to "Round",
        "wide" to "Wide",
        "heavy" to "Heavy",
        "bold" to "Bold",
        "thin" to "Thin",
        "mono" to "Mono",
        "serif" to "Serif"
    )

    /** The colours, light at the top left to deep at the bottom right. */
    val PALETTES = listOf(
        "ocean" to "Ocean",
        "sky" to "Sky",
        "sunset" to "Sunset",
        "violet" to "Violet",
        "mint" to "Mint",
        "fire" to "Fire",
        "plain" to "Plain"
    )

    val OCEAN = intArrayOf(0xFF7CC8F8.toInt(), 0xFF5D90F3.toInt(), 0xFF4A5CF0.toInt())
    val VIOLET = intArrayOf(0xFFC9B8FF.toInt(), 0xFF8B5CF6.toInt(), 0xFF6427D9.toInt())
    val MINT = intArrayOf(0xFF8BF0C9.toInt(), 0xFF34D399.toInt(), 0xFF0E9FD8.toInt())
    val FIRE = intArrayOf(0xFFFFC46B.toInt(), 0xFFFF6B5B.toInt(), 0xFFC2185B.toInt())

    /** The colours for a palette at this hour; plain is one colour that reads on the page. */
    fun colours(palette: String, hour: Int, onLight: Boolean): IntArray = when (palette) {
        "sky" -> SkyClock.colours(hour)
        "sunset" -> SkyClock.SUNSET
        "violet" -> VIOLET
        "mint" -> MINT
        "fire" -> FIRE
        "plain" -> if (onLight) intArrayOf(0xFF1D1B22.toInt(), 0xFF1D1B22.toInt(), 0xFF1D1B22.toInt())
        else intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
        else -> OCEAN
    }

    /** The hour and the minutes as written, and "AM" or "PM" for a 12 hour clock. */
    data class Time(val hours: String, val minutes: String, val half: String?)

    fun time(at: Calendar, twentyFour: Boolean, leadingZero: Boolean, locale: Locale = Locale.getDefault()): Time {
        val h24 = at.get(Calendar.HOUR_OF_DAY)
        val h = if (twentyFour) h24 else (h24 % 12).let { if (it == 0) 12 else it }
        val hours = if (leadingZero) String.format(locale, "%02d", h) else String.format(locale, "%d", h)
        val minutes = String.format(locale, "%02d", at.get(Calendar.MINUTE))
        val half = if (twentyFour) null else if (h24 < 12) "AM" else "PM"
        return Time(hours, minutes, half)
    }

    /** The clock's size on the page: a stacked clock is two lines, so each is smaller. */
    fun textSize(size: Int, theme: String): Float = when (theme) {
        "stacked" -> size * 0.62f
        // These faces run wide, so the same step reads the same size.
        "lines", "playful", "italic" -> size * 0.8f
        else -> size.toFloat()
    }

    /** The next of a list, round to the first, for a button that steps through them. */
    fun <T> next(list: List<Pair<String, T>>, current: String): String {
        val at = list.indexOfFirst { it.first == current }
        return list[(at + 1).mod(list.size)].first
    }
}
