package com.islamws.bab

/**
 * The page that will not let him leave. He presses Back, lands on a
 * redirect page, and it throws him forward to the page he just left;
 * pressing Back again repeats the circle forever.
 *
 * The way out is to notice the circle: if he pressed Back from a page and
 * is standing on that same page again moments later, the next Back skips
 * two entries — the redirect page and the trap behind it — instead of one.
 * A normal Back, or one he presses after reading a while, is one step as
 * always.
 */
object BackBounce {

    /** How soon he must be back on the same page for it to be a bounce. */
    const val WINDOW_MS = 4_000L

    /**
     * How many history steps this Back should take.
     *
     * [currentUrl] is the page in front of him, [lastBackFrom] the page his
     * previous Back left and [lastBackAt] when he pressed it. [backSteps]
     * is how many entries the history can actually go back.
     */
    fun steps(
        currentUrl: String?,
        lastBackFrom: String?,
        lastBackAt: Long,
        now: Long,
        backSteps: Int
    ): Int {
        if (backSteps <= 0) return 0
        val bounced = !currentUrl.isNullOrBlank() &&
            currentUrl == lastBackFrom &&
            lastBackAt > 0L &&
            now - lastBackAt in 0..WINDOW_MS
        return if (bounced && backSteps >= 2) 2 else 1
    }
}
