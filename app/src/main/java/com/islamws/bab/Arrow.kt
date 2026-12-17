package com.islamws.bab

/**
 * The download arrow at the right end of the pill.
 *
 * A tap opens the download manager, which is where he keeps coming back to, so
 * the arrow is always there rather than only when the page has links. Holding
 * it still offers the links on the page he is reading, and it stays in the
 * accent colour while there are some, so that offer is never a secret.
 */
object Arrow {

    const val WHAT_IT_IS = "Downloads. Hold for the links on this page"

    /** The arrow's colour: the accent while the page has something to offer. */
    fun tintRes(hasLinks: Boolean): Int =
        if (hasLinks) R.color.accent else R.color.text_secondary
}
