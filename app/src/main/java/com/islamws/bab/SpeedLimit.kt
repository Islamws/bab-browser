package com.islamws.bab

/**
 * One ceiling for all the connections together, so the setting means what it
 * says. Every read passes its bytes through here; when the app has taken more
 * than the budget allows for the time it has spent, it waits the difference.
 * Zero means no limit.
 */
object SpeedLimit {

    private var tokens = 0.0
    private var last = System.currentTimeMillis()

    /** A bucket of its own for a file he gave its own ceiling. */
    private class Bucket(var tokens: Double = 0.0, var last: Long = System.currentTimeMillis())

    private val buckets = java.util.concurrent.ConcurrentHashMap<Long, Bucket>()

    /**
     * The bytes of one file: its own ceiling first, when he set one, then the
     * ceiling for everything together.
     */
    fun account(bytes: Int, jobId: Long) {
        val own = Prefs.jobSpeedKb(jobId).toLong() * 1024L
        if (own > 0 && bytes > 0) {
            val bucket = buckets.getOrPut(jobId) { Bucket() }
            var remaining = bytes
            while (remaining > 0) {
                var wait: Long
                synchronized(bucket) {
                    val now = System.currentTimeMillis()
                    val elapsed = (now - bucket.last).coerceAtLeast(0L)
                    bucket.tokens = (bucket.tokens + elapsed * own / 1000.0).coerceAtMost(own.toDouble())
                    bucket.last = now
                    val take = minOf(remaining.toDouble(), bucket.tokens)
                    bucket.tokens -= take
                    remaining -= take.toInt()
                    wait = if (remaining > 0) millisFor(remaining.toLong(), own) else 0L
                }
                if (wait > 0) {
                    try {
                        Thread.sleep(wait.coerceIn(1L, 200L))
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return
                    }
                }
            }
        }
        account(bytes)
    }

    /**
     * True while Bab's browser is in front. With "Slower while you browse" on,
     * the downloads leave room for the pages; the idea is from AB Download
     * Manager (Apache-2.0), written anew for Bab.
     */
    @Volatile
    var browsing = false

    /** Bytes per second he allowed, or 0 for no limit. */
    fun perSecond(): Long = ceiling(Prefs.maxSpeedKb, Prefs.browsingSpeedKb, browsing) * 1024L

    /** The lower of the two ceilings that apply, in KB/s; 0 is no limit. */
    fun ceiling(maxKb: Int, browsingKb: Int, browsing: Boolean): Long {
        val always = maxKb.toLong().coerceAtLeast(0)
        val now = if (browsing) browsingKb.toLong().coerceAtLeast(0) else 0L
        return when {
            always <= 0 -> now
            now <= 0 -> always
            else -> minOf(always, now)
        }
    }

    /**
     * Waits until the bytes just read fit under the ceiling. A bucket refilled
     * by the clock, so a slow limit holds even though a read is much bigger
     * than one second's worth of it, and the wait is taken in short steps so a
     * pause still lands quickly.
     */
    fun account(bytes: Int) {
        val budget = perSecond()
        if (budget <= 0 || bytes <= 0) return
        var remaining = bytes
        while (remaining > 0) {
            var wait: Long
            synchronized(this) {
                val now = System.currentTimeMillis()
                val elapsed = (now - last).coerceAtLeast(0L)
                tokens = (tokens + elapsed * budget / 1000.0).coerceAtMost(budget.toDouble())
                last = now
                val take = minOf(remaining.toDouble(), tokens)
                tokens -= take
                remaining -= take.toInt()
                wait = if (remaining > 0) millisFor(remaining.toLong(), budget) else 0L
            }
            if (wait > 0) {
                try {
                    Thread.sleep(wait.coerceIn(1L, 200L))
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        }
    }

    /** For the tests: how long a given amount of data should take. */
    fun millisFor(bytes: Long, budget: Long): Long = if (budget <= 0) 0 else bytes * 1000 / budget
}
