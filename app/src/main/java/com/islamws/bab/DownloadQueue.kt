package com.islamws.bab

/**
 * Taking a job off the queue. More than one download can run at once, so two
 * threads may ask at the same moment: reading the next queued job and marking it
 * running happen under one lock, so the same file can never be taken twice.
 */
object DownloadQueue {

    private val lock = Any()

    fun claim(db: Db): Job? = synchronized(lock) {
        val job = db.nextQueued() ?: return null
        db.setJobStatus(job.id, Jobs.RUNNING)
        job
    }

    /** How many threads he allows, never more than the jobs waiting. */
    fun threadsFor(setting: Int, queued: Int): Int {
        if (queued <= 0) return 0
        return setting.coerceIn(1, 4).coerceAtMost(queued)
    }
}
