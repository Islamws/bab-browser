package com.islamws.bab

/**
 * Which windows a page asks for belong to him.
 *
 * A page can open a window by itself, and the guard is for exactly that. A
 * window that follows a touch anywhere on the page is different: it is his,
 * whatever the hit test made of the touch and whatever the lists say about the
 * site it goes to. A search result that opens in its own window is still the
 * result he tapped, and swallowing it is how a link that worked looks broken.
 */
object Popups {

    /** How long after a touch on the page a window it opens still counts as his. */
    const val HIS_FOR_MS = 8000L

    /** True when the window came within [HIS_FOR_MS] of a touch on the page. */
    fun isHis(sinceTouch: Long): Boolean = sinceTouch in 0..HIS_FOR_MS
}
