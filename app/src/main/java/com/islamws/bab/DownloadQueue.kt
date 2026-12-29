package com.islamws.bab

/**
 * Taking a job off the queue. More than one download can run at once, so two
 * threads may ask at the same moment: reading the next queued job and marking it
 * running happen under one lock, so the same file can never be taken twice.
 */
object DownloadQueue {

    private val lock = Any()

    /**
     * The next job to run: a file he said "download this first" about goes
     * ahead of the rest, and a file told to wait for Wi-Fi is skipped while
     * the phone is on mobile data instead of holding the whole queue up.
     * Among equals the newest still goes first, as it always has.
     */
    fun next(jobs: List<Job>, onWifi: Boolean = true): Job? =
        jobs.filter { it.status == Jobs.QUEUED && (onWifi || !it.wifiOnly) }
            .sortedWith(compareByDescending<Job> { it.priority }.thenByDescending { it.created })
            .firstOrNull()

    fun claim(db: Db, onWifi: Boolean = true): Job? = synchronized(lock) {
        val job = next(db.jobs(), onWifi) ?: return null
        db.setJobStatus(job.id, Jobs.RUNNING)
        job
    }

    /** How many threads he allows, never more than the jobs waiting. */
    fun threadsFor(setting: Int, queued: Int): Int {
        if (queued <= 0) return 0
        return setting.coerceIn(1, 4).coerceAtMost(queued)
    }
}
