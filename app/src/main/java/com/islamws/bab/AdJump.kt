package com.islamws.bab

/**
 * Which main-frame navigations belong to him and which are the page's own.
 *
 * A page can send the tab anywhere without being asked, and that is what the
 * ad-jump guard is for. A link he tapped is different: it is his navigation,
 * however far it goes and whatever it passes through on the way. Swallowing one
 * of those is how a search result ends up never opening.
 */
object AdJump {

    /** How long after a tap on a link the jump that follows still counts as his. */
    const val HIS_FOR_MS = 8000L

    /** True when the navigation follows a real tap on a link, and not long after it. */
    fun isHis(tapOnLink: Boolean, sinceTap: Long): Boolean =
        tapOnLink && sinceTap in 0..HIS_FOR_MS
}
