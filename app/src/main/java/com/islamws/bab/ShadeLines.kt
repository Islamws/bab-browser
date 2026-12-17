package com.islamws.bab

/**
 * The one download notification, as lines.
 *
 * One row per job: the name on the left, and on the right the percentage, the
 * size and a word for what it is doing.
 *
 * What it shows is chosen rather than everything: whatever is moving or waiting,
 * every failure, and only the download that finished last. A finished download
 * is news, not a history - the list in the app is where the history lives - so
 * completed lines never pile up in the shade.
 */
object ShadeLines {

    class Line(val name: String, val right: String, val percent: Int)

    const val SHOWN = 5

    fun word(job: Job): String = when (job.status) {
        Jobs.RUNNING -> "Downloading"
        Jobs.QUEUED -> if (job.error == Wifi.WAITING) "Waiting for Wi-Fi" else "Waiting"
        Jobs.PAUSED -> "Paused"
        Jobs.DONE -> "Completed"
        Jobs.FAILED -> "Failed"
        else -> "Waiting"
    }

    /** "100% | 2.7 MB | Completed" */
    fun right(job: Job): String {
        val parts = ArrayList<String>()
        // A finished file is whole, whatever counter the row was left holding:
        // "0% | Completed" is a lie the shade has no business telling.
        val percent = when {
            job.status == Jobs.DONE -> if (job.total > 0 || job.done > 0) 100 else -1
            else -> Progress.percent(job.done, job.total)
        }
        if (percent >= 0) {
            parts.add(percent.toString() + "%")
        } else if (job.done > 0) {
            parts.add(JobText.size(job.done))
        }
        val size = maxOf(job.total, job.done)
        if (size > 0) parts.add(JobText.size(size))
        parts.add(word(job))
        return parts.joinToString(" | ")
    }

    /**
     * What the shade is about: everything moving or waiting, every failure, and
     * the one download that finished last. Nothing else - a list of twelve
     * finished files is history, and history belongs in the app.
     */
    fun shown(jobs: List<Job>): List<Job> {
        val moving = jobs.filter { it.status != Jobs.DONE && it.status != Jobs.FAILED }
        val failed = jobs.filter { it.status == Jobs.FAILED }
        val last = jobs.filter { it.status == Jobs.DONE }.maxByOrNull { it.updated }
        return moving + failed + listOfNotNull(last)
    }

    /** The lines to show, and how many were left out. */
    fun lines(jobs: List<Job>, max: Int = SHOWN): Pair<List<Line>, Int> {
        if (jobs.isEmpty()) return emptyList<Line>() to 0
        val ordered = shown(jobs).sortedWith(
            compareBy<Job> { rank(it) }.thenByDescending { it.id }
        )
        val cut = ordered.take(max).map { Line(it.name, right(it), Progress.percent(it.done, it.total)) }
        return cut to (ordered.size - cut.size)
    }

    /** What he cares about first: what is moving, then what is waiting, then endings. */
    private fun rank(job: Job): Int = when (job.status) {
        Jobs.RUNNING -> 0
        Jobs.QUEUED -> 1
        Jobs.PAUSED -> 2
        Jobs.FAILED -> 3
        else -> 4
    }

    fun title(jobs: List<Job>): String {
        val shown = shown(jobs)
        val running = shown.count { it.status == Jobs.RUNNING }
        val done = shown.count { it.status == Jobs.DONE }
        val failed = shown.count { it.status == Jobs.FAILED }
        return when {
            running > 0 -> if (running == 1) "Downloading 1 file" else "Downloading " + running + " files"
            failed > 0 && done > 0 -> done.toString() + " finished, " + failed + " failed"
            failed > 0 -> if (failed == 1) "One download failed" else failed.toString() + " downloads failed"
            done > 0 -> if (done == 1) "One download finished" else done.toString() + " downloads finished"
            else -> "Downloads"
        }
    }

    /** The overall bar: the total of everything still moving. */
    fun overall(jobs: List<Job>): Int {
        val moving = jobs.filter { it.status == Jobs.RUNNING || it.status == Jobs.PAUSED }
        if (moving.isEmpty()) return -1
        val total = moving.sumOf { it.total.coerceAtLeast(0) }
        if (total <= 0) return -1
        return Progress.percent(moving.sumOf { it.done }, total)
    }
}
