package com.islamws.bab

/**
 * How far along a download is, for a progress bar that tells the truth: a
 * percentage when the size is known, and nothing at all when it is not, because
 * a bar that invents its position is worse than a bar that spins.
 */
object Progress {

    /** 0 to 100, or -1 when the total is unknown. */
    fun percent(done: Long, total: Long): Int {
        if (total <= 0) return -1
        if (done <= 0) return 0
        val value = (done * 100) / total
        return value.toInt().coerceIn(0, 100)
    }

    /** What the bar should say, in words. */
    fun label(done: Long, total: Long): String {
        val percent = percent(done, total)
        return if (percent < 0) JobText.size(done) else percent.toString() + "%"
    }
}
