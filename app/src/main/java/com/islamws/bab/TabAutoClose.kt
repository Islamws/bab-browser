package com.islamws.bab

/**
 * Settings › Close old tabs: a tab he has not opened for the days he chose
 * is closed by itself. Off unless he picks a number of days. The tab he is
 * on, a pinned tab and a tab playing sound are never closed, and neither is
 * a tab whose last visit is not known.
 */
object TabAutoClose {

    val CHOICES = listOf(0, 7, 14, 30)

    private const val DAY_MS = 24L * 60 * 60 * 1000

    class Candidate(val id: Int, val current: Boolean, val pinned: Boolean, val sound: Boolean, val lastSeen: Long)

    fun toClose(tabs: List<Candidate>, now: Long, days: Int): List<Int> {
        if (days <= 0) return emptyList()
        val limit = days * DAY_MS
        val out = tabs.filter { t ->
            !t.current && !t.pinned && !t.sound && t.lastSeen > 0L && now - t.lastSeen >= limit
        }.map { it.id }
        // Never every tab: one is always left.
        return if (out.size >= tabs.size) out.drop(1) else out
    }

    /** The times each restored tab was last opened, saved beside Prefs.lastTabs. */
    fun format(times: List<Long>): String = times.joinToString(",")

    fun parse(saved: String, count: Int): List<Long>? {
        if (saved.isBlank()) return null
        val list = saved.split(',').map { it.trim().toLongOrNull() ?: 0L }
        return if (list.size == count) list else null
    }
}
