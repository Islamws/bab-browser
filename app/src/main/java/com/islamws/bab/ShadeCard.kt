package com.islamws.bab

/**
 * The numbers the download notification shows: the bars, one per connection
 * (pieces next to each other are put together when there are more than fit),
 * and the three small cards' words.
 */
object ShadeCard {

    const val MOST_BARS = 8

    class Bit(val start: Long, val length: Long, val done: Long)

    /** Each bar's share done, in thousandths, left to right in the file. */
    fun bars(pieces: List<Bit>, most: Int = MOST_BARS): List<Int> {
        val sorted = pieces.filter { it.length > 0 }.sortedBy { it.start }
        if (sorted.isEmpty()) return emptyList()
        val groups = sorted.size.coerceAtMost(most)
        val out = ArrayList<Int>(groups)
        for (g in 0 until groups) {
            val from = g * sorted.size / groups
            val to = (g + 1) * sorted.size / groups
            val chunk = sorted.subList(from, to)
            val length = chunk.sumOf { it.length }
            val done = chunk.sumOf { it.done.coerceIn(0, it.length) }
            out.add(if (length <= 0) 0 else (done * 1000 / length).toInt())
        }
        return out
    }

    fun permille(done: Long, total: Long): Int =
        if (total <= 0) 0 else (done.coerceIn(0, total) * 1000 / total).toInt()

    fun bytes(value: Long): String {
        val kb = value / 1024.0
        return when {
            kb < 1024 -> String.format(java.util.Locale.US, "%.0f KB", kb)
            kb < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
            else -> String.format(java.util.Locale.US, "%.2f GB", kb / 1024.0 / 1024.0)
        }
    }

    /** "540 MB of 2.0 GB", or what has come when the size is not known. */
    fun size(done: Long, total: Long): String =
        if (total > 0) bytes(done) + " " + Lang.t("of") + " " + bytes(total) else bytes(done)

    fun speed(perSecond: Long): String = "⚡ " + (if (perSecond > 0) bytes(perSecond) + "/s" else "…")

    /** "⏱ 11m left", or nothing when it cannot be told. */
    fun left(done: Long, total: Long, perSecond: Long): String? {
        if (total <= done || perSecond <= 0) return null
        val s = (total - done) / perSecond
        val text = when {
            s < 60 -> s.toString() + "s"
            s < 3600 -> (s / 60).toString() + "m " + (s % 60) + "s"
            else -> (s / 3600).toString() + "h " + ((s / 60) % 60) + "m"
        }
        return "⏱ " + text + " " + Lang.t("left")
    }
}
