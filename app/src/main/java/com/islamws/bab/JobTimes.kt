package com.islamws.bab

import android.content.Context

/**
 * When a download first started moving and when it finished, kept beside the
 * list rather than in it, so the list's own table is not touched. The idea is
 * from AB Download Manager (Apache-2.0), written anew for Bab.
 */
object JobTimes {

    private const val FILE = "bab_job_times"

    fun mark(context: Context, id: Long, status: String, now: Long = System.currentTimeMillis()) {
        try {
            val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            when (status) {
                Jobs.RUNNING -> {
                    val edit = sp.edit()
                    if (!sp.contains("s$id")) edit.putLong("s$id", now)
                    edit.remove("f$id").apply()
                }
                Jobs.DONE -> if (!sp.contains("f$id")) sp.edit().putLong("f$id", now).apply()
            }
        } catch (e: Throwable) {
            // A missing time is only a missing line.
        }
    }

    fun forget(context: Context, id: Long) {
        try {
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove("s$id").remove("f$id").apply()
        } catch (e: Throwable) {
            // Nothing kept.
        }
    }

    fun started(context: Context, id: Long): Long =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong("s$id", 0L)

    fun finished(context: Context, id: Long): Long =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong("f$id", 0L)

    /** "3m 12s", "1h 4m", "40s". */
    fun took(millis: Long): String {
        val s = (millis / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> s.toString() + "s"
            s < 3600 -> (s / 60).toString() + "m " + (s % 60) + "s"
            else -> (s / 3600).toString() + "h " + ((s / 60) % 60) + "m"
        }
    }

    /** The lines the row's menu shows: added, started, finished, and how long it took. */
    fun lines(
        created: Long,
        started: Long,
        finished: Long,
        word: (String) -> String = { Lang.t(it) },
        format: (Long) -> String
    ): List<String> {
        val out = ArrayList<String>()
        if (created > 0) out.add(word("Added") + ": " + format(created))
        if (started > 0) out.add(word("Started") + ": " + format(started))
        if (finished > 0) out.add(word("Finished") + ": " + format(finished))
        if (started > 0 && finished >= started) out.add(word("Took") + " " + took(finished - started))
        return out
    }
}
