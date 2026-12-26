package com.islamws.bab

import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * What the shield stopped, day by day and site by site, kept across launches.
 *
 * Counting happens in memory (one stopped request must not cost a disk
 * write); [flush] folds it into the saved record when Bab goes to the
 * background, the same moment the running total is written.
 */
object AdStats {
    /** Days kept in the record. */
    const val DAYS_KEPT = 30

    /** Sites kept in the record, the busiest ones. */
    const val SITES_KEPT = 100

    /**
     * A rough size of one stopped request (an ad script, a tracker pixel, a
     * banner): what the page would have downloaded. Only for the "about"
     * line; never shown as a measurement.
     */
    const val BYTES_PER_REQUEST = 25L * 1024

    private val pendingDays = ConcurrentHashMap<Int, AtomicInteger>()
    private val pendingSites = ConcurrentHashMap<String, AtomicInteger>()

    /** Today as 20261226. */
    fun dayKey(millis: Long = System.currentTimeMillis()): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = millis
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    fun note(host: String, day: Int = dayKey()) {
        pendingDays.computeIfAbsent(day) { AtomicInteger(0) }.incrementAndGet()
        if (host.isNotEmpty()) pendingSites.computeIfAbsent(host) { AtomicInteger(0) }.incrementAndGet()
    }

    // ------------------------------------------------------------- the record

    /** "20261226:41,20261225:7" → day → count. Anything unreadable is skipped. */
    fun parseCounts(text: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        text.split(',').forEach { part ->
            val colon = part.lastIndexOf(':')
            if (colon <= 0) return@forEach
            val n = part.substring(colon + 1).toIntOrNull() ?: return@forEach
            if (n > 0) out[part.substring(0, colon)] = n
        }
        return out
    }

    fun formatCounts(counts: Map<String, Int>): String =
        counts.entries.joinToString(",") { it.key + ":" + it.value }

    /** The saved days plus the new ones, the last [DAYS_KEPT] days only. */
    fun mergeDays(saved: Map<String, Int>, added: Map<Int, Int>, today: Int): Map<String, Int> {
        val all = HashMap<Int, Int>()
        saved.forEach { (k, v) -> k.toIntOrNull()?.let { all[it] = (all[it] ?: 0) + v } }
        added.forEach { (k, v) -> all[k] = (all[k] ?: 0) + v }
        val oldest = shift(today, -(DAYS_KEPT - 1))
        return all.filterKeys { it in oldest..today }.toSortedMap(reverseOrder())
            .mapKeys { it.key.toString() }
    }

    /** The saved sites plus the new ones, the busiest [SITES_KEPT]. */
    fun mergeSites(saved: Map<String, Int>, added: Map<String, Int>): Map<String, Int> {
        val all = HashMap(saved)
        added.forEach { (k, v) -> all[k] = (all[k] ?: 0) + v }
        return all.entries.sortedByDescending { it.value }.take(SITES_KEPT)
            .associateTo(LinkedHashMap()) { it.key to it.value }
    }

    /** A day key moved by [days], across months and years. */
    fun shift(day: Int, days: Int): Int {
        val c = Calendar.getInstance()
        c.clear()
        c.set(day / 10000, (day / 100) % 100 - 1, day % 100)
        c.add(Calendar.DAY_OF_MONTH, days)
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** What was stopped over the last [days] days, today included. */
    fun lastDays(counts: Map<String, Int>, today: Int, days: Int): Int {
        val oldest = shift(today, -(days - 1))
        return counts.entries.sumOf { (k, v) -> val d = k.toIntOrNull() ?: 0; if (d in oldest..today) v else 0 }
    }

    /** "about 12 MB" for that many stopped requests. */
    fun savedText(requests: Long): String {
        val bytes = requests * BYTES_PER_REQUEST
        return when {
            bytes >= 1024L * 1024 * 1024 -> "about " + String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024 * 1024)) + " GB"
            bytes >= 1024L * 1024 -> "about " + (bytes / (1024 * 1024)) + " MB"
            else -> "about " + (bytes / 1024) + " KB"
        }
    }

    // ---------------------------------------------------- reading and writing

    private fun drain(map: ConcurrentHashMap<*, AtomicInteger>): Map<Any?, Int> {
        val out = HashMap<Any?, Int>()
        map.keys.toList().forEach { k ->
            val n = map.remove(k)?.get() ?: 0
            if (n > 0) out[k] = n
        }
        return out
    }

    /** Folds what was counted since the last time into the saved record. */
    fun flush(today: Int = dayKey()) {
        @Suppress("UNCHECKED_CAST")
        val days = drain(pendingDays) as Map<Int, Int>
        @Suppress("UNCHECKED_CAST")
        val sites = drain(pendingSites) as Map<String, Int>
        if (days.isEmpty() && sites.isEmpty()) return
        Prefs.adsByDay = formatCounts(mergeDays(parseCounts(Prefs.adsByDay), days, today))
        Prefs.adsBySite = formatCounts(mergeSites(parseCounts(Prefs.adsBySite), sites))
    }

    /** The saved days with what is still in memory, for the screens. */
    fun days(today: Int = dayKey()): Map<String, Int> {
        val pending = pendingDays.mapValues { it.value.get() }
        return mergeDays(parseCounts(Prefs.adsByDay), pending, today)
    }

    fun sites(): Map<String, Int> =
        mergeSites(parseCounts(Prefs.adsBySite), pendingSites.mapValues { it.value.get() })

    /** For the backup's "clear" and for tests. */
    fun clear() {
        pendingDays.clear()
        pendingSites.clear()
        Prefs.adsByDay = ""
        Prefs.adsBySite = ""
    }
}
