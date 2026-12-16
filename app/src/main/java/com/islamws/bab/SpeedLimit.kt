package com.islamws.bab

/**
 * One ceiling for all the connections together, so the setting means what it
 * says. Every read passes its bytes through here; when the app has taken more
 * than the budget allows for the time it has spent, it waits the difference.
 * Zero means no limit.
 */
object SpeedLimit {

    private var windowStart = System.currentTimeMillis()
    private var windowBytes = 0L

    /** Bytes per second he allowed, or 0 for no limit. */
    fun perSecond(): Long = Prefs.maxSpeedKb.toLong() * 1024L

    /** Waits, if needed, so the average stays under the ceiling. */
    fun account(bytes: Int) {
        val budget = perSecond()
        if (budget <= 0 || bytes <= 0) return
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (now - windowStart > 1000) {
                windowStart = now
                windowBytes = 0
            }
            windowBytes += bytes
            val allowedMillis = windowBytes * 1000 / budget
            val spent = now - windowStart
            if (allowedMillis > spent) {
                val wait = allowedMillis - spent
                try {
                    Thread.sleep(wait.coerceAtMost(250))
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }
    }

    /** For the tests: how long a given amount of data should take. */
    fun millisFor(bytes: Long, budget: Long): Long = if (budget <= 0) 0 else bytes * 1000 / budget
}
