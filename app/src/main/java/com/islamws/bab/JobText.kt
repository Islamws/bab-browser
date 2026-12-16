package com.islamws.bab

import java.util.Locale

/**
 * What a download row says under its name. Kept apart from the screen so it can
 * be checked without a phone: a running row has to show how far along it is, how
 * much has arrived, how many connections it settled on and what it is doing.
 */
object JobText {

    fun size(value: Long): String {
        if (value <= 0) return "0"
        val kb = value / 1024.0
        return if (kb < 1024) String.format(Locale.US, "%.0f KB", kb)
        else String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    fun state(job: Job, connections: Int): String {
        val parts = ArrayList<String>()
        when (job.status) {
            Jobs.RUNNING -> {
                if (job.total > 0) {
                    parts.add((job.done * 100 / job.total).toString() + "%")
                    parts.add(size(job.done) + " of " + size(job.total))
                } else {
                    parts.add(size(job.done))
                }
                parts.add(
                    when {
                        connections <= 0 -> "downloading"
                        connections == 1 -> "1 connection"
                        else -> "$connections connections"
                    }
                )
            }
            Jobs.QUEUED -> {
                parts.add("Waiting in the queue")
                if (job.total > 0) parts.add(size(job.total))
            }
            Jobs.PAUSED -> {
                parts.add("Paused")
                if (job.total > 0) parts.add(size(job.done) + " of " + size(job.total)) else parts.add(size(job.done))
            }
            Jobs.DONE -> {
                parts.add("Saved")
                val whole = if (job.total > 0) job.total else job.done
                if (whole > 0) parts.add(size(whole))
                if (!job.error.isNullOrBlank()) parts.add(job.error)
            }
            Jobs.FAILED -> {
                parts.add(job.error?.takeIf { it.isNotBlank() } ?: "Failed")
                if (job.done > 0) parts.add(size(job.done))
            }
        }
        parts.add(Urls.host(job.url))
        return parts.filter { it.isNotEmpty() }.joinToString("   ·   ")
    }

    /** Where the file is, in words he can act on. */
    fun location(job: Job): String {
        val target = job.target
        return when {
            target == null -> "Not saved yet"
            target.startsWith("content://") -> "Downloads/Bab/" + Urls.readableName(job.name)
            else -> target
        }
    }
}
