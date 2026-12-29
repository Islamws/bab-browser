package com.islamws.bab

import android.content.Context

/**
 * A time he picked for a download to start by itself, or for the whole queue to.
 * Kept as plain lines in the app's own settings, small enough that no database
 * migration is needed, and read back the same way every time.
 */
object Schedules {

    const val KIND_QUEUE = "queue"
    const val KIND_JOB = "job"
    /** The whole queue pauses at this time. */
    const val KIND_STOP = "stop"

    class Item(val at: Long, val kind: String, val jobId: Long, val label: String)

    fun encode(items: List<Item>): String = items.joinToString("\n") { item ->
        item.at.toString() + "|" + item.kind + "|" + item.jobId + "|" + item.label.replace("|", " ")
    }

    fun decode(text: String?): List<Item> {
        if (text.isNullOrBlank()) return emptyList()
        return text.split("\n").mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 4) return@mapNotNull null
            val at = parts[0].toLongOrNull() ?: return@mapNotNull null
            val kind = parts[1].trim()
            if (kind != KIND_QUEUE && kind != KIND_JOB && kind != KIND_STOP) return@mapNotNull null
            val id = parts[2].toLongOrNull() ?: 0L
            Item(at, kind, id, parts.drop(3).joinToString("|"))
        }.sortedBy { it.at }
    }

    fun all(context: Context): List<Item> {
        Prefs.init(context)
        return decode(Prefs.schedules)
    }

    /** Adds one, replacing any earlier time for the same job or for the queue. */
    fun put(context: Context, item: Item): List<Item> {
        val kept = all(context).filterNot { it.kind == item.kind && it.jobId == item.jobId } + item
        val sorted = kept.sortedBy { it.at }
        Prefs.init(context)
        Prefs.schedules = encode(sorted)
        return sorted
    }

    fun remove(context: Context, kind: String, jobId: Long): List<Item> {
        val kept = all(context).filterNot { it.kind == kind && it.jobId == jobId }
        Prefs.init(context)
        Prefs.schedules = encode(kept)
        return kept
    }

    /** The ones whose time has come, taken out of the list as they are read. */
    fun takeDue(context: Context, now: Long): List<Item> {
        val items = all(context)
        val due = items.filter { it.at <= now }
        if (due.isEmpty()) return emptyList()
        Prefs.schedules = encode(items.filterNot { it.at <= now })
        return due
    }

    /** When the next one is due, or 0 when there is none. */
    fun nextAt(context: Context): Long = all(context).firstOrNull()?.at ?: 0L
}
